package app.logis.core.mail;

import app.logis.core.auth.LogisPrincipal;
import app.logis.core.sharing.ShareRole;
import app.logis.core.users.User;
import app.logis.core.users.UserRepository;
import app.logis.core.web.ApiException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/mail")
class MailController {

    private final MailboxService mailboxes;
    private final MailService mails;
    private final TaskExecutor executor;
    private final MailExportLog exportLog;
    private final UserRepository users;

    MailController(MailboxService mailboxes, MailService mails,
            @Qualifier("applicationTaskExecutor") TaskExecutor executor, MailExportLog exportLog,
            UserRepository users) {
        this.users = users;
        this.exportLog = exportLog;
        this.mailboxes = mailboxes;
        this.mails = mails;
        this.executor = executor;
    }

    /** All mailboxes of the user and those shared with them. */
    record MailboxesView(boolean aiEnabled, List<MailboxView> mailboxes) {
    }

    /**
     * {@code shared}: someone besides the owner sees the mailbox. Never contains the password, only whether one is
     * stored. {@code settings} is null for users the mailbox is
     * shared with: the connection stays with the user who set it up.
     */
    record MailboxView(Long id, String name, ShareRole role, String ownerName, boolean shared, boolean enabled,
            Instant lastPollAt, String lastError, SettingsView settings) {
    }

    record SettingsView(String host, int port, String username, boolean hasPassword, List<String> folders,
            boolean useTls, LocalDate cutoffDate, boolean adminExportAllowed, LastExport lastExport) {
    }

    /** The last admin export of the mailbox's mails (design D7 of admin-mail-export). */
    record LastExport(Instant at, int mailCount, String adminName) {
    }

    record ExportConsentRequest(boolean allowed) {
    }

    record FetchOlderRequest(@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from) {
    }

    /** {@code mailboxId} and {@code mailboxName} are null once the mailbox was removed. */
    record InboxItem(Long id, Long mailboxId, String mailboxName, boolean canEdit, Instant receivedAt, String sender,
            String subject, String handler, String kind, String source, String reference, String subjectName,
            String parsedBy, String result, String resultDetail, String linkType, Long linkId, boolean retryable,
            boolean needsAttention) {
    }

    /**
     * {@code needsAttention}: the mail leaves something to do; the quick filter „Offen“ shows exactly these. The link
     * is only there for users who may open the record.
     */
    private InboxItem item(MailService.VisibleMail visible) {
        var m = visible.mail();
        return new InboxItem(m.getId(), m.getMailboxId(), visible.mailboxName(), visible.canEdit(), m.getReceivedAt(),
                m.getSender(), m.getSubject(), m.getHandler(), m.getKind(), m.getSource(), m.getReference(),
                m.getSubjectName(), m.getParsedBy(), m.getResult(), m.getResultDetail(),
                visible.linkable() ? m.getLinkType() : null, visible.linkable() ? m.getLinkId() : null, m.retryable(),
                mails.needsAttention(m));
    }

    record MailText(Long id, String subject, String text) {
    }

    @GetMapping("/mailboxes")
    MailboxesView mailboxes(@AuthenticationPrincipal LogisPrincipal me) {
        return new MailboxesView(mails.aiEnabled(), mailboxes.list(me.userId()).stream()
                .map(a -> view(a.mailbox(), a.role())).toList());
    }

    @PostMapping("/mailboxes")
    @ResponseStatus(HttpStatus.CREATED)
    MailboxView createMailbox(@RequestBody MailboxService.MailboxInput body,
            @AuthenticationPrincipal LogisPrincipal me) {
        return view(mailboxes.create(me.userId(), body), ShareRole.OWNER);
    }

    @PutMapping("/mailboxes/{id}")
    MailboxView saveMailbox(@PathVariable Long id, @RequestBody MailboxService.MailboxInput body,
            @AuthenticationPrincipal LogisPrincipal me) {
        return view(mailboxes.update(me.userId(), id, body), ShareRole.OWNER);
    }

    /** The folders of the entered account to choose from; a POST because it carries the password. */
    @PostMapping("/mailbox-folders")
    List<ImapClient.FolderInfo> foldersOfNewMailbox(@RequestBody MailboxService.MailboxInput body,
            @AuthenticationPrincipal LogisPrincipal me) {
        return mailboxes.listFolders(me.userId(), null, body);
    }

    @PostMapping("/mailboxes/{id}/folders")
    List<ImapClient.FolderInfo> folders(@PathVariable Long id, @RequestBody MailboxService.MailboxInput body,
            @AuthenticationPrincipal LogisPrincipal me) {
        return mailboxes.listFolders(me.userId(), id, body);
    }

    /** Consent to the admin export; only the user who set the mailbox up can change it. */
    @PutMapping("/mailboxes/{id}/export-consent")
    MailboxView exportConsent(@PathVariable Long id, @RequestBody ExportConsentRequest body,
            @AuthenticationPrincipal LogisPrincipal me) {
        return view(mailboxes.allowAdminExport(me.userId(), id, body.allowed()), ShareRole.OWNER);
    }

    @DeleteMapping("/mailboxes/{id}")
    ResponseEntity<Void> deleteMailbox(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        mailboxes.delete(me.userId(), id);
        return ResponseEntity.noContent().build();
    }

