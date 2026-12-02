package app.logis.core.users;

import app.logis.IntegrationTest;
import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** „Passwort vergessen?“ (change password-forgotten). Invented names and addresses. */
@TestPropertySource(properties = "logis.auth.public-url=https://logis.example.org")
class PasswordForgottenTest extends IntegrationTest {

    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(ServerSetupTest.SMTP)
            .withConfiguration(GreenMailConfiguration.aConfig().withUser("logis", "geheim"));

    private static final Pattern LINK = Pattern.compile("https://logis\\.example\\.org/passwort/([A-Za-z0-9_-]+)");
    private static final String FORGOTTEN = "/api/auth/password-forgotten";

    @Autowired
    JdbcTemplate jdbc;

    private TestUser anna;
    private String address;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM core.smtp_settings");
        jdbc.update("INSERT INTO core.smtp_settings (id, host, port, security, username, password_enc, from_address, "
                        + "updated_at) VALUES (1, 'localhost', ?, 'NONE', 'logis', ?, 'logis@example.org', ?)",
                greenMail.getSmtp().getPort(), cipher.encrypt("geheim"), Timestamp.from(Instant.now()));
        anna = createUser(Role.USER, true);
        address = "anna" + anna.id() + "@example.org";
        var user = users.findById(anna.id()).orElseThrow();
        user.setEmail(address);
        users.save(user);
    }

    private List<MimeMessage> mailsTo(String to) {
        return Arrays.stream(greenMail.getReceivedMessages()).filter(m -> {
            try {
                return m.getAllRecipients()[0].toString().equals(to);
            } catch (Exception e) {
                return false;
            }
        }).toList();
    }

    /** Waits for the mails sent after the answer. */
    private List<MimeMessage> awaitMails(String to, int count) throws Exception {
        for (int i = 0; i < 100 && mailsTo(to).size() < count; i++) {
            Thread.sleep(50);
        }
        return mailsTo(to);
    }

    private String token(MimeMessage mail) throws Exception {
        var matcher = LINK.matcher((String) mail.getContent());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private void forgotten(String login) throws Exception {
        postJson(FORGOTTEN, Map.of("login", login), null).andExpect(status().isNoContent());
    }

    @Test
    void linkByAddressOldPasswordUntilUsedAndSecondFactorStays() throws Exception {
        forgotten(address.toUpperCase());
        var mails = awaitMails(address, 1);
        assertThat(mails).hasSize(1);
        assertThat(mails.getFirst().getSubject()).isEqualTo("Neues Passwort für Logis");
        assertThat((String) mails.getFirst().getContent()).contains(anna.username(), "1 Stunde");

        // The old password still works until the link is used.
        login(anna);
        var token = token(mails.getFirst());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                "/api/auth/password-link/" + token)).andExpect(jsonPath("$.purpose").value("FORGOT"));
        postJson("/api/auth/password-link/" + token, Map.of("password", "neues-eigenes-pw-3"), null)
                .andExpect(status().isNoContent());

        postJson("/api/auth/login", Map.of("username", anna.username(), "password", anna.password()), null)
                .andExpect(status().isUnauthorized());
        clock.advance(Duration.ofSeconds(31));
        var session = passwordStep(new TestUser(anna.id(), anna.username(), "neues-eigenes-pw-3", anna.totpSecret()));
        getWith("/api/auth/me", session).andExpect(jsonPath("$.stage").value("TOTP_REQUIRED"));
    }

    @Test
    void unknownAccountsAndTheLimitPerHour() throws Exception {
        forgotten("niemand");
        forgotten("niemand@example.org");
        forgotten("");
        for (int i = 0; i < 4; i++) {
            forgotten(anna.username());
        }
        Thread.sleep(500);
        var mails = awaitMails(address, 3);
        assertThat(mails).hasSize(3);
        // Only the newest forgotten-password link works.
        var first = token(mails.getFirst());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                "/api/auth/password-link/" + first)).andExpect(status().isGone());

        clock.advance(Duration.ofMinutes(61));
        forgotten(anna.username());
        assertThat(awaitMails(address, 4)).hasSize(4);
        // The link of a forgotten password lasts one hour.
        var newest = token(mailsTo(address).getLast());
        clock.advance(Duration.ofMinutes(61));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                "/api/auth/password-link/" + newest)).andExpect(status().isGone());
    }

    @Test
    void invitationsAndAdminLinksStayValid() throws Exception {
        var admin = login(createUser(Role.ADMIN, true));
        var name = "erika" + System.nanoTime() % 1_000_000;
        postJson("/api/admin/users", Map.of("username", name, "role", "USER", "email", name + "@example.org"), admin)
                .andExpect(status().isCreated());
        var invitation = token(awaitMails(name + "@example.org", 1).getFirst());
        // An invited user who has not chosen a password gets no forgotten-password mail.
        forgotten(name);
        Thread.sleep(500);
        assertThat(mailsTo(name + "@example.org")).hasSize(1);

        postJson("/api/admin/users/" + anna.id() + "/reset-password", Map.of(), admin).andExpect(status().isOk());
        var reset = token(awaitMails(address, 1).getFirst());
        forgotten(address);
        awaitMails(address, 2);
        for (var token : List.of(invitation, reset)) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/auth/password-link/" + token)).andExpect(status().isOk());
        }
    }

    @Test
    void disabledUsersAndNoMailServerGetNothing() throws Exception {
        var bert = createUser(Role.USER, true);
        var user = users.findById(bert.id()).orElseThrow();
        user.setEmail("bert" + bert.id() + "@example.org");
        user.setEnabled(false);
        users.save(user);
        forgotten(bert.username());
        jdbc.update("DELETE FROM core.smtp_settings");
        forgotten(anna.username());
        Thread.sleep(500);
        assertThat(mailsTo("bert" + bert.id() + "@example.org")).isEmpty();
        assertThat(mailsTo(address)).isEmpty();
    }
}
