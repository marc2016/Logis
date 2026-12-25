package app.logis.modules.vacationrental;

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.user.GreenMailUser;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.jayway.jsonpath.JsonPath;
import jakarta.mail.Flags;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Service invoices from mails (spec service-invoices). Mails and PDFs are built from invented values; no real invoice
 * is used.
 */
class ServiceInvoicesTest extends VacationRentalTest {

    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(ServerSetupTest.IMAP);

    @MockitoBean
    AiExtractor ai;
    @Autowired
    app.logis.core.mail.Mails imports;

    private static final String PROVIDER = "\"Hausservice Beispiel\" <rechnung@hausservice.example>";

    private GreenMailUser mailUser;
    private Actor anna;
    private Long property;
    private Long unit;
    private int messageNumber;

    @BeforeEach
    void setUp() throws Exception {
        mailUser = greenMail.setUser("anna@example.org", "anna", "geheim");
        anna = actor();
        property = singleUnitProperty(anna, "Haus Waldeck");
        unit = unitIds(property).getFirst();
        var body = new HashMap<String, Object>(Map.of("host", "localhost", "port", greenMail.getImap().getPort(),
                "username", "anna", "password", "geheim", "folders", List.of("INBOX"), "useTls", false,
                "cutoffDate", "2026-11-03", "enabled", true));
        mvc.perform(put("/api/mail/mailbox").with(csrf()).session(anna.session()).contentType("application/json")
                .content(json.writeValueAsString(body))).andExpect(status().isOk());
    }

    @AfterEach
    void neverTheAi() {
        verifyNoInteractions(ai);
    }

    // --- Helpers -------------------------------------------------------------------------------

    private void deliver(String subject, byte[] pdf) throws Exception {
        var part = new MimeBodyPart();
        part.setContent(pdf, "application/pdf");
        part.setFileName(subject + ".pdf");
        part.setDisposition("attachment");
        var raw = StatementMailRulesTest.raw(PROVIDER, subject, "<p>anbei unsere Rechnung.</p>", part);
        var message = new MimeMessage(Session.getInstance(new Properties()), new ByteArrayInputStream(raw));
        message.setHeader("Message-ID", "<invoice-" + (++messageNumber) + "-" + anna.id() + "@example.org>");
        greenMail.getManagers().getImapHostManager().getInbox(mailUser)
                .appendMessage(message, new Flags(), Date.from(Instant.now()));
        imports.pollNow(anna.id());
    }

    private List<Map<String, Object>> inbox() throws Exception {
        return JsonPath.read(getWith("/api/mail/inbox", anna.session()).andReturn().getResponse()
                .getContentAsString(), "$");
    }

    private List<Map<String, Object>> items(String subject) throws Exception {
        return inbox().stream().filter(m -> subject.equals(m.get("subject"))).toList();
    }

    private Long category(String name) {
        return jdbc.queryForObject("SELECT id FROM core.categories WHERE kind = 'EXPENSE' AND name = ?", Long.class,
                name);
    }

    private long version(Long invoice) {
        return jdbc.queryForObject("SELECT version FROM vacationrental.service_invoices WHERE id = ?", Long.class,
                invoice);
    }

    private Long october() throws Exception {
        deliver("Rechnung Nr. 4711", ServiceInvoicePdfs.invoice("4711", "30.10.2026", ServiceInvoicePdfs.october(), 4));
        var item = items("Rechnung Nr. 4711").getFirst();
        assertThat(item.get("linkType")).isEqualTo("vacationrental.invoice");
        return ((Number) item.get("linkId")).longValue();
    }

    private void chooseUnit(Long invoice) throws Exception {
        putJson("/api/vacationrental/invoices/" + invoice + "/unit", Map.of("unitId", unit, "version",
                version(invoice)), anna.session()).andExpect(status().isOk());
    }

    private Map<String, Object> categories() {
        return Map.of("1", category("Gebühren"), "2", category("Gebühren"), "3", category("Instandhaltung"));
    }

    // --- Recognise -----------------------------------------------------------------------------

