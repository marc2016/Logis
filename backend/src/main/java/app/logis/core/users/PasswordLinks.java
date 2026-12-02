package app.logis.core.users;

import app.logis.core.mail.MailSender;
import app.logis.core.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;

/**
 * Links to choose a password (change user-invitations, design D1, D4): created with an invitation or a reset, sent
 * by mail, stored only as a hash, usable once and only the newest per user.
 */
@Service
@Transactional
class PasswordLinks {

    static final String NO_MAIL = "Für Einladungen bitte zuerst den Mailserver einrichten.";
    static final String SEND_FAILED = "Die Mail konnte nicht gesendet werden. Bitte den Mailserver prüfen.";
    static final String INVALID = "Der Link ist abgelaufen oder wurde schon benutzt.";
    static final Duration INVITE_VALIDITY = Duration.ofDays(7);
    static final Duration RESET_VALIDITY = Duration.ofHours(24);
    private static final SecureRandom RANDOM = new SecureRandom();

    enum Purpose {
        INVITE, RESET, FORGOT
    }

    static final Duration FORGOT_VALIDITY = Duration.ofHours(1);
    static final int FORGOT_PER_HOUR = 3;
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(PasswordLinks.class);

    /** A link that may still be used. */
    record Open(Long linkId, Long userId, Purpose purpose) {
    }

    private final JdbcTemplate jdbc;
    private final MailSender mail;
    private final Clock clock;
    private final String publicUrl;
    private final org.springframework.core.task.TaskExecutor executor;

    PasswordLinks(JdbcTemplate jdbc, MailSender mail, Clock clock,
            @Value("${logis.auth.public-url:}") String publicUrl,
            @org.springframework.beans.factory.annotation.Qualifier("applicationTaskExecutor")
            org.springframework.core.task.TaskExecutor executor) {
        this.executor = executor;
        this.jdbc = jdbc;
        this.mail = mail;
        this.clock = clock;
        this.publicUrl = publicUrl == null ? "" : publicUrl.trim().replaceAll("/+$", "");
    }

    /** Throws the message of the spec while mails cannot be sent or no public address is known. */
    void requireMail() {
        if (!mail.configured() || publicUrl.isEmpty()) {
            throw ApiException.conflict(NO_MAIL);
        }
    }

    /** Replaces the user's open links with a new one and mails it; a failed send throws and rolls back. */
    void send(User user, Purpose purpose) {
        requireMail();
        var link = create(user, purpose);
        try {
            mail.send(user.getEmail(), subject(purpose), text(user, purpose, link));
        } catch (MailSender.MailSendException ex) {
            throw ex.notConfigured() ? ApiException.conflict(NO_MAIL) : ApiException.conflict(SEND_FAILED);
        }
    }

