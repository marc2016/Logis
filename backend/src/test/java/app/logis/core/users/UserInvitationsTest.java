package app.logis.core.users;

import app.logis.IntegrationTest;
import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Inviting users and resetting passwords by mailed link (change user-invitations). Invented names and addresses. */
@TestPropertySource(properties = "logis.auth.public-url=https://logis.example.org")
class UserInvitationsTest extends IntegrationTest {

    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(ServerSetupTest.SMTP)
            .withConfiguration(GreenMailConfiguration.aConfig().withUser("logis", "geheim"));

    private static final Pattern LINK = Pattern.compile("https://logis\\.example\\.org/passwort/([A-Za-z0-9_-]+)");
    private static final String LINKS = "/api/auth/password-link/";

    @Autowired
    JdbcTemplate jdbc;

    private MockHttpSession admin;

    @BeforeEach
    void setUp() throws Exception {
        settings(greenMail.getSmtp().getPort());
        admin = login(createUser(Role.ADMIN, true));
    }

    private void settings(int port) {
        jdbc.update("DELETE FROM core.smtp_settings");
        jdbc.update("INSERT INTO core.smtp_settings (id, host, port, security, username, password_enc, from_address, "
                        + "updated_at) VALUES (1, 'localhost', ?, 'NONE', 'logis', ?, 'logis@example.org', ?)", port,
                cipher.encrypt("geheim"), Timestamp.from(Instant.now()));
    }

    private Map<String, Object> invitation(String name) {
        return new HashMap<>(Map.of("username", name, "displayName", "Erika Musterfrau", "role", "USER",
                "email", name + "@example.org"));
    }

