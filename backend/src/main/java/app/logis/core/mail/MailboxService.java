package app.logis.core.mail;

import app.logis.core.web.ApiException;
import app.logis.shared.SecretCipher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

/** The user's own mailbox settings; the connection is tested before saving. */
@Service
@Transactional
class MailboxService {

    static final String UNREACHABLE = "Das Postfach ist nicht erreichbar oder die Anmeldung ist fehlgeschlagen";

    private final MailboxRepository mailboxes;
    private final ImapClient imap;
    private final SecretCipher cipher;
    private final Clock clock;

    MailboxService(MailboxRepository mailboxes, ImapClient imap, SecretCipher cipher, Clock clock) {
        this.clock = clock;
        this.mailboxes = mailboxes;
        this.imap = imap;
        this.cipher = cipher;
    }

    /** {@code password} may be empty to keep the stored one, as long as host and username stay the same. */
    record MailboxInput(String host, Integer port, String username, String password, String folder, Boolean useTls,
            LocalDate cutoffDate, Boolean enabled) {
    }

    @Transactional(readOnly = true)
    Optional<Mailbox> get(Long userId) {
        return mailboxes.findById(userId);
    }

    Mailbox save(Long userId, MailboxInput input) {
        var host = required(input.host(), "Bitte den IMAP-Server angeben.");
        var username = required(input.username(), "Bitte den Benutzernamen angeben.");
        var folder = input.folder() == null || input.folder().isBlank() ? "INBOX" : input.folder().strip();
        var useTls = input.useTls() == null || input.useTls();
        var port = input.port() != null ? input.port() : useTls ? 993 : 143;
        if (port < 1 || port > 65535) {
            throw ApiException.badRequest("Ungültiger Port.");
        }
        if (internal(host)) {
            throw ApiException.badRequest(UNREACHABLE);
        }
        if (input.cutoffDate() == null) {
            throw ApiException.badRequest("Bitte einen Stichtag angeben.");
        }
        var existing = mailboxes.findById(userId);
        String password;
        if (input.password() != null && !input.password().isEmpty()) {
            password = input.password();
        } else if (existing.isPresent() && existing.get().getHost().equalsIgnoreCase(host)
                && existing.get().getUsername().equals(username) && existing.get().getPort() == port
                && existing.get().isUseTls() == useTls) {
            // The stored password only goes back to the same server the same way; any other connection needs it
            // typed again, so it never leaves unencrypted without the user's knowing.
            password = cipher.decrypt(existing.get().getPasswordEnc());
        } else {
            throw ApiException.badRequest("Bitte das Passwort angeben.");
        }
        try {
            imap.test(new ImapClient.Config(host, port, username, password, folder, useTls));
        } catch (ImapClient.ImapException e) {
            throw ApiException.badRequest(UNREACHABLE);
        }
        var mailbox = existing.orElseGet(() -> new Mailbox(userId));
        mailbox.apply(host, port, username, cipher.encrypt(password), folder, useTls, input.cutoffDate(),
                input.enabled() == null || input.enabled());
        return mailboxes.save(mailbox);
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

    /** Only the owner calls this, through their own mailbox settings (design D1 of admin-mail-export). */
    Mailbox allowAdminExport(Long userId, boolean allowed) {
        var mailbox = mailboxes.findById(userId).orElseThrow(() -> ApiException.notFound("Kein Postfach eingerichtet"));
        mailbox.allowAdminExport(allowed, clock.instant());
        return mailbox;
    }

    void delete(Long userId) {
        mailboxes.findById(userId).ifPresent(mailboxes::delete);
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
