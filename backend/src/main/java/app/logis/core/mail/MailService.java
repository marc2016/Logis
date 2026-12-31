package app.logis.core.mail;

import app.logis.shared.GermanTime;
import java.util.stream.Collectors;
import java.util.Set;
import java.util.HashSet;
import java.time.Duration;
import org.springframework.context.ApplicationEventPublisher;
import app.logis.core.notifications.Notifications;
import app.logis.core.notifications.NotificationType;
import app.logis.core.notifications.Notification;
import app.logis.core.sharing.ShareRole;
import app.logis.core.sharing.SharingService;
import app.logis.core.web.ApiException;
import app.logis.shared.SecretCipher;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fetches mails of a mailbox and processes each one on its own: store it, offer it to the handlers, record the
 * result. Not transactional as a whole: a failing mail never stops the others.
 */
@Service
class MailService {

    /**
     * Days such as the cut-off date are the user's days: the browser sends them in local time, while the server clock
     * runs in UTC. Around midnight the two differ by a day, so day boundaries are taken in this zone.
     */
    static final java.time.ZoneId ZONE = GermanTime.ZONE;

    private static final Logger log = LoggerFactory.getLogger(MailService.class);
    static final String NOT_FOUND = "Mail nicht gefunden";
    static final String ALREADY_RUNNING = "Es läuft bereits ein Abruf.";

    private final MailboxRepository mailboxes;
    private final StoredMailRepository mails;
    private final ImapClient imap;
    private final List<MailHandler> handlers;
    private final SecretCipher cipher;
    private final ObjectMapper json;
    private final Clock clock;
    private final Map<Long, FetchRun> runs = new ConcurrentHashMap<>();
    private final Notifications notifications;
    private final ApplicationEventPublisher events;
    private final Set<String> attentionResults;
    private final SmtpSettingsRepository outgoing;
    private final SharingService sharing;

    /** Only mails received this recently count as new: a first poll from an old cut-off date stays quiet. */
    static final Duration FRESH = Duration.ofDays(2);
    static final NotificationType ATTENTION = NotificationType.of("core.mailAttention",
            "E-Mails brauchen Aufmerksamkeit", "Posteingang");
    static final NotificationType FETCH_FAILED = NotificationType.of("core.mailFetchFailed",
            "Postfach-Abruf fehlgeschlagen", "Posteingang");
    static final String INBOX_PATH = "/posteingang";

    MailService(MailboxRepository mailboxes, StoredMailRepository mails, ImapClient imap, List<MailHandler> handlers,
            SecretCipher cipher, ObjectMapper json, Clock clock, Notifications notifications,
            ApplicationEventPublisher events, SmtpSettingsRepository outgoing, SharingService sharing) {
        this.sharing = sharing;
        this.outgoing = outgoing;
        this.notifications = notifications;
        this.events = events;
        var attention = new HashSet<>(Set.of(StoredMail.NOT_RECOGNISED, StoredMail.FAILED));
        handlers.forEach(handler -> attention.addAll(handler.attentionResults()));
        this.attentionResults = Set.copyOf(attention);
        this.mailboxes = mailboxes;
        this.mails = mails;
        this.imap = imap;
        this.handlers = handlers;
        this.cipher = cipher;
        this.json = json;
        this.clock = clock;
    }

    /** Whether the mail leaves something for the user to do: what the quick filter „Offen“ shows. */
    boolean needsAttention(StoredMail mail) {
        return attentionResults.contains(mail.getResult());
    }

    boolean aiEnabled() {
        return handlers.stream().anyMatch(MailHandler::usesAi);
    }

    /** Regular poll, synchronously; does nothing for a missing or disabled mailbox. */
    void poll(Long mailboxId) {
        var run = beginPoll(mailboxId, true);
        if (run != null) {
            run(run);
        }
    }

    /** Scheduled poll: skips the mailbox while another fetch of it runs. */
    void pollIfIdle(Long mailboxId) {
        var run = beginPoll(mailboxId, false);
        if (run != null) {
            run(run.automatic());
        }
    }