    /**
     * A forgotten-password link the user requested (change password-forgotten, design D2): quietly nothing without
     * mail or after 3 links in the last hour; the mail goes out after commit, so the answer does not wait for it.
     */
    void sendForgotten(User user) {
        if (!mail.configured() || publicUrl.isEmpty() || user.getEmail() == null) {
            return;
        }
        var recent = jdbc.queryForObject("SELECT count(*) FROM core.password_links WHERE user_id = ? AND purpose = 'FORGOT' "
                + "AND created_at > ?", Integer.class, user.getId(), Timestamp.from(clock.instant().minus(Duration.ofHours(1))));
        if (recent != null && recent >= FORGOT_PER_HOUR) {
            return;
        }
        var link = create(user, Purpose.FORGOT);
        var to = user.getEmail();
        var text = text(user, Purpose.FORGOT, link);
        Runnable sendIt = () -> executor.execute(() -> {
            try {
                mail.send(to, subject(Purpose.FORGOT), text);
            } catch (RuntimeException ex) {
                log.warn("Forgotten-password mail could not be sent: {}", ex.getMessage());
            }
        });
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            sendIt.run();
                        }
                    });
        } else {
            sendIt.run();
        }
    }

    /** Stores a new link and returns its address; INVITE and RESET replace all open links, FORGOT only FORGOT ones. */
    private String create(User user, Purpose purpose) {
        var token = token();
        var validity = switch (purpose) {
            case INVITE -> INVITE_VALIDITY;
            case RESET -> RESET_VALIDITY;
            case FORGOT -> FORGOT_VALIDITY;
        };
        if (purpose == Purpose.FORGOT) {
            // Expired instead of deleted, so they still count towards the limit per hour.
            jdbc.update("UPDATE core.password_links SET expires_at = ? WHERE user_id = ? AND used_at IS NULL "
                    + "AND purpose = 'FORGOT' AND expires_at > ?", Timestamp.from(clock.instant()), user.getId(),
                    Timestamp.from(clock.instant()));
        } else {
            jdbc.update("DELETE FROM core.password_links WHERE user_id = ? AND used_at IS NULL", user.getId());
        }
        jdbc.update("INSERT INTO core.password_links (user_id, token_hash, purpose, expires_at, created_at) "
                        + "VALUES (?, ?, ?, ?, ?)", user.getId(), hash(token), purpose.name(),
                Timestamp.from(clock.instant().plus(validity)), Timestamp.from(clock.instant()));
        return publicUrl + "/passwort/" + token;
    }

    private static String subject(Purpose purpose) {
        return switch (purpose) {
            case INVITE -> "Einladung zu Logis";
            case RESET, FORGOT -> "Neues Passwort für Logis";
        };
    }

    private static String text(User user, Purpose purpose, String link) {
        return switch (purpose) {
            case INVITE -> """
                    Hallo %s,

                    du wurdest zu Logis eingeladen. Dein Benutzername: %s

                    Lege hier dein Passwort fest (der Link gilt 7 Tage):
                    %s

                    Danach meldest du dich an und richtest die Zwei-Faktor-Anmeldung ein.
                    """.formatted(user.getDisplayName(), user.getUsername(), link);
            case RESET -> """
                    Hallo %s,

                    ein Admin hat dein Passwort für Logis zurückgesetzt. Dein Benutzername: %s

                    Lege hier ein neues Passwort fest (der Link gilt 24 Stunden):
                    %s

                    Wenn du das nicht erwartet hast, melde dich bitte bei einem Admin.
                    """.formatted(user.getDisplayName(), user.getUsername(), link);
            case FORGOT -> """
                    Hallo %s,

                    für dein Konto in Logis wurde ein neues Passwort angefordert. Dein Benutzername: %s

                    Lege hier ein neues Passwort fest (der Link gilt 1 Stunde):
                    %s

                    Wenn du das nicht warst, kannst du diese Mail ignorieren: dein bisheriges Passwort gilt weiter.
                    """.formatted(user.getDisplayName(), user.getUsername(), link);
        };
    }

    /** The open link of a token, if it exists, is unused and has not expired. */
    @Transactional(readOnly = true)
    Optional<Open> open(String token) {
        if (token == null || token.length() > 100) {
            return Optional.empty();
        }
        return jdbc.query("SELECT id, user_id, purpose FROM core.password_links WHERE token_hash = ? "
                        + "AND used_at IS NULL AND expires_at > ?",
                (rs, i) -> new Open(rs.getLong(1), rs.getLong(2), Purpose.valueOf(rs.getString(3))),
                hash(token), Timestamp.from(clock.instant())).stream().findFirst();
    }

    void markUsed(Long linkId) {
        jdbc.update("UPDATE core.password_links SET used_at = ? WHERE id = ?", Timestamp.from(clock.instant()), linkId);
    }

    /** Users who were invited and have not chosen a password through a link yet. */
    @Transactional(readOnly = true)
    Set<Long> pendingInvitations() {
        return Set.copyOf(jdbc.queryForList("SELECT DISTINCT user_id FROM core.password_links l WHERE purpose = 'INVITE' "
                + "AND NOT EXISTS (SELECT 1 FROM core.password_links u WHERE u.user_id = l.user_id "
                + "AND u.used_at IS NOT NULL)", Long.class));
    }

    /** A secret nobody knows, for users who have not chosen a password yet. */
    static String unusableSecret() {
        return token();
    }

    private static String token() {
        var bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
