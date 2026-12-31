package app.logis.core.mail;

import app.logis.core.sharing.ShareRole;
import app.logis.core.sharing.SharingService;
import app.logis.core.web.ApiException;
import app.logis.shared.SecretCipher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The mailboxes of a user and those shared with them. Only the user who set a mailbox up changes it; the connection
 * is tested before saving.
 */
@Service
@Transactional
class MailboxService {

    static final String UNREACHABLE = "Das Postfach ist nicht erreichbar oder die Anmeldung ist fehlgeschlagen";
    static final String NOT_FOUND = "Postfach nicht gefunden";
    static final int MAX_FOLDERS = 100;

    private final MailboxRepository mailboxes;
    private final ImapClient imap;
    private final SecretCipher cipher;
    private final Clock clock;
    private final SharingService sharing;

    MailboxService(MailboxRepository mailboxes, ImapClient imap, SecretCipher cipher, Clock clock,
            SharingService sharing) {
        this.sharing = sharing;
        this.clock = clock;
        this.mailboxes = mailboxes;
        this.imap = imap;
        this.cipher = cipher;
    }

    /** {@code password} may be empty to keep the stored one, as long as host and username stay the same. */
    record MailboxInput(String name, String host, Integer port, String username, String password, List<String> folders,
            Boolean useTls, LocalDate cutoffDate, Boolean enabled) {
    }

    /** A mailbox with the user's role on it. */
    record Accessible(Mailbox mailbox, ShareRole role) {
    }

