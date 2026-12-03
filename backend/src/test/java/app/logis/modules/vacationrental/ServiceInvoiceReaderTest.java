package app.logis.modules.vacationrental;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Reading invoices with a table of positions (spec service-invoices, „Recognise service invoices“). Invented values. */
class ServiceInvoiceReaderTest {

    @Test
    void positionsStaysAndTotalsAcrossAPageBreak() {
        // 4 rows per page: position 4's second line and position 5 continue on page 2 after the header row.
        var pdf = ServiceInvoicePdfs.invoice("4711", "30.10.2026", ServiceInvoicePdfs.october(), 4);
        var invoice = ServiceInvoiceReader.read(pdf).orElseThrow();
        assertThat(invoice.number()).isEqualTo("4711");
        assertThat(invoice.date()).isEqualTo(LocalDate.of(2026, 10, 30));
        assertThat(invoice.positions()).hasSize(7);
        assertThat(invoice.positions().getFirst().description()).isEqualTo("Hausbetreuung und Garten, Ferienhaus Sonnenblick");
        assertThat(invoice.positions().get(2).quantity()).isEqualByComparingTo("1.5");
        assertThat(invoice.positions().get(2).net()).isEqualByComparingTo("78.00");
        var stay = invoice.positions().get(3);
        assertThat(stay.description()).isEqualTo("Begrüßungspaket, Mieter Fam. Musterfrau v. 05.10.26 - 08.10.2026");
        assertThat(stay.stayFrom()).isEqualTo(LocalDate.of(2026, 10, 5));
        assertThat(stay.stayTo()).isEqualTo(LocalDate.of(2026, 10, 8));
        assertThat(invoice.positions().get(6).stayTo()).isEqualTo(LocalDate.of(2026, 11, 3));
        assertThat(invoice.positions().get(1).stayFrom()).isNull();
        assertThat(invoice.net()).isEqualByComparingTo("409.40");
        assertThat(invoice.vatRate()).isEqualByComparingTo("19");
        assertThat(invoice.gross()).isEqualByComparingTo("487.19");
        assertThat(invoice.sumMatches()).isTrue();
    }

    @Test
    void sumThatDoesNotMatchIsStillRead() {
        var pdf = ServiceInvoicePdfs.invoice("4712", "30.11.2026", ServiceInvoicePdfs.october(), 20,
                new BigDecimal("400.00"), new BigDecimal("76.00"), new BigDecimal("476.00"));
        var invoice = ServiceInvoiceReader.read(pdf).orElseThrow();
        assertThat(invoice.sumMatches()).isFalse();
    }

    @Test
    void endToEndFixtureIsRead() throws Exception {
        // e2e/fixtures/service-invoice.pdf was built with ServiceInvoicePdfs.october(); e2e expects these values.
        var pdf = java.nio.file.Files.readAllBytes(java.nio.file.Path.of("../e2e/fixtures/service-invoice.pdf"));
        var invoice = ServiceInvoiceReader.read(pdf).orElseThrow();
        assertThat(invoice.number()).isEqualTo("E2E-4711");
        assertThat(invoice.positions()).hasSize(7);
        assertThat(invoice.gross()).isEqualByComparingTo("487.19");
    }

    @Test
    void otherDocumentsAreNotInvoices() {
        assertThat(ServiceInvoiceReader.read("kein PDF".getBytes(StandardCharsets.UTF_8))).isEmpty();
        assertThat(ServiceInvoiceReader.readText("Rechnungs-Nr.: 1\nDatum: 01.01.2026\nHallo")).isEmpty();
        // A statement of an agency has no position table.
        assertThat(ServiceInvoiceReader.read(StatementPdfs.text("Abrechnung", "Saldo 100,00 €"))).isEmpty();
    }
}
