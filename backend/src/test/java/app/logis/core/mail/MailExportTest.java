package app.logis.core.mail;

import app.logis.IntegrationTest;
import app.logis.core.users.Role;
import tools.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Consent, filters, access, content and log of the admin mail export (specs/mail-export); invented values only. */
class MailExportTest extends IntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    private record Owner(TestUser user, MockHttpSession session, Long mailboxId) {
    }

    private Owner ownerWithMailbox(boolean consent) throws Exception {
        var user = createUser(Role.USER, true);
        var owner = new Owner(user, login(user), insertMailbox(user, "Vermittler"));
        if (consent) {
            consent(owner, true);
        }
        return owner;
    }

    private Long insertMailbox(TestUser user, String name) {
        var id = jdbc.queryForObject("INSERT INTO core.mailboxes (owner_user_id, name, host, port, username, "
                + "password_enc, cutoff_date) VALUES (?, ?, 'imap.example.org', 993, ?, 'enc', DATE '2026-01-01') "
                + "RETURNING id", Long.class, user.id(), name, user.username());
        jdbc.update("INSERT INTO core.object_shares (object_type, object_id, user_id, role) "
                + "VALUES ('mailbox', ?, ?, 'OWNER')", id, user.id());
        return id;
    }

    private void consent(Owner owner, boolean allowed) throws Exception {
        mvc.perform(put("/api/mail/mailboxes/" + owner.mailboxId() + "/export-consent").with(csrf())
                        .session(owner.session())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"allowed\":" + allowed + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settings.adminExportAllowed").value(allowed));
    }

    private static String eml(String subject, String body, String from) {
        return "From: " + from + "\r\nTo: vermieter@example.net\r\nSubject: " + subject
                + "\r\nDate: Tue, 03 Nov 2026 10:00:00 +0100\r\nMessage-ID: <" + UUID.randomUUID()
                + "@agentur.example>\r\nMIME-Version: 1.0\r\nContent-Type: text/plain; charset=UTF-8\r\n"
                + "Content-Transfer-Encoding: 8bit\r\n\r\n" + body + "\r\n";
    }

    private Long mail(Owner owner, String received, String result, String source, String eml) {
        // As stored by the inbox: a handler is set when a part of Logis took the mail.
        var handler = result.equals("NOT_RECOGNISED") || result.equals("DELETED") ? null : "test.stub";
        return jdbc.queryForObject("INSERT INTO core.mails (owner_user_id, mailbox_id, message_id, received_at, sender, "
                        + "subject, raw, result, source, handler) VALUES (?, ?, ?, ?, 'buchung@agentur.example', 'betreff', ?, ?, ?, ?) "
                        + "RETURNING id", Long.class,
                owner.user().id(), owner.mailboxId(), UUID.randomUUID().toString(), Timestamp.from(Instant.parse(received)),
                eml.getBytes(StandardCharsets.UTF_8), result, source, handler);
    }

    private Map<String, String> unzip(byte[] zip) throws Exception {
        var files = new LinkedHashMap<String, String>();
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (var entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                files.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return files;
    }

    private org.springframework.test.web.servlet.ResultActions export(MockHttpSession admin, Map<String, Object> filter)
            throws Exception {
        return postJson("/api/admin/mail-export", filter, admin);
    }

    private JsonNode body(org.springframework.test.web.servlet.ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    @Test
    void consentIsOffByDefaultAndOnlyTheOwnerChangesIt() throws Exception {
        var anna = ownerWithMailbox(false);
        getWith("/api/mail/mailboxes", anna.session()).andExpect(jsonPath("$.mailboxes[0].settings.adminExportAllowed").value(false))
                .andExpect(jsonPath("$.mailboxes[0].settings.lastExport").doesNotExist());
        consent(anna, true);
        consent(anna, false);

        // To an admin, another user's mailbox does not exist.
        var admin = login(createUser(Role.ADMIN, true));
        mvc.perform(put("/api/mail/mailboxes/" + anna.mailboxId() + "/export-consent").with(csrf()).session(admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"allowed\":true}")).andExpect(status().isNotFound());
        getWith("/api/mail/mailboxes", anna.session()).andExpect(jsonPath("$.mailboxes[0].settings.adminExportAllowed").value(false));
    }

    @Test
    void onlyConsentingMailboxesAreOffered() throws Exception {
        var anna = ownerWithMailbox(true);
        var bert = ownerWithMailbox(false);
        var admin = login(createUser(Role.ADMIN, true));

        var mailboxes = body(getWith("/api/admin/mail-export/mailboxes", admin).andExpect(status().isOk()));
        assertThat(mailboxes.findValuesAsString("username")).contains(anna.user().username())
                .doesNotContain(bert.user().username());

        export(admin, Map.of("mailboxes", List.of(bert.mailboxId()))).andExpect(status().isNotFound());
        export(admin, Map.of("mailboxes", List.of(anna.mailboxId(), bert.mailboxId()))).andExpect(status().isNotFound());

        consent(anna, false);
        export(admin, Map.of("mailboxes", List.of(anna.mailboxId()))).andExpect(status().isNotFound());
    }

    @Test
    void onlyAdmins() throws Exception {
        var anna = ownerWithMailbox(true);
        export(anna.session(), Map.of("mailboxes", List.of(anna.mailboxId()))).andExpect(status().isForbidden());
        getWith("/api/admin/mail-export/mailboxes", anna.session()).andExpect(status().isForbidden());
    }

    @Test
    void restoredAdminSessionNeedsAFreshSignIn() throws Exception {
        var admin = createUser(Role.ADMIN, true);
        var device = new Device(FIREFOX_LINUX).signIn(admin, true);
        device.loseSession();
        assertStatus(device.get("/api/admin/mail-export/mailboxes"), 403);
    }

    @Test
    void filtersCombineAndDeletedMailsAreLeftOut() throws Exception {
        var anna = ownerWithMailbox(true);
        var from = "\"Agentur\" <buchung@agentur.example>";
        mail(anna, "2026-11-03T09:00:00Z", "NOT_RECOGNISED", "Fewo & Meer", eml("A", "eins", from));
        mail(anna, "2026-11-03T10:00:00Z", "CREATED", "Fewo & Meer", eml("B", "zwei", from));
        mail(anna, "2026-11-04T10:00:00Z", "NOT_RECOGNISED", "Holidu", eml("C", "drei", from));
        mail(anna, "2026-10-01T10:00:00Z", "NOT_RECOGNISED", "Fewo & Meer", eml("D", "vier", from));
        mail(anna, "2026-11-03T11:00:00Z", "DELETED", "Fewo & Meer", "");
        var admin = login(createUser(Role.ADMIN, true));

        var agencies = body(getWith("/api/admin/mail-export/agencies?mailboxes=" + anna.mailboxId(), admin));
        assertThat(agencies.toString()).isEqualTo("[\"Fewo & Meer\",\"Holidu\"]");

        var zip = export(admin, Map.of("mailboxes", List.of(anna.mailboxId()), "from", "2026-11-01", "to", "2026-11-30",
                "results", List.of("NOT_RECOGNISED"), "sources", List.of("Fewo & Meer")))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertThat(zip.getContentType()).isEqualTo("application/zip");
        assertThat(zip.getHeader("Content-Disposition")).startsWith("attachment; filename=\"logis-mails-");
        var files = unzip(zip.getContentAsByteArray());
        assertThat(files.keySet()).containsExactly("0001-not-recognised-fewo-meer.eml", "index.csv");
        assertThat(files.get("0001-not-recognised-fewo-meer.eml")).contains("Subject: A", "eins");

        var index = files.get("index.csv").lines().toList();
        assertThat(index).hasSize(2);
        assertThat(index.get(0)).isEqualTo("﻿Datei;Eingang;Absender;Betreff;Ergebnis;Art;Vermittler;Inhaber;Postfach");
        assertThat(index.get(1)).isEqualTo("0001-not-recognised-fewo-meer.eml;2026-11-03T10:00:00;"
                + "Agentur <buchung@agentur.example>;A;Nicht erkannt;;Fewo & Meer;" + anna.user().username() + ";Vermittler");

        // The agency's address stays because Logis recognised mails from its domain; an unknown sender's does not.
        mail(anna, "2026-11-05T10:00:00Z", "NOT_RECOGNISED", null, eml("E", "fünf", "<info@unbekannt.example>"));

        // Without filters: all but the deleted mail.
        var all = unzip(export(admin, Map.of("mailboxes", List.of(anna.mailboxId()))).andReturn().getResponse()
                .getContentAsByteArray());
        assertThat(all).hasSize(6);
        assertThat(String.join("\n", all.values())).contains("buchung@agentur.example")
                .doesNotContain("info@unbekannt.example");
    }

    @Test
    void knownGuestValuesDoNotLeave() throws Exception {
        var anna = ownerWithMailbox(true);
        mail(anna, "2026-11-03T09:00:00Z", "NOT_RECOGNISED", null, eml("Anfrage von max.beispiel@example.net",
                "Bitte rufen Sie mich an: 0170 1234567. IBAN DE89 3704 0044 0532 0130 00. Anreise 23.12.2026.",
                "Max Beispiel <max.beispiel@example.net>"));
        var admin = login(createUser(Role.ADMIN, true));

        var files = unzip(export(admin, Map.of("mailboxes", List.of(anna.mailboxId()))).andReturn().getResponse()
                .getContentAsByteArray());
        var all = String.join("\n", files.values());
        assertThat(all).doesNotContain("max.beispiel@example.net", "0170 1234567", "3704 0044")
                .contains("Anreise 23.12.2026", "person1@example.org");
    }

    private Long property(MockHttpSession session, Long legalEntity, String street, String postalCode, String city)
            throws Exception {
        var body = new LinkedHashMap<String, Object>(Map.of("legalEntityId", legalEntity, "name", "Haus " + street,
                "street", street, "postalCode", postalCode, "city", city, "multiUnit", false));
        body.put("firstUnit", Map.of("usage", "VACATION_RENTAL"));
        return body(postJson("/api/properties", body, session).andExpect(status().isCreated())).get("id").asLong();
    }

    @Test
    void ownerLegalEntityAndPropertyValuesDoNotLeave() throws Exception {
        var anna = ownerWithMailbox(true);
        jdbc.update("UPDATE core.users SET display_name = 'Anna Beispiel' WHERE id = ?", anna.user().id());
        var gbr = body(postJson("/api/legal-entities", Map.of("name", "Anna Beispiel GbR", "kind", "GBR"),
                anna.session()).andExpect(status().isCreated())).get("id").asLong();
        property(anna.session(), gbr, "Musterweg 7", "12345", "Beispielstadt");
        // Bert's properties: one shared with Anna, one not.
        var bert = createUser(Role.USER, true);
        var bertSession = login(bert);
        var bertEntity = jdbc.queryForObject("SELECT id FROM core.legal_entities WHERE manager_user_id = ? AND personal",
                Long.class, bert.id());
        var shared = property(bertSession, bertEntity, "Teilweg 9", "67890", "Teilstadt");
        postJson("/api/shares/property/" + shared, Map.of("userId", anna.user().id(), "role", "VIEWER"), bertSession)
                .andExpect(status().isOk());
        property(bertSession, bertEntity, "Fremdweg 3", "54321", "Andersort");
        mail(anna, "2026-11-03T09:00:00Z", "NOT_RECOGNISED", null, eml("Ihre Abrechnung",
                "Sehr geehrte(r) Anna Beispiel GbR, anbei die Abrechnung für Musterweg 7, 12345 Beispielstadt. "
                        + "Gruß an Frau Beispiel (" + anna.user().username() + "). Teilweg 9, 67890 Teilstadt. "
                        + "Fremdweg 3, 54321 Andersort. Ihre GbR ist eingetragen.",
                "\"Agentur\" <buchung@agentur.example>"));
        var admin = login(createUser(Role.ADMIN, true));

        var files = unzip(export(admin, Map.of("mailboxes", List.of(anna.mailboxId()))).andReturn().getResponse()
                .getContentAsByteArray());
        var message = new jakarta.mail.internet.MimeMessage(jakarta.mail.Session.getInstance(new java.util.Properties()),
                new ByteArrayInputStream(files.get("0001-not-recognised.eml").getBytes(StandardCharsets.UTF_8)));
        var text = (String) message.getContent();
        // „Beispiel“ is a part of both the owner and the GbR: either replacement is fine.
        assertThat(text).doesNotContain("Anna", "Beispiel", "Musterweg 7", "12345", "Teilweg 9", "67890", "Teilstadt",
                        anna.user().username())
                .contains("Sehr geehrte(r) Rechtsträger ", "Fremdweg 3, 54321 Andersort", "Ihre GbR ist eingetragen")
                .containsPattern("\\(Inhaber \\d+\\)");
    }

    @Test
    void agencyDomainsKnownToTheRulesStay() throws Exception {
        var anna = ownerWithMailbox(true);
        // No handled mail from this domain: it stays because the Fewo & Meer rules know it.
        mail(anna, "2026-11-03T09:00:00Z", "NOT_RECOGNISED", null, eml("[#ABC-123-45678]: Eigentümerblockung",
                "Ihre Anfrage ist eingegangen.", "\"FEWO & MEER e.K.\" <service@fewoundmeer.de>"));
        mail(anna, "2026-11-03T10:00:00Z", "NOT_RECOGNISED", null, eml("Frage", "Hallo", "<max.privat@gmx.de>"));
        var admin = login(createUser(Role.ADMIN, true));

        var all = String.join("\n", unzip(export(admin, Map.of("mailboxes", List.of(anna.mailboxId()))).andReturn()
                .getResponse().getContentAsByteArray()).values());
        assertThat(all).contains("service@fewoundmeer.de").doesNotContain("max.privat@gmx.de");
    }

    @Test
    void indexShowsLabels() throws Exception {
        var anna = ownerWithMailbox(true);
        var id = mail(anna, "2026-11-03T09:00:00Z", "BOOKING_CREATED", "Fewo & Meer", eml("Buchung", "Text",
                "\"Agentur\" <buchung@agentur.example>"));
        jdbc.update("UPDATE core.mails SET kind = 'CONFIRMATION' WHERE id = ?", id);
        var admin = login(createUser(Role.ADMIN, true));

        var index = unzip(export(admin, Map.of("mailboxes", List.of(anna.mailboxId()))).andReturn().getResponse()
                .getContentAsByteArray()).get("index.csv").lines().toList();
        assertThat(index.get(1)).contains(";Buchung angelegt;Bestätigung;Fewo & Meer;");
    }

    @Test
    void tooManyMails() throws Exception {
        var anna = ownerWithMailbox(true);
        jdbc.update("INSERT INTO core.mails (owner_user_id, mailbox_id, message_id, received_at, raw, result) "
                + "SELECT ?, ?, 'bulk-' || g, now(), ''::bytea, 'NOT_RECOGNISED' FROM generate_series(1, 2001) g",
                anna.user().id(), anna.mailboxId());
        var admin = login(createUser(Role.ADMIN, true));
        export(admin, Map.of("mailboxes", List.of(anna.mailboxId()))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(MailExportService.TOO_MANY));
    }

    @Test
    void exportsAreLoggedAndShownToTheOwner() throws Exception {
        var anna = ownerWithMailbox(true);
        mail(anna, "2026-11-03T09:00:00Z", "NOT_RECOGNISED", null, eml("A", "eins", "<buchung@agentur.example>"));
        mail(anna, "2026-11-04T09:00:00Z", "NOT_RECOGNISED", null, eml("B", "zwei", "<buchung@agentur.example>"));
        var adminUser = createUser(Role.ADMIN, true);
        var admin = login(adminUser);

        export(admin, Map.of("mailboxes", List.of(anna.mailboxId()), "results", List.of("NOT_RECOGNISED")))
                .andExpect(status().isOk());

        getWith("/api/mail/mailboxes", anna.session())
                .andExpect(jsonPath("$.mailboxes[0].settings.lastExport.mailCount").value(2))
                .andExpect(jsonPath("$.mailboxes[0].settings.lastExport.adminName").value("Test " + adminUser.username()))
                .andExpect(jsonPath("$.mailboxes[0].settings.lastExport.at").exists());
        var log = body(getWith("/api/admin/mail-export/log", admin));
        var entry = log.get(0);
        assertThat(entry.get("ownerUserId").asLong()).isEqualTo(anna.user().id());
        assertThat(entry.get("mailboxName").asText()).isEqualTo("Vermittler");
        assertThat(entry.get("mailCount").asInt()).isEqualTo(2);
        assertThat(entry.get("filters").asText()).contains("NOT_RECOGNISED");
    }

    @Test
    void consentAndLogBelongToOneMailbox() throws Exception {
        var anna = ownerWithMailbox(true);
        var other = new Owner(anna.user(), anna.session(), insertMailbox(anna.user(), "Rechnungen"));
        mail(anna, "2026-11-03T09:00:00Z", "NOT_RECOGNISED", null, eml("A", "eins", "<buchung@agentur.example>"));
        mail(other, "2026-11-04T09:00:00Z", "NOT_RECOGNISED", null, eml("B", "zwei", "<buchung@agentur.example>"));
        var admin = login(createUser(Role.ADMIN, true));

        var offered = getWith("/api/admin/mail-export/mailboxes", admin);
        offered.andExpect(jsonPath("$[?(@.id == " + anna.mailboxId() + ")].name").value("Vermittler"))
                .andExpect(jsonPath("$[?(@.id == " + other.mailboxId() + ")]").isEmpty());
        export(admin, Map.of("mailboxes", List.of(other.mailboxId()))).andExpect(status().isNotFound());

        var files = unzip(export(admin, Map.of("mailboxes", List.of(anna.mailboxId()))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
        assertThat(files).hasSize(2);
        assertThat(String.join("\n", files.values())).contains("eins").doesNotContain("zwei");
        getWith("/api/mail/mailboxes", anna.session())
                .andExpect(jsonPath("$.mailboxes[?(@.name == 'Vermittler')].settings.lastExport.mailCount").value(1))
                .andExpect(jsonPath("$.mailboxes[?(@.name == 'Rechnungen')].settings.lastExport.mailCount").isEmpty());
    }

    @Test
    void usersWithAShareCannotConsent() throws Exception {
        var anna = ownerWithMailbox(false);
        var bert = createUser(Role.USER, true);
        postJson("/api/shares/mailbox/" + anna.mailboxId(), Map.of("userId", bert.id(), "role", "EDITOR"),
                anna.session()).andExpect(status().isOk());
        mvc.perform(put("/api/mail/mailboxes/" + anna.mailboxId() + "/export-consent").with(csrf()).session(login(bert))
                .contentType(MediaType.APPLICATION_JSON).content("{\"allowed\":true}")).andExpect(status().isForbidden());
    }
}