    @Test
    void invoiceIsRecognisedOnceAndAsksForTheUnit() throws Exception {
        var invoice = october();
        var item = items("Rechnung Nr. 4711").getFirst();
        assertThat(item.get("result")).isEqualTo("INVOICE_CREATED");
        assertThat(item.get("resultDetail")).isEqualTo("Einheit wählen");
        assertThat(item.get("kind")).isEqualTo("INVOICE");
        assertThat(item.get("source")).isEqualTo("Hausservice Beispiel");
        assertThat(item.get("reference")).isEqualTo("4711");
        assertThat(item.get("parsedBy")).isEqualTo("RULE");

        getWith("/api/vacationrental/invoices/" + invoice, anna.session())
                .andExpect(jsonPath("$.provider").value("Hausservice Beispiel"))
                .andExpect(jsonPath("$.number").value("4711"))
                .andExpect(jsonPath("$.date").value("2026-10-30"))
                .andExpect(jsonPath("$.state").value("OPEN"))
                .andExpect(jsonPath("$.unit").doesNotExist())
                .andExpect(jsonPath("$.positions", hasSize(7)))
                .andExpect(jsonPath("$.net").value("409.40"))
                .andExpect(jsonPath("$.vatRate").value("19.00"))
                .andExpect(jsonPath("$.gross").value("487.19"))
                .andExpect(jsonPath("$.sumDiffers").value(false))
                .andExpect(jsonPath("$.documentId").isNumber());
        getWith("/api/vacationrental/invoices", anna.session()).andExpect(jsonPath("$", hasSize(1)));

        // The same invoice again: no second invoice.
        deliver("WG: Rechnung Nr. 4711", ServiceInvoicePdfs.invoice("4711", "30.10.2026", ServiceInvoicePdfs.october(), 4));
        assertThat(items("WG: Rechnung Nr. 4711")).singleElement().satisfies(m -> {
            assertThat(m.get("result")).isEqualTo("ATTACHED");
            assertThat(m.get("resultDetail")).isEqualTo("Rechnung bereits erfasst");
            assertThat(((Number) m.get("linkId")).longValue()).isEqualTo(invoice);
        });
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vacationrental.service_invoices", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void invoiceWhosePositionsDoNotAddUpIsKept() throws Exception {
        deliver("Rechnung Nr. 4712", ServiceInvoicePdfs.invoice("4712", "30.11.2026", ServiceInvoicePdfs.october(), 20,
                new BigDecimal("400.00"), new BigDecimal("76.00"), new BigDecimal("476.00")));
        var item = items("Rechnung Nr. 4712").getFirst();
        assertThat(item.get("result")).isEqualTo("INVOICE_CREATED");
        getWith("/api/vacationrental/invoices/" + item.get("linkId"), anna.session())
                .andExpect(jsonPath("$.sumDiffers").value(true));
    }

    // --- Stays and bookings --------------------------------------------------------------------

    @Test
    void staysAreMatchedAndBookingsWithoutCleaningNamed() throws Exception {
        var matched = booking(anna, unit, "2026-10-05", "2026-10-08");
        booking(anna, unit, "2026-10-20", "2026-10-22");
        var cancelled = booking(anna, unit, "2026-10-10", "2026-10-12");
        jdbc.update("UPDATE vacationrental.bookings SET cancelled = TRUE WHERE id = ?", cancelled);
        var invoice = october();
        chooseUnit(invoice);

        getWith("/api/vacationrental/invoices/" + invoice, anna.session())
                .andExpect(jsonPath("$.unit.id").value(unit))
                .andExpect(jsonPath("$.stays", hasSize(2)))
                .andExpect(jsonPath("$.stays[0].from").value("2026-10-05"))
                .andExpect(jsonPath("$.stays[0].bookingId").value(matched))
                .andExpect(jsonPath("$.stays[0].lines", contains(4, 5)))
                .andExpect(jsonPath("$.stays[0].net").value("112.90"))
                .andExpect(jsonPath("$.stays[1].bookingId").doesNotExist())
                .andExpect(jsonPath("$.notes", contains("27.10.2026 – 03.11.2026: kein Aufenthalt in Logis",
                        "20.10.2026 – 22.10.2026: ohne Reinigung in dieser Rechnung")));
    }

    @Test
    void invoicedMonth() {
        assertThat(ServiceInvoiceService.invoicedMonth(java.time.LocalDate.of(2026, 10, 31)))
                .isEqualTo(java.time.YearMonth.of(2026, 10));
        assertThat(ServiceInvoiceService.invoicedMonth(java.time.LocalDate.of(2026, 11, 5)))
                .isEqualTo(java.time.YearMonth.of(2026, 10));
        assertThat(ServiceInvoiceService.invoicedMonth(java.time.LocalDate.of(2026, 11, 20)))
                .isEqualTo(java.time.YearMonth.of(2026, 11));
    }