    private Long invite(String name) throws Exception {
        var body = postJson("/api/admin/users", invitation(name), admin).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    /** The token of the newest mail to the address. */
    private String lastToken(String address) throws Exception {
        var mails = Arrays.stream(greenMail.getReceivedMessages()).filter(m -> {
            try {
                return m.getAllRecipients()[0].toString().equals(address);
            } catch (Exception e) {
                return false;
            }
        }).toList();
        assertThat(mails).isNotEmpty();
        var matcher = LINK.matcher((String) mails.getLast().getContent());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private org.springframework.test.web.servlet.ResultActions anonymous(String url) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url));
    }

    private org.springframework.test.web.servlet.ResultActions patchJson(String url, Object body, MockHttpSession s)
            throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(url)
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)).session(s));
    }

    private static String name() {
        return "erika" + System.nanoTime() % 1_000_000;
    }

    @Test
    void inviteChoosePasswordAndSignInWithTwoFactorSetup() throws Exception {
        var name = name();
        var id = invite(name);
        getWith("/api/admin/users", admin)
                .andExpect(jsonPath("$[?(@.id == " + id + ")].invitationPending").value(true))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].totpEnabled").value(false));
        var mail = Arrays.stream(greenMail.getReceivedMessages()).toList().getLast();
        assertThat(mail.getSubject()).isEqualTo("Einladung zu Logis");
        assertThat((String) mail.getContent()).contains(name, "7 Tage");

        var token = lastToken(name + "@example.org");
        anonymous(LINKS + token).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(name))
                .andExpect(jsonPath("$.purpose").value("INVITE"));
        postJson(LINKS + token, Map.of("password", "kurz"), null).andExpect(status().isBadRequest());
        postJson(LINKS + token, Map.of("password", "mein-eigenes-pw-1"), null).andExpect(status().isNoContent());

        // Used once only; the invitation is no longer open.
        anonymous(LINKS + token).andExpect(status().isGone())
                .andExpect(jsonPath("$.detail").value("Der Link ist abgelaufen oder wurde schon benutzt."));
        getWith("/api/admin/users", admin)
                .andExpect(jsonPath("$[?(@.id == " + id + ")].invitationPending").value(false));
        postJson("/api/admin/users/" + id + "/resend-invitation", Map.of(), admin).andExpect(status().isConflict());
        // From now on only the user changes the address that reset links go to; the same address is still fine.
        patchJson("/api/admin/users/" + id, Map.of("email", "fremd@example.org"), admin)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Die E-Mail-Adresse ändert die Person selbst unter „Mein Konto“."));
        patchJson("/api/admin/users/" + id, Map.of("email", name + "@example.org", "displayName", "Erika M."), admin)
                .andExpect(status().isOk());

        var session = passwordStep(new TestUser(id, name, "mein-eigenes-pw-1", null));
        getWith("/api/auth/me", session).andExpect(jsonPath("$.stage").value("TOTP_ENROLLMENT_REQUIRED"));
        // The invited user gets a personal owner like every new user.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.legal_entities WHERE manager_user_id = ? AND personal",
                Integer.class, id)).isEqualTo(1);
    }

    @Test
    void resendMakesTheFirstLinkInvalidAndLinksExpire() throws Exception {
        var name = name();
        var id = invite(name);
        var first = lastToken(name + "@example.org");
        postJson("/api/admin/users/" + id + "/resend-invitation", Map.of(), admin).andExpect(status().isOk());
        var second = lastToken(name + "@example.org");
        assertThat(second).isNotEqualTo(first);
        anonymous(LINKS + first).andExpect(status().isGone());
        anonymous(LINKS + second).andExpect(status().isOk());

        clock.advance(Duration.ofDays(8));
        anonymous(LINKS + second).andExpect(status().isGone());
    }

    @Test
    void duplicateNameMissingAddressAndNoMailServer() throws Exception {
        var name = name();
        invite(name);
        postJson("/api/admin/users", invitation(name.toUpperCase()), admin)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Benutzername ist bereits vergeben"));
        var noAddress = invitation(name());
        noAddress.remove("email");
        postJson("/api/admin/users", noAddress, admin).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Bitte eine gültige E-Mail-Adresse angeben."));

        jdbc.update("DELETE FROM core.smtp_settings");
        var other = name();
        postJson("/api/admin/users", invitation(other), admin)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Für Einladungen bitte zuerst den Mailserver einrichten."));
        assertThat(users.findByUsernameIgnoreCase(other)).isEmpty();
    }

    @Test
    void failedSendCreatesNoUser() throws Exception {
        settings(1); // nothing listens on port 1
        var name = name();
        postJson("/api/admin/users", invitation(name), admin).andExpect(status().isConflict());
        assertThat(users.findByUsernameIgnoreCase(name)).isEmpty();
    }

    @Test
    void resetSendsALinkAndTheOldPasswordStopsWorking() throws Exception {
        var anna = createUser(Role.USER, true);
        var user = users.findById(anna.id()).orElseThrow();
        user.setEmail("anna@example.org");
        users.save(user);
        var session = login(anna);

        postJson("/api/admin/users/" + anna.id() + "/reset-password", Map.of(), admin).andExpect(status().isOk());
        getWith("/api/modules", session).andExpect(status().isUnauthorized());
        postJson("/api/auth/login", Map.of("username", anna.username(), "password", anna.password()), null)
                .andExpect(status().isUnauthorized());
        var mail = Arrays.stream(greenMail.getReceivedMessages()).toList().getLast();
        assertThat(mail.getSubject()).isEqualTo("Neues Passwort für Logis");

        var token = lastToken("anna@example.org");
        anonymous(LINKS + token).andExpect(jsonPath("$.purpose").value("RESET"));
        postJson(LINKS + token, Map.of("password", "wieder-mein-pw-2"), null).andExpect(status().isNoContent());
        clock.advance(Duration.ofSeconds(31));
        login(new TestUser(anna.id(), anna.username(), "wieder-mein-pw-2", anna.totpSecret()));

        // A reset link expires after 24 hours.
        postJson("/api/admin/users/" + anna.id() + "/reset-password", Map.of(), admin).andExpect(status().isOk());
        var expired = lastToken("anna@example.org");
        clock.advance(Duration.ofHours(25));
        anonymous(LINKS + expired).andExpect(status().isGone());

        // Without a mail server the password stays as it is (the admin signs in again after 25 hours).
        admin = login(createUser(Role.ADMIN, true));
        jdbc.update("DELETE FROM core.smtp_settings");
        var bert = createUser(Role.USER, true);
        postJson("/api/admin/users/" + bert.id() + "/reset-password", Map.of(), admin).andExpect(status().isConflict());
        clock.advance(Duration.ofSeconds(31));
        login(bert);
    }

    @Test
    void linkOfADisabledUserDoesNotWork() throws Exception {
        var name = name();
        var id = invite(name);
        var token = lastToken(name + "@example.org");
        patchJson("/api/admin/users/" + id, Map.of("enabled", false), admin).andExpect(status().isOk());
        anonymous(LINKS + token).andExpect(status().isGone());
        postJson(LINKS + token, Map.of("password", "mein-eigenes-pw-1"), null).andExpect(status().isGone());
        anonymous(LINKS + "unbekannt").andExpect(status().isGone());
    }
}