    /** One-off fetch of older mails from a chosen date, synchronously. */
    void fetchOlder(Long mailboxId, LocalDate from) {
        run(beginOlder(mailboxId, from));
    }

    /**
     * Reserves the mailbox for a regular poll; each folder has its own start (see {@link Mailbox#pollStarts}), and the
     * run shows the earliest. Returns null for a missing or disabled mailbox, and if a fetch runs and
     * {@code failIfRunning} is false; throws 409 if it is true.
     */
    FetchRun beginPoll(Long mailboxId, boolean failIfRunning) {
        var mailbox = mailboxes.findById(mailboxId).orElse(null);
        if (mailbox == null || !mailbox.isEnabled()) {
            return null;
        }
        var since = mailbox.pollStarts(ZONE).values().stream().min(Comparator.naturalOrder())
                .orElse(mailbox.getCutoffDate());
        var run = reserve(mailbox, FetchRun.Kind.POLL, since);
        if (run == null && failIfRunning) {
            throw ApiException.conflict(ALREADY_RUNNING);
        }
        return run;
    }

    /** Reserves the mailbox for fetching older mails from a date; 409 if a fetch runs. */
    FetchRun beginOlder(Long mailboxId, LocalDate from) {
        if (from == null) {
            throw ApiException.badRequest("Bitte ein Datum angeben.");
        }
        if (from.isAfter(GermanTime.today(clock))) {
            throw ApiException.badRequest("Das Datum darf nicht in der Zukunft liegen.");
        }
        var mailbox = mailboxes.findById(mailboxId)
                .orElseThrow(() -> ApiException.notFound(MailboxService.NOT_FOUND));
        var run = reserve(mailbox, FetchRun.Kind.OLDER, from);
        if (run == null) {
            throw ApiException.conflict(ALREADY_RUNNING);
        }
        return run;
    }

    /** The current or last fetch of the mailbox, if any since the start of the application. */
    Optional<FetchRun> fetchRun(Long mailboxId) {
        return Optional.ofNullable(runs.get(mailboxId));
    }

    /** IDs of the mailboxes the user set up. */
    List<Long> ownMailboxes(Long userId) {
        return mailboxes.findByOwnerUserIdOrderById(userId).stream().map(Mailbox::getId).toList();
    }

    /** A new running fetch of the mailbox, or null if one runs already. */
    private FetchRun reserve(Mailbox mailbox, FetchRun.Kind kind, LocalDate from) {
        var fresh = new FetchRun(mailbox.getId(), mailbox.getOwnerUserId(), kind, from, clock.instant());
        var current = runs.compute(mailbox.getId(), (id, run) -> run != null && run.running() ? run : fresh);
        return current == fresh ? fresh : null;
    }

    /** Fetches and processes the mails of a reserved run one by one; always ends the run. */
    void run(FetchRun run) {
        var owner = run.ownerUserId();
        var mailboxId = run.mailboxId();
        String error = null;
        var failedBefore = false;
        Mailbox mailbox = null;
        var failedFolders = List.<String>of();
        try {
            mailbox = mailboxes.findById(mailboxId)
                    .orElseThrow(() -> new IllegalStateException("Mailbox " + mailboxId + " is gone"));
            failedBefore = mailbox.getLastError() != null;
            failedFolders = imap.fetchSince(config(mailbox), starts(run, mailbox),
                    id -> mails.existsByOwnerUserIdAndMessageId(owner, id),
                    new ImapClient.Listener() {
                        public void onTotal(int total) {
                            run.total(total);
                        }

                        public void onMail(ImapClient.FetchedMail mail) {
                            run.checked(process(run, mail));
                        }

                        public void onSkipped() {
                            run.checked(false);
                        }
                    });
            if (!failedFolders.isEmpty()) {
                error = "Abruf fehlgeschlagen für Ordner: " + String.join(", ", failedFolders);
            }
        } catch (ImapClient.ImapException e) {
            error = "Abruf fehlgeschlagen: " + e.getMessage();
            log.info("Mail fetch of mailbox {} failed: {}", mailboxId, e.getMessage());
        } catch (RuntimeException e) {
            error = "Abruf fehlgeschlagen";
            log.warn("Mail fetch of mailbox {} failed", mailboxId, e);
        } finally {
            run.finish(clock.instant(), error);
        }
        var fresh = mailboxes.findById(mailboxId).orElse(null);
        if (fresh == null) {
            // Removed while it was fetched: nobody is left to tell.
            runs.remove(mailboxId);
            return;
        }
        fresh.polled(clock.instant(), error);
        var completed = error == null || !failedFolders.isEmpty();
        // The settings may have changed meanwhile: only folders of the account that was read count as polled.
        if (run.kind() == FetchRun.Kind.POLL && completed
                && fresh.sameAccount(mailbox.getHost(), mailbox.getUsername())) {
            var polled = new HashSet<>(mailbox.getFolders());
            failedFolders.forEach(polled::remove);
            fresh.foldersPolled(polled, clock.instant());
        }
        mailboxes.save(fresh);
        notifyAfter(run, fresh, error != null && !failedBefore, !failedFolders.isEmpty());
    }