    // --- Confirm an invoice --------------------------------------------------------------------

    @Test
    void confirmCreatesGrossCostsWithReceiptsAndReopenDeletesThem() throws Exception {
        var matched = booking(anna, unit, "2026-10-05", "2026-10-08");
        var invoice = october();
        chooseUnit(invoice);

        // Every other position needs a category.
        postJson("/api/vacationrental/invoices/" + invoice + "/confirm", Map.of("version", version(invoice),
                "categories", Map.of("1", category("Gebühren"))), anna.session()).andExpect(status().isBadRequest());

        postJson("/api/vacationrental/invoices/" + invoice + "/confirm", Map.of("version", version(invoice),
                "categories", categories()), anna.session())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CONFIRMED"))
                .andExpect(jsonPath("$.costs", hasSize(4)));

        var costs = jdbc.queryForList("SELECT c.id, c.amount, c.category_id, c.counterparty, c.note, c.cost_date "
                + "FROM core.property_costs c WHERE c.unit_id = ? ORDER BY c.id", unit);
        assertThat(costs).hasSize(4);
        assertThat(costs.stream().map(c -> (BigDecimal) c.get("amount")).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("487.19");
        // 112,90 net per stay is 134,35 gross; the rounding cent goes to the largest cost.
        assertThat(costs.get(0).get("amount")).isEqualTo(new BigDecimal("134.36"));
        assertThat(costs.get(0).get("note")).isEqualTo("Reinigung 05.10.2026 – 08.10.2026 · Rechnung 4711");
        assertThat(costs.get(1).get("amount")).isEqualTo(new BigDecimal("134.35"));
        assertThat((String) costs.get(1).get("note")).contains("kein Aufenthalt in Logis");
        assertThat(costs.get(2).get("amount")).isEqualTo(new BigDecimal("125.66"));
        assertThat(costs.get(2).get("category_id")).isEqualTo(category("Gebühren"));
        assertThat(costs.get(3).get("amount")).isEqualTo(new BigDecimal("92.82"));
        assertThat(costs.get(3).get("category_id")).isEqualTo(category("Instandhaltung"));
        assertThat(costs).allSatisfy(c -> {
            assertThat(c.get("counterparty")).isEqualTo("Hausservice Beispiel");
            assertThat(c.get("cost_date").toString()).isEqualTo("2026-10-30");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM core.documents WHERE owner_type = 'realestate.cost' "
                    + "AND owner_id = ?", Integer.class, c.get("id"))).isEqualTo(1);
        });

        getWith("/api/vacationrental/bookings/" + matched + "/invoice-costs", anna.session())
                .andExpect(jsonPath("$.total").value("134.36"))
                .andExpect(jsonPath("$.items[0].invoiceId").value(invoice))
                .andExpect(jsonPath("$.items[0].provider").value("Hausservice Beispiel"));

        // The next invoice of the provider belongs to the unit and gets the categories suggested.
        deliver("Rechnung Nr. 4720", ServiceInvoicePdfs.invoice("4720", "30.11.2026", ServiceInvoicePdfs.october(), 20));
        var next = items("Rechnung Nr. 4720").getFirst();
        assertThat(next.get("resultDetail")).isNull();
        var nextId = ((Number) next.get("linkId")).longValue();
        getWith("/api/vacationrental/invoices/" + nextId, anna.session())
                .andExpect(jsonPath("$.unit.id").value(unit))
                .andExpect(jsonPath("$.positions[0].categoryId").doesNotExist())
                .andExpect(jsonPath("$.positions[0].suggestedCategoryId").value(category("Gebühren")))
                .andExpect(jsonPath("$.positions[2].suggestedCategoryId").value(category("Instandhaltung")))
                .andExpect(jsonPath("$.positions[3].suggestedCategoryId").doesNotExist());
        postJson("/api/vacationrental/invoices/" + nextId + "/discard", Map.of("version", version(nextId)),
                anna.session()).andExpect(jsonPath("$.state").value("DISCARDED"));

