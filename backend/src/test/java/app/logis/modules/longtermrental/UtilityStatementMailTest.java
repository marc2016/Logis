package app.logis.modules.longtermrental;

import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Mailing a settled utility statement to the tenants (change utility-statement-mail). Invented names and addresses. */
class UtilityStatementMailTest extends LongTermRentalTest {

    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(ServerSetupTest.SMTP)
            .withConfiguration(GreenMailConfiguration.aConfig().withUser("logis", "geheim"));

    private static final String STATEMENTS = "/api/longtermrental/utility-statements";

    private Actor anna;
    private long[] house;
    private Long statement;

    private Map<String, Object> tenant(String name, String email) {
        var t = new HashMap<String, Object>();
        t.put("name", name);
        t.put("email", email);
        return t;
    }

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("DELETE FROM core.smtp_settings");
        jdbc.update("INSERT INTO core.smtp_settings (id, host, port, security, username, password_enc, from_address, "
                        + "updated_at) VALUES (1, 'localhost', ?, 'NONE', 'logis', ?, 'logis@example.org', ?)",
                greenMail.getSmtp().getPort(), cipher.encrypt("geheim"), Timestamp.from(Instant.now()));
        clock.set(Instant.parse("2028-03-15T10:00:00Z"));
        anna = actor();
        jdbc.update("UPDATE core.users SET email = ? WHERE id = ?", "anna" + anna.id() + "@example.org", anna.id());
        house = rentalHouse(anna);
        var first = body(house[1], LocalDate.of(2027, 1, 1), null, "650.00");
        first.put("tenants", List.of(tenant("Erika Musterfrau", "erika@example.org"),
                tenant("Jonas Beispiel", "jonas@example.org")));
        postJson(TENANCIES, first, anna.session()).andExpect(status().isCreated());
        var second = body(house[2], LocalDate.of(2027, 1, 1), null, "500.00");
        second.put("tenants", List.of(tenant("Max Mustermann", null)));
        postJson(TENANCIES, second, anna.session()).andExpect(status().isCreated());
        var cost = new HashMap<String, Object>(Map.of("date", "2027-06-01", "amount", "1000.00",
                "counterparty", "Stadtkasse", "allocation", "UNITS"));
        postJson("/api/properties/" + house[0] + "/costs", cost, anna.session()).andExpect(status().isCreated());
        statement = id(postJson(STATEMENTS, Map.of("propertyId", house[0]), anna.session()).andExpect(status().isCreated()));
    }

    private List<MimeMessage> mailsTo(String to) {
        return Arrays.stream(greenMail.getReceivedMessages()).filter(m -> {
            try {
                return Arrays.stream(m.getAllRecipients()).anyMatch(a -> a.toString().equals(to));
            } catch (Exception e) {
                return false;
            }
        }).toList();
    }

    /** The plain text of a possibly nested multipart mail. */
    private static String text(Multipart parts) throws Exception {
        for (int i = 0; i < parts.getCount(); i++) {
            var part = parts.getBodyPart(i);
            if (part.getContent() instanceof Multipart nested) {
                var found = text(nested);
                if (found != null) {
                    return found;
                }
            } else if (part.isMimeType("text/plain")) {
                return (String) part.getContent();
            }
        }
        return null;
    }

    @Test
    void sendToAllWithCopyAndPdfAndNameTenantsWithoutAddress() throws Exception {
        postJson(STATEMENTS + "/" + statement + "/send", Map.of("tenancyIds", List.of()), anna.session())
                .andExpect(status().isConflict());
        postJson(STATEMENTS + "/" + statement + "/settle", Map.of(), anna.session()).andExpect(status().isOk());

        postJson(STATEMENTS + "/" + statement + "/send", Map.of("tenancyIds", List.of()), anna.session())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.problems", contains("Max Mustermann: keine E-Mail-Adresse")))
                .andExpect(jsonPath("$.statement.results[?(@.tenants[0] == 'Erika Musterfrau')].sentAt",
                        contains(notNullValue())))
                .andExpect(jsonPath("$.statement.results[?(@.tenants[0] == 'Erika Musterfrau')].sentTo",
                        contains("erika@example.org, jonas@example.org")))
                .andExpect(jsonPath("$.statement.results[?(@.tenants[0] == 'Max Mustermann')].withoutEmail[0]")
                        .value("Max Mustermann"));

        // GreenMail keeps one copy per recipient: Erika, Jonas and Anna's copy of the same mail.
        var mails = mailsTo("erika@example.org");
        assertThat(mails).hasSize(3);
        var mail = mails.getFirst();
        assertThat(mail.getSubject()).isEqualTo("Nebenkostenabrechnung 2027");
        assertThat(mail.getRecipients(Message.RecipientType.TO)).extracting(Object::toString)
                .containsExactly("erika@example.org", "jonas@example.org");
        assertThat(mail.getRecipients(Message.RecipientType.CC)).extracting(Object::toString)
                .containsExactly("anna" + anna.id() + "@example.org");
        var parts = (Multipart) mail.getContent();
        assertThat(text(parts)).contains("Guten Tag Erika Musterfrau, Jonas Beispiel",
                "Nebenkostenabrechnung 2027", "Guthaben");
        assertThat(parts.getBodyPart(1).getFileName()).isEqualTo("Nebenkostenabrechnung 2027.pdf");
        assertThat(new String(parts.getBodyPart(1).getInputStream().readNBytes(5))).isEqualTo("%PDF-");

        // Sending again works; only the chosen tenancy.
        var erika = jdbc.queryForObject("SELECT tenancy_id FROM longtermrental.utility_statement_results r "
                + "JOIN longtermrental.tenancies t ON t.id = r.tenancy_id WHERE r.statement_id = ? AND t.unit_id = ?",
                Long.class, statement, house[1]);
        postJson(STATEMENTS + "/" + statement + "/send", Map.of("tenancyIds", List.of(erika)), anna.session())
                .andExpect(status().isOk()).andExpect(jsonPath("$.problems").isEmpty());
        assertThat(mailsTo("erika@example.org")).hasSize(6);
    }

    @Test
    void viewersCannotSendAndNoMailServer() throws Exception {
        postJson(STATEMENTS + "/" + statement + "/settle", Map.of(), anna.session()).andExpect(status().isOk());
        var dieter = actor();
        share(anna, "property", house[0], dieter, "VIEWER");
        postJson(STATEMENTS + "/" + statement + "/send", Map.of("tenancyIds", List.of()), dieter.session())
                .andExpect(status().isForbidden());
        getWith(STATEMENTS + "/" + statement, dieter.session())
                .andExpect(jsonPath("$.results[0].emails").isEmpty());

        jdbc.update("DELETE FROM core.smtp_settings");
        postJson(STATEMENTS + "/" + statement + "/send", Map.of("tenancyIds", List.of()), anna.session())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Für den Versand bitte zuerst den Mailserver einrichten."));
        assertThat(greenMail.getReceivedMessages()).isEmpty();
    }
}