    private static Map<String, LocalDate> starts(FetchRun run, Mailbox mailbox) {
        if (run.kind() == FetchRun.Kind.POLL) {
            return mailbox.pollStarts(ZONE);
        }
        var starts = new LinkedHashMap<String, LocalDate>();
        mailbox.getFolders().forEach(folder -> starts.put(folder, run.from()));
        return starts;
    }

    /** One notification per poll for the mails that need attention, and one when the regular poll starts failing. */
    private void notifyAfter(FetchRun run, Mailbox mailbox, boolean startedFailing, boolean onlySomeFolders) {
        if (run.kind() != FetchRun.Kind.POLL) {
            return;
        }
        var open = run.attention();
        if (!open.isEmpty()) {
            var one = open.size() == 1;
            var title = one ? "1 E-Mail braucht Aufmerksamkeit" : open.size() + " E-Mails brauchen Aufmerksamkeit";
            var where = "Im Postfach „" + mailbox.getName() + "“ ";
            var shortText = one ? where + "wartet eine E-Mail, die nicht automatisch verarbeitet wurde."
                    : where + "warten " + open.size() + " E-Mails, die nicht automatisch verarbeitet wurden.";
            var longText = shortText + "\n\n" + open.stream().map(line -> "– " + line)
                    .collect(Collectors.joining("\n")) + "\n";
            // Everyone who can work with the mails, not those who may only read them.
            var recipients = sharing.usersWithRole(Mailbox.SHARE_TYPE, mailbox.getId(), ShareRole.EDITOR).keySet();
            notifications.send(ATTENTION.key(), recipients, new Notification(title, shortText, longText,
                    INBOX_PATH + "?ergebnis=offen&postfach=" + mailbox.getId()));
        }
        // Only the scheduler's poll: a fetch the user starts shows its error on the page.
        if (startedFailing && run.isAutomatic()) {
            var text = onlySomeFolders ? "Logis konnte nicht alle Ordner deines Postfachs „" + mailbox.getName()
                    + "“ abrufen. Bis das wieder klappt, fehlen E-Mails aus diesen Ordnern. Bitte prüfe die Einstellungen des Postfachs im Posteingang."
                    : "Logis konnte dein Postfach „" + mailbox.getName()
                    + "“ nicht abrufen. Bis der Abruf wieder klappt, werden keine neuen E-Mails verarbeitet. Bitte prüfe die Einstellungen des Postfachs im Posteingang.";
            notifications.send(FETCH_FAILED.key(), List.of(mailbox.getOwnerUserId()),
                    new Notification("Postfach-Abruf fehlgeschlagen", text, text + "\n", INBOX_PATH));
        }
    }

    /** Stores and handles a fetched mail outside a fetch; false if its Message-ID is known already. */
    boolean process(Long ownerId, Long mailboxId, ImapClient.FetchedMail fetched) {
        return store(ownerId, mailboxId, fetched) != null;
    }