        postJson("/api/vacationrental/invoices/" + invoice + "/reopen", Map.of("version", version(invoice)),
                anna.session())
                .andExpect(jsonPath("$.state").value("OPEN"))
                .andExpect(jsonPath("$.costs", hasSize(0)));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.property_costs WHERE unit_id = ?", Integer.class,
                unit)).isZero();
        getWith("/api/vacationrental/bookings/" + matched + "/invoice-costs", anna.session())
                .andExpect(jsonPath("$.total").value("0.00"));
    }

    // --- Suggest categories --------------------------------------------------------------------

    @Test
    void aFirstInvoiceGetsCategoriesFromKeywords() throws Exception {
        var invoice = october();
        getWith("/api/vacationrental/invoices/" + invoice, anna.session())
                .andExpect(jsonPath("$.positions[0].suggestedCategoryId").value(category("Nebenkosten")))
                .andExpect(jsonPath("$.positions[1].suggestedCategoryId").value(category("Nebenkosten")))
                .andExpect(jsonPath("$.positions[2].suggestedCategoryId").value(category("Nebenkosten")))
                .andExpect(jsonPath("$.positions[3].suggestedCategoryId").doesNotExist());

        // A suggestion is not a choice: confirming without categories is still rejected.
        chooseUnit(invoice);
        postJson("/api/vacationrental/invoices/" + invoice + "/confirm", Map.of("version", version(invoice)),
                anna.session()).andExpect(status().isBadRequest());

        var nebenkosten = category("Nebenkosten");
        jdbc.update("UPDATE core.categories SET archived = TRUE WHERE id = ?", nebenkosten);
        try {
            getWith("/api/vacationrental/invoices/" + invoice, anna.session())
                    .andExpect(jsonPath("$.positions[0].suggestedCategoryId").doesNotExist());
        } finally {
            jdbc.update("UPDATE core.categories SET archived = FALSE WHERE id = ?", nebenkosten);
        }
    }

    @Test
    void invoicesOnUnitsTheUserCannotEditGiveNoSuggestion() throws Exception {
        var first = october();
        chooseUnit(first);
        postJson("/api/vacationrental/invoices/" + first + "/confirm", Map.of("version", version(first),
                "categories", categories()), anna.session()).andExpect(status().isOk());

        // The next invoice of the provider is for another home, which Anna shares with Carla.
        deliver("Rechnung Nr. 4720", ServiceInvoicePdfs.invoice("4720", "30.11.2026", ServiceInvoicePdfs.october(), 20));
        var next = ((Number) items("Rechnung Nr. 4720").getFirst().get("linkId")).longValue();
        var other = singleUnitProperty(anna, "Haus Seeblick");
        putJson("/api/vacationrental/invoices/" + next + "/unit", Map.of("unitId", unitIds(other).getFirst(),
                "version", version(next)), anna.session())
                .andExpect(jsonPath("$.positions[0].suggestedCategoryId").value(category("Gebühren")));
        var carla = actor();
        share(anna, "property", other, carla, "EDITOR");
        getWith("/api/vacationrental/invoices/" + next, carla.session())
                .andExpect(jsonPath("$.positions[0].suggestedCategoryId").value(category("Nebenkosten")));
    }

    // --- Access --------------------------------------------------------------------------------

    @Test
    void onlyEditorsOfTheUnitSeeItsInvoices() throws Exception {
        var invoice = october();
        var bob = actor();
        getWith("/api/vacationrental/invoices/" + invoice, bob.session()).andExpect(status().isNotFound());
        chooseUnit(invoice);

        share(anna, "property", property, bob, "VIEWER");
        getWith("/api/vacationrental/invoices", bob.session()).andExpect(jsonPath("$", hasSize(0)));
        getWith("/api/vacationrental/invoices/" + invoice, bob.session()).andExpect(status().isNotFound());
        getWith("/api/documents/" + jdbc.queryForObject("SELECT id FROM core.documents WHERE owner_type = "
                + "'vacationrental.invoice' AND owner_id = ?", Long.class, invoice), bob.session())
                .andExpect(status().isNotFound());

        var carla = actor();
        share(anna, "property", property, carla, "EDITOR");
        getWith("/api/vacationrental/invoices", carla.session()).andExpect(jsonPath("$", hasSize(1)));
        postJson("/api/vacationrental/invoices/" + invoice + "/discard", Map.of("version", version(invoice)),
                carla.session()).andExpect(status().isOk());
    }
}
