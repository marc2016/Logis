package app.logis.modules.vacationrental;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds invoices of a service provider with a table of positions from invented values (change service-invoices), so
 * no real invoice is needed in tests: address block, contact column, number and date, positions with continuation
 * lines, a footer with bank details on every page, the header row again on the next page, and the totals.
 */
final class ServiceInvoicePdfs {

    /** {@code lines}: the description, one entry per printed line. */
    record Line(String quantity, String unit, String article, List<String> lines, String price, String total) {

        static Line of(String total, String... lines) {
            return new Line("1", "Stk.", null, List.of(lines), total, total);
        }
    }

    private static final float LEFT = 50;

    private ServiceInvoicePdfs() {
    }

    static String money(BigDecimal amount) {
        return new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.GERMANY)).format(amount) + " €";
    }

    /** {@code linesPerPage}: rows of the table before the page breaks. */
    static byte[] invoice(String number, String date, List<Line> lines, int linesPerPage) {
        var net = lines.stream().map(l -> new BigDecimal(l.total())).reduce(BigDecimal.ZERO, BigDecimal::add);
        var vat = net.multiply(new BigDecimal("0.19")).setScale(2, RoundingMode.HALF_UP);
        return invoice(number, date, lines, linesPerPage, net, vat, net.add(vat));
    }

    static byte[] invoice(String number, String date, List<Line> lines, int linesPerPage, BigDecimal net,
            BigDecimal vat, BigDecimal gross) {
        var font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (var doc = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            var rows = new ArrayList<String[]>();
            for (int i = 0; i < lines.size(); i++) {
                var l = lines.get(i);
                rows.add(new String[] {String.valueOf(i + 1), l.quantity(), l.unit(), l.article() == null ? "" : l.article(),
                        l.lines().getFirst(), money(new BigDecimal(l.price())), money(new BigDecimal(l.total()))});
                for (var more : l.lines().subList(1, l.lines().size())) {
                    rows.add(new String[] {"", "", "", "", more, "", ""});
                }
            }
            var page = 0;
            var index = 0;
            while (index < rows.size() || page == 0) {
                page++;
                var p = new PDPage(PDRectangle.A4);
                doc.addPage(p);
                try (var out = new PDPageContentStream(doc, p)) {
                    float y = 800;
                    if (page == 1) {
                        text(out, font, LEFT, y, "Beispiel GbR");
                        text(out, font, 380, y, "Kontakt:");
                        text(out, font, LEFT, y - 14, "Musterweg 1");
                        text(out, font, 380, y - 14, "Hausservice Beispiel");
                        text(out, font, LEFT, y - 28, "00000 Talstadt");
                        text(out, font, 380, y - 60, "Datum:");
                        text(out, font, 480, y - 60, date);
                        text(out, font, 380, y - 74, "Rechnungs-Nr.:");
                        text(out, font, 480, y - 74, number);
                        text(out, font, LEFT, y - 110, "Rechnung");
                        y -= 150;
                    } else {
                        text(out, font, LEFT, y, "Rechnungs-Nr.: " + number);
                        text(out, font, 470, y, "Seite " + page);
                        y -= 30;
                    }
                    header(out, font, y);
                    y -= 20;
                    var count = 0;
                    while (index < rows.size() && count < linesPerPage) {
                        var r = rows.get(index++);
                        text(out, font, LEFT, y, r[0]);
                        text(out, font, 80, y, r[1]);
                        text(out, font, 110, y, r[2]);
                        text(out, font, 145, y, r[3]);
                        text(out, font, 180, y, r[4]);
                        text(out, font, 430, y, r[5]);
                        text(out, font, 500, y, r[6]);
                        y -= 14;
                        count++;
                    }
                    if (index >= rows.size()) {
                        text(out, font, LEFT, y - 20, "Summe");
                        text(out, font, 500, y - 20, money(net));
                        text(out, font, LEFT, y - 40, "Mehrwertsteuer 19% auf " + money(net) + " netto");
                        text(out, font, 500, y - 40, money(vat));
                        text(out, font, LEFT, y - 60, "Gesamtbetrag");
                        text(out, font, 500, y - 60, money(gross));
                        text(out, font, LEFT, y - 74, "Zahlungsbedingungen: 7 Tage ohne Abzug.");
                    }
                    text(out, font, LEFT, 60, "Bankverbindung: Beispielbank");
                    text(out, font, 330, 60, "IBAN: DE00 0000 0000 0000 0000 00");
                    text(out, font, 330, 46, "Steuernummer: 00/000/00000");
                }
            }
            doc.save(bytes);
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void header(PDPageContentStream out, PDType1Font font, float y) throws IOException {
        text(out, font, LEFT, y, "Pos.");
        text(out, font, 80, y, "Anzahl");
        text(out, font, 110, y, "Einheit");
        text(out, font, 145, y, "Artikelnr.");
        text(out, font, 180, y, "Bezeichnung");
        text(out, font, 420, y, "Einzelpreis");
        text(out, font, 495, y, "Gesamtpreis");
    }

    private static void text(PDPageContentStream out, PDType1Font font, float x, float y, String value)
            throws IOException {
        if (value == null || value.isEmpty()) {
            return;
        }
        out.beginText();
        out.setFont(font, 8);
        out.newLineAtOffset(x, y);
        out.showText(value);
        out.endText();
    }

    /** The October invoice of the tests: fixed positions, a single job and two stays. */
    static List<Line> october() {
        return List.of(
                Line.of("90.00", "Hausbetreuung und Garten,", "Ferienhaus Sonnenblick"),
                Line.of("15.60", "Mülltonnen anteilig"),
                new Line("1,5", "Std.", null, List.of("Hecke geschnitten"), "52.00", "78.00"),
                new Line("1", "Stk.", "14", List.of("Begrüßungspaket,", "Mieter Fam. Musterfrau v. 05.10.26 - 08.10.2026"), "6.60", "6.60"),
                new Line("1", "Stk.", "5", List.of("Endreinigung mit Wäsche,", "Mieter Fam. Musterfrau v. 05.10.26 - 08.10.2026"), "106.30", "106.30"),
                new Line("1", "Stk.", "14", List.of("Begrüßungspaket,", "Mieter Fam. Beispiel v. 27.10.26 - 03.11.2026"), "6.60", "6.60"),
                new Line("1", "Stk.", "5", List.of("Endreinigung mit Wäsche,", "Mieter Fam. Beispiel v. 27.10.26 - 03.11.2026"), "106.30", "106.30"));
    }
}