    /** As {@link #process(Long, Long, ImapClient.FetchedMail)}, and tells the rest of Logis about new mails of a poll. */
    private boolean process(FetchRun run, ImapClient.FetchedMail fetched) {
        var stored = store(run.ownerUserId(), run.mailboxId(), fetched);
        if (stored == null) {
            return false;
        }
        var fresh = stored.getReceivedAt() != null && !stored.getReceivedAt().isBefore(clock.instant().minus(FRESH));
        if (run.kind() == FetchRun.Kind.POLL && fresh) {
            if (needsAttention(stored) && !sentByLogis(stored)) {
                run.needsAttention((stored.getSender() == null ? "Unbekannter Absender" : stored.getSender()) + ": "
                        + (stored.getSubject() == null || stored.getSubject().isBlank() ? "(ohne Betreff)"
                        : stored.getSubject()));
            }
            try {
                events.publishEvent(new MailImported(stored.getOwnerUserId(), stored.getId(), stored.getHandler(),
                        stored.getResult(), stored.getLinkType(), stored.getLinkId()));
            } catch (RuntimeException e) {
                // A listener must never stop the fetch.
                log.warn("Listener for imported mail {} failed", stored.getId(), e);
            }
        }
        return true;
    }

    /**
     * Whether Logis sent the mail itself, e.g. a notification to an address whose mailbox it also fetches. Such a
     * mail must not cause a notification, or each one would cause the next.
     */
    private boolean sentByLogis(StoredMail mail) {
        return mail.getSender() != null && outgoing.current()
                .filter(settings -> settings.getFromAddress().equalsIgnoreCase(mail.getSender())).isPresent();
    }

    /** The stored and handled mail, or null if its Message-ID is known already. */
    private StoredMail store(Long ownerId, Long mailboxId, ImapClient.FetchedMail fetched) {
        if (mails.existsByOwnerUserIdAndMessageId(ownerId, fetched.messageId())) {
            return null;
        }
        StoredMail stored;
        try {
            stored = mails.save(new StoredMail(ownerId, mailboxId, fetched.messageId(), fetched.receivedAt(),
                    fetched.raw(), clock.instant()));
        } catch (DataIntegrityViolationException e) {
            // Stored meanwhile by another fetch: the unique Message-ID keeps it a single mail. Or the mailbox was
            // removed while it was fetched.
            return null;
        }
        handle(stored);
        return stored;
    }

    /** Offers the stored mail to the handlers in order; the first result wins. */
    void handle(StoredMail mail) {
        try {
            var content = MailContent.parse(mail.getRaw());
            mail.read(content);
            mail.unhandled(StoredMail.NOT_RECOGNISED, handlers.isEmpty() ? null
                    : aiEnabled() ? null : "Kein bekanntes Format");
            for (var handler : handlers) {
                var handled = handler.handle(mail.getOwnerUserId(), content, mail.getRaw());
                if (handled.isPresent()) {
                    mail.handled(handler.key(), handled.get(), toJson(handled.get().data()));
                    break;
                }
            }
        } catch (RuntimeException e) {
            log.warn("Processing mail {} failed", mail.getId(), e);
            mail.unhandled(StoredMail.FAILED, "Verarbeitung fehlgeschlagen");
        }
        mails.save(mail);
    }

    private String toJson(Object data) {
        if (data == null) {
            return null;
        }
        try {
            return json.writeValueAsString(data);
        } catch (JacksonException e) {
            return null;
        }
    }

    // --- Inbox ---------------------------------------------------------------------------------

    /** A mail as one user sees it: {@code mailboxName} is null once the mailbox was removed. */
    record VisibleMail(StoredMail mail, String mailboxName, ShareRole role, boolean linkable) {

        boolean canEdit() {
            return role.atLeast(ShareRole.EDITOR);
        }
    }

    /** The mails of all mailboxes the user set up or has a share on, newest first. */
    @Transactional(readOnly = true)
    List<VisibleMail> inbox(Long userId) {
        var roles = sharing.rolesFor(Mailbox.SHARE_TYPE, userId, ShareRole.VIEWER);
        return visible(userId, mails.findVisible(roles.keySet(), userId), roles);
    }