    /** The user's own mailboxes first, then the shared ones, each by name. */
    @Transactional(readOnly = true)
    List<Accessible> list(Long userId) {
        var roles = sharing.rolesFor(Mailbox.SHARE_TYPE, userId, ShareRole.VIEWER);
        return mailboxes.findAllById(roles.keySet()).stream().map(m -> new Accessible(m, roles.get(m.getId())))
                .sorted(Comparator.comparing((Accessible a) -> a.role() != ShareRole.OWNER)
                        .thenComparing(a -> a.mailbox().getName(), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(a -> a.mailbox().getId())).toList();
    }

    /** The mailbox if the user has at least the role; 404 without a share, 403 for a role that is too low. */
    @Transactional(readOnly = true)
    Mailbox require(Long userId, Long mailboxId, ShareRole minimum) {
        var role = sharing.roleOf(Mailbox.SHARE_TYPE, mailboxId, userId)
                .orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (!role.atLeast(minimum)) {
            throw ApiException.forbidden("Dafür fehlt die Berechtigung.");
        }
        return mailboxes.findById(mailboxId).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
    }

    /** Whether anyone besides the owner sees the mailbox. */
    @Transactional(readOnly = true)
    boolean isShared(Long mailboxId) {
        return sharing.usersWithRole(Mailbox.SHARE_TYPE, mailboxId, ShareRole.VIEWER).size() > 1;
    }

    Mailbox create(Long userId, MailboxInput input) {
        var mailbox = save(new Mailbox(userId), Optional.empty(), input);
        sharing.grantOwner(Mailbox.SHARE_TYPE, mailbox.getId(), userId);
        return mailbox;
    }

    Mailbox update(Long userId, Long mailboxId, MailboxInput input) {
        var mailbox = require(userId, mailboxId, ShareRole.OWNER);
        return save(mailbox, Optional.of(mailbox), input);
    }

    private Mailbox save(Mailbox mailbox, Optional<Mailbox> existing, MailboxInput input) {
        var label = required(input.name(), "Bitte einen Namen angeben.");
        if (label.length() > 100) {
            throw ApiException.badRequest("Der Name ist zu lang.");
        }
        var connection = connection(input, existing);
        if (input.cutoffDate() == null) {
            throw ApiException.badRequest("Bitte einen Stichtag angeben.");
        }
        var folders = folders(input);
        // A folder chosen before may be gone by now; that must not keep the user from changing other settings.
        var known = existing.filter(m -> m.sameAccount(connection.host(), connection.username()))
                .map(Mailbox::getFolders).orElse(List.of());
        try {
            imap.test(connection, folders.stream().filter(name -> !known.contains(name)).toList());
        } catch (ImapClient.FolderException e) {
            throw ApiException.badRequest("Der Ordner „" + e.folder() + "“ kann nicht geöffnet werden.");
        } catch (ImapClient.ImapException e) {
            throw ApiException.badRequest(UNREACHABLE);
        }
        mailbox.apply(label, connection.host(), connection.port(), connection.username(),
                cipher.encrypt(connection.password()), folders, connection.useTls(), input.cutoffDate(),
                input.enabled() == null || input.enabled());
        return mailboxes.save(mailbox);
    }

    /**
     * The folders of the account the entered connection leads to; nothing is saved. {@code mailboxId} is null for a
     * mailbox that is not saved yet.
     */
    @Transactional(readOnly = true)
    List<ImapClient.FolderInfo> listFolders(Long userId, Long mailboxId, MailboxInput input) {
        var existing = mailboxId == null ? Optional.<Mailbox>empty()
                : Optional.of(require(userId, mailboxId, ShareRole.OWNER));
        try {
            return imap.folders(connection(input, existing));
        } catch (ImapClient.ImapException e) {
            throw ApiException.badRequest(UNREACHABLE);
        }
    }

    /** The checked connection data, with the stored password if none was entered and the connection is unchanged. */
    private ImapClient.Config connection(MailboxInput input, Optional<Mailbox> existing) {
        var host = required(input.host(), "Bitte den IMAP-Server angeben.");
        var username = required(input.username(), "Bitte den Benutzernamen angeben.");
        var useTls = input.useTls() == null || input.useTls();
        var port = input.port() != null ? input.port() : useTls ? 993 : 143;
        if (port < 1 || port > 65535) {
            throw ApiException.badRequest("Ungültiger Port.");
        }
        if (internal(host)) {
            throw ApiException.badRequest(UNREACHABLE);
        }
        String password;
        if (input.password() != null && !input.password().isEmpty()) {
            password = input.password();
        } else if (existing.isPresent() && existing.get().sameAccount(host, username)
                && existing.get().getPort() == port && existing.get().isUseTls() == useTls) {
            // The stored password only goes back to the same server the same way; any other connection needs it
            // typed again, so it never leaves unencrypted without the user's knowing.
            password = cipher.decrypt(existing.get().getPasswordEnc());
        } else {
            throw ApiException.badRequest("Bitte das Passwort angeben.");
        }
        return new ImapClient.Config(host, port, username, password, useTls);
    }

    private static List<String> folders(MailboxInput input) {
        var names = input.folders() == null ? List.<String>of() : input.folders().stream()
                .filter(name -> name != null && !name.isBlank())
                .map(name -> ImapClient.INBOX.equalsIgnoreCase(name) ? ImapClient.INBOX : name).distinct().toList();
        if (names.isEmpty()) {
            throw ApiException.badRequest("Bitte mindestens einen Ordner auswählen.");
        }
        if (names.size() > MAX_FOLDERS) {
            throw ApiException.badRequest("Es können höchstens " + MAX_FOLDERS + " Ordner ausgewählt werden.");
        }
        if (names.stream().anyMatch(name -> name.length() > 255)) {
            throw ApiException.badRequest("Die Eingabe ist zu lang.");
        }
        return names;
    }

    /** Services of the Logis installation itself and link-local addresses (cloud metadata) are no mail servers. */
    static boolean internal(String host) {
        var name = host.strip().toLowerCase(java.util.Locale.ROOT);
        if (INTERNAL_HOSTS.contains(name)) {
            return true;
        }
        return name.startsWith("169.254.") || name.startsWith("[fe80:") || name.startsWith("fe80:");
    }

    private static final java.util.Set<String> INTERNAL_HOSTS = java.util.Set.of("db", "backend", "frontend", "backup",
            "metadata.google.internal");

    /** Only the user who set the mailbox up decides (design D1 of admin-mail-export). */
    Mailbox allowAdminExport(Long userId, Long mailboxId, boolean allowed) {
        var mailbox = require(userId, mailboxId, ShareRole.OWNER);
        mailbox.allowAdminExport(allowed, clock.instant());
        return mailbox;
    }

    /** Removes the mailbox and its shares; its mails stay with the user who set it up. */
    void delete(Long userId, Long mailboxId) {
        var mailbox = require(userId, mailboxId, ShareRole.OWNER);
        sharing.deleteAll(Mailbox.SHARE_TYPE, mailboxId);
        mailboxes.delete(mailbox);
    }

    private static String required(String value, String message) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest(message);
        }
        if (value.strip().length() > 255) {
            throw ApiException.badRequest("Die Eingabe ist zu lang.");
        }
        return value.strip();
    }
}
