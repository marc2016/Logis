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
        INVITE, RESET
    }

    /** A link that may still be used. */
    record Open(Long linkId, Long userId, Purpose purpose) {
    }

    private final JdbcTemplate jdbc;
    private final MailSender mail;
    private final Clock clock;
    private final String publicUrl;

    PasswordLinks(JdbcTemplate jdbc, MailSender mail, Clock clock,
            @Value("${logis.auth.public-url:}") String publicUrl) {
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
        var token = token();
        var validity = purpose == Purpose.INVITE ? INVITE_VALIDITY : RESET_VALIDITY;
        jdbc.update("DELETE FROM core.password_links WHERE user_id = ? AND used_at IS NULL", user.getId());
        jdbc.update("INSERT INTO core.password_links (user_id, token_hash, purpose, expires_at) VALUES (?, ?, ?, ?)",
                user.getId(), hash(token), purpose.name(), Timestamp.from(clock.instant().plus(validity)));
        var link = publicUrl + "/passwort/" + token;
        var text = purpose == Purpose.INVITE ? """
                Hallo %s,

                du wurdest zu Logis eingeladen. Dein Benutzername: %s

                Lege hier dein Passwort fest (der Link gilt 7 Tage):
                %s

                Danach meldest du dich an und richtest die Zwei-Faktor-Anmeldung ein.
                """.formatted(user.getDisplayName(), user.getUsername(), link) : """
                Hallo %s,

                ein Admin hat dein Passwort für Logis zurückgesetzt. Dein Benutzername: %s

                Lege hier ein neues Passwort fest (der Link gilt 24 Stunden):
                %s

                Wenn du das nicht erwartet hast, melde dich bitte bei einem Admin.
                """.formatted(user.getDisplayName(), user.getUsername(), link);
        try {
            mail.send(user.getEmail(), purpose == Purpose.INVITE ? "Einladung zu Logis" : "Neues Passwort für Logis",
                    text);
        } catch (MailSender.MailSendException ex) {
            throw ex.notConfigured() ? ApiException.conflict(NO_MAIL) : ApiException.conflict(SEND_FAILED);
        }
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