    /** Progress of the current or last fetch; {@code total} is null until the folders have been searched. */
    record FetchStatus(Long mailboxId, FetchRun.Kind kind, LocalDate from, Integer total, int checked, int created,
            FetchRun.State state, String error, Instant startedAt, Instant finishedAt) {

        static FetchStatus of(FetchRun r, ShareRole role) {
            return new FetchStatus(r.mailboxId(), r.kind(), r.from(), r.total(), r.checked(), r.created(), r.state(),
                    errorFor(r.error(), role), r.startedAt(), r.finishedAt());
        }
    }

    /** Error texts can name the server or folders, which only the user who set the mailbox up sees. */
    private static String errorFor(String error, ShareRole role) {
        return error == null || role == ShareRole.OWNER ? error : "Abruf fehlgeschlagen";
    }

    /** Empty body if the mailbox is switched off: then nothing is fetched. */
    @PostMapping("/mailboxes/{id}/poll")
    ResponseEntity<FetchStatus> pollNow(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        mailboxes.require(me.userId(), id, ShareRole.EDITOR);
        var run = mails.beginPoll(id, true);
        if (run == null) {
            return ResponseEntity.accepted().build();
        }
        executor.execute(() -> mails.run(run));
        return ResponseEntity.accepted().body(FetchStatus.of(run, ShareRole.EDITOR));
    }

    @PostMapping("/mailboxes/{id}/fetch-older")
    @ResponseStatus(HttpStatus.ACCEPTED)
    FetchStatus fetchOlder(@PathVariable Long id, @RequestBody FetchOlderRequest body,
            @AuthenticationPrincipal LogisPrincipal me) {
        mailboxes.require(me.userId(), id, ShareRole.EDITOR);
        var run = mails.beginOlder(id, body.from());
        executor.execute(() -> mails.run(run));
        return FetchStatus.of(run, ShareRole.EDITOR);
    }

    /** The current or last fetch of each mailbox the user can see; none for mailboxes not fetched since the start. */
    @GetMapping("/mailboxes/fetch-status")
    List<FetchStatus> fetchStatus(@AuthenticationPrincipal LogisPrincipal me) {
        return mailboxes.list(me.userId()).stream().flatMap(a -> mails.fetchRun(a.mailbox().getId())
                .map(run -> FetchStatus.of(run, a.role())).stream()).toList();
    }

    @GetMapping("/inbox")
    List<InboxItem> inbox(@AuthenticationPrincipal LogisPrincipal me) {
        return mails.inbox(me.userId()).stream().map(this::item).toList();
    }

    @GetMapping("/inbox/{id}/text")
    MailText text(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        var mail = mails.get(me.userId(), id);
        return new MailText(mail.getId(), mail.getSubject(), mail.getTextPreview());
    }

    /** The original mail in the mail view (change open-files). */
    @GetMapping("/inbox/{id}/original")
    MailView original(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return MailView.parse(mails.original(me.userId(), id));
    }

    @GetMapping("/inbox/{id}/original/attachments/{index}")
    ResponseEntity<byte[]> originalAttachment(@PathVariable Long id, @PathVariable int index,
            @RequestParam(defaultValue = "false") boolean inline, @AuthenticationPrincipal LogisPrincipal me) {
        var file = MailView.attachment(mails.original(me.userId(), id), index)
                .orElseThrow(() -> ApiException.notFound(MailService.NOT_FOUND));
        return MailFiles.response(file, inline);
    }

    @GetMapping("/inbox/{id}/original.eml")
    ResponseEntity<byte[]> originalFile(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        var raw = mails.original(me.userId(), id);
        return MailFiles.response(emlName(mails.get(me.userId(), id).getSubject(), id), "message/rfc822", raw, false);
    }

    /** The subject as file name without characters file systems reject, else "E-Mail <id>". */
    static String emlName(String subject, Long id) {
        var name = subject == null ? "" : subject.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").strip();
        if (name.length() > 100) {
            name = name.substring(0, 100).strip();
        }
        return (name.isEmpty() ? "E-Mail " + id : name) + ".eml";
    }

    @PostMapping("/inbox/{id}/retry")
    InboxItem retry(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return item(mails.visible(me.userId(), mails.retry(me.userId(), id)));
    }

    @PostMapping("/inbox/{id}/ignore")
    InboxItem ignore(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return item(mails.visible(me.userId(), mails.ignore(me.userId(), id)));
    }

    @DeleteMapping("/inbox/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        mails.delete(me.userId(), id);
        return ResponseEntity.noContent().build();
    }

    private MailboxView view(Mailbox m, ShareRole role) {
        var settings = role != ShareRole.OWNER ? null : new SettingsView(m.getHost(), m.getPort(), m.getUsername(),
                true, m.getFolders(), m.isUseTls(), m.getCutoffDate(), m.isAdminExportAllowed(),
                exportLog.last(m.getId()).map(e -> new LastExport(e.at(), e.mailCount(), e.adminName()))
                        .orElse(null));
        return new MailboxView(m.getId(), m.getName(), role, users.findById(m.getOwnerUserId())
                .map(User::getDisplayName).orElse(null), mailboxes.isShared(m.getId()), m.isEnabled(),
                m.getLastPollAt(), errorFor(m.getLastError(), role), settings);
    }
}