    /** One mail as {@link #inbox} shows it. */
    @Transactional(readOnly = true)
    VisibleMail visible(Long userId, StoredMail mail) {
        var roles = sharing.rolesFor(Mailbox.SHARE_TYPE, userId, ShareRole.VIEWER);
        return visible(userId, List.of(mail), roles).getFirst();
    }

    private List<VisibleMail> visible(Long userId, List<StoredMail> found, Map<Long, ShareRole> roles) {
        var names = mailboxes.findAllById(roles.keySet()).stream()
                .collect(Collectors.toMap(Mailbox::getId, Mailbox::getName));
        record Link(String handler, String type) {
        }
        var ids = new HashMap<Link, Set<Long>>();
        found.stream().filter(m -> m.getLinkId() != null).forEach(m -> ids
                .computeIfAbsent(new Link(m.getHandler(), m.getLinkType()), k -> new HashSet<>()).add(m.getLinkId()));
        ids.replaceAll((link, linked) -> handlers.stream().filter(h -> h.key().equals(link.handler())).findFirst()
                .map(h -> h.openable(userId, link.type(), linked)).orElse(Set.of()));
        return found.stream().map(m -> new VisibleMail(m, names.get(m.getMailboxId()),
                m.getMailboxId() == null ? ShareRole.OWNER : roles.get(m.getMailboxId()), m.getLinkId() != null
                && ids.get(new Link(m.getHandler(), m.getLinkType())).contains(m.getLinkId()))).toList();
    }

    /** The user's role on the mail's mailbox; the owner alone keeps the mails of a removed mailbox. */
    private Optional<ShareRole> role(Long userId, StoredMail mail) {
        if (mail.getMailboxId() == null) {
            return mail.getOwnerUserId().equals(userId) ? Optional.of(ShareRole.OWNER) : Optional.empty();
        }
        return sharing.roleOf(Mailbox.SHARE_TYPE, mail.getMailboxId(), userId);
    }

    boolean canEdit(Long userId, StoredMail mail) {
        return role(userId, mail).filter(role -> role.atLeast(ShareRole.EDITOR)).isPresent();
    }

    /** A mail the user can see; 404 otherwise. */
    @Transactional(readOnly = true)
    StoredMail get(Long userId, Long mailId) {
        return mails.findExisting(mailId).filter(mail -> role(userId, mail).isPresent())
                .orElseThrow(() -> ApiException.notFound(NOT_FOUND));
    }

    /** A mail the user may work with; 404 if they cannot see it, 403 if they may only read it. */
    @Transactional(readOnly = true)
    StoredMail editable(Long userId, Long mailId) {
        var mail = get(userId, mailId);
        if (!canEdit(userId, mail)) {
            throw ApiException.forbidden("Dafür fehlt die Berechtigung.");
        }
        return mail;
    }

    /** The raw bytes of a visible mail; a deleted mail (content removed) counts as not found. */
    @Transactional(readOnly = true)
    byte[] original(Long userId, Long mailId) {
        var raw = get(userId, mailId).getRaw();
        if (raw == null || raw.length == 0) {
            throw ApiException.notFound(NOT_FOUND);
        }
        return raw;
    }

    StoredMail retry(Long userId, Long mailId) {
        var mail = editable(userId, mailId);
        if (!mail.retryable()) {
            throw ApiException.conflict("Diese Mail wurde bereits verarbeitet.");
        }
        handle(mail);
        return get(userId, mailId);
    }

    StoredMail ignore(Long userId, Long mailId) {
        var mail = editable(userId, mailId);
        mail.ignore();
        return mails.save(mail);
    }

    /**
     * Removes the stored mail content (and the guest data in it) for everyone; copies attached elsewhere stay. The
     * Message-ID stays known, so the mail is not fetched again.
     */
    void delete(Long userId, Long mailId) {
        var mail = editable(userId, mailId);
        mail.forget();
        mails.save(mail);
    }

    ImapClient.Config config(Mailbox mailbox) {
        return new ImapClient.Config(mailbox.getHost(), mailbox.getPort(), mailbox.getUsername(),
                cipher.decrypt(mailbox.getPasswordEnc()), mailbox.isUseTls());
    }
}
