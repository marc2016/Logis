package app.logis.modules.longtermrental;

import app.logis.core.realestate.AllocableCosts.PropertyBasis;
import app.logis.modules.longtermrental.UtilityStatementStore.Statement;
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
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The PDF of a utility statement for one tenancy (design D5 of utility-statements): A4 portrait with landlord,
 * tenants, period, costs with keys and the tenant's share, advances and result.
 */
final class UtilityStatementPdf {

    record Data(PropertyBasis property, String unitName, List<String> tenants, Statement statement,
            List<UtilityCalculation.CostLine> costs, Map<Long, String> unitNames,
            UtilityCalculation.TenancyResult result) {
    }

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final float MARGIN = 56;
    private static final float WIDTH = PDRectangle.A4.getWidth();
    private static final float HEIGHT = PDRectangle.A4.getHeight();

    private final PDDocument document = new PDDocument();
    private final PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private PDPageContentStream out;
    private float y;

    private UtilityStatementPdf() {
    }

    static byte[] render(Data data) {
        try {
            return new UtilityStatementPdf().write(data);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private byte[] write(Data d) throws IOException {
        try (document) {
            newPage();
            var p = d.property();
            if (p.landlord() != null) {
                text(regular, 9, MARGIN, p.landlord());
                y -= 12;
            }
            var address = String.join(", ", java.util.stream.Stream.of(p.street(),
                    String.join(" ", java.util.stream.Stream.of(p.postalCode(), p.city())
                            .filter(s -> s != null && !s.isBlank()).toList()))
                    .filter(s -> s != null && !s.isBlank()).toList());
            if (!address.isBlank()) {
                text(regular, 9, MARGIN, address);
                y -= 12;
            }
            y -= 24;
            var period = UtilityCalculation.periodLabel(d.statement().from(), d.statement().to());
            text(bold, 16, MARGIN, "Nebenkostenabrechnung " + period);
            y -= 28;
            row("Mieter", d.tenants().isEmpty() ? "–" : String.join(", ", d.tenants()));
            row("Objekt", p.multiUnit() ? p.name() + " · " + d.unitName() : p.name());
            row("Abrechnungszeitraum", DATE.format(d.statement().from()) + " – " + DATE.format(d.statement().to()));
            row("Davon Ihr Mietzeitraum", d.result().days() + " Tage");
            y -= 16;

            float[] cols = {MARGIN, 300, 330, WIDTH - MARGIN};
            text(bold, 10, cols[0], "Kostenart");
            right(bold, 10, cols[1], "Gesamtkosten");
            text(bold, 10, cols[2], "Verteilerschlüssel");
            right(bold, 10, cols[3], "Ihr Anteil");
            y -= 6;
            line();
            y -= 14;
            for (var line : d.costs()) {
                var cost = line.cost();
                var share = d.result().shares().get(cost.id());
                if (y < MARGIN + 140) {
                    newPage();
                }
                text(regular, 10, cols[0], fit(cost.label() + " (" + DATE.format(cost.date()) + ")", 230));
                right(regular, 10, cols[1], money(cost.amount()));
                text(regular, 10, cols[2], fit(key(cost, d.unitNames()), 140));
                right(regular, 10, cols[3], money(share == null ? BigDecimal.ZERO : share));
                y -= 15;
            }
            line();
            y -= 16;
            // How costs „nach Verbrauch“ are split (change consumption-costs).
            for (var line : d.costs()) {
                var c = line.cost();
                if (c.allocation() == app.logis.core.realestate.CostAllocation.CONSUMPTION && c.baseShare() != null
                        && c.baseShare() > 0) {
                    text(regular, 9, MARGIN, fit(c.label() + ": " + c.baseShare() + " % nach Wohnfläche, "
                            + (100 - c.baseShare()) + " % nach Verbrauch", WIDTH - 2 * MARGIN));
                    y -= 12;
                }
            }
            y -= 4;
            total("Ihr Anteil an den Kosten", money(d.result().share()), false);
            total("Ihre Vorauszahlungen", "– " + money(d.result().advances()), false);
            var result = d.result().result();
            total(result.signum() > 0 ? "Nachzahlung" : result.signum() < 0 ? "Guthaben" : "Ergebnis",
                    money(result.abs()), true);
            y -= 24;
            text(regular, 9, MARGIN, "Die Kosten sind je Verteilerschlüssel nach den Tagen im Abrechnungszeitraum verteilt.");
            y -= 12;
            text(regular, 9, MARGIN, "Einwendungen sind innerhalb von 12 Monaten nach Zugang möglich.");
            y -= 12;
            text(regular, 9, MARGIN, "Erstellt am " + DATE.format(d.statement().settledOn()));
            out.close();
            var bytes = new ByteArrayOutputStream();
            document.save(bytes);
            return bytes.toByteArray();
        }
    }

    private static String key(UtilityCalculation.Cost cost, Map<Long, String> unitNames) {
        return switch (cost.allocation()) {
            case AREA -> "nach Wohnfläche";
            case OCCUPANTS -> "nach Personen";
            case UNITS -> "je Einheit gleich";
            case DIRECT -> "Einheit " + unitNames.getOrDefault(cost.unitId(), "");
            case NONE -> "nicht umlagefähig";
            case CONSUMPTION -> "Verbrauch " + ConsumptionReader.KIND_LABEL.get(cost.meterKind());
        };
    }

    static String money(BigDecimal amount) {
        var format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.GERMANY));
        return format.format(amount) + " €";
    }

    private void newPage() throws IOException {
        if (out != null) {
            out.close();
        }
        var page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        out = new PDPageContentStream(document, page);
        y = HEIGHT - MARGIN;
    }

    private void row(String label, String value) throws IOException {
        text(bold, 10, MARGIN, label);
        text(regular, 10, MARGIN + 140, fit(value, WIDTH - 2 * MARGIN - 140));
        y -= 15;
    }

    private void total(String label, String value, boolean strong) throws IOException {
        var font = strong ? bold : regular;
        text(font, 11, 330, label);
        right(font, 11, WIDTH - MARGIN, value);
        y -= 16;
    }

    private void line() throws IOException {
        out.moveTo(MARGIN, y);
        out.lineTo(WIDTH - MARGIN, y);
        out.setLineWidth(0.5f);
        out.stroke();
    }

    private void text(PDType1Font font, float size, float x, String value) throws IOException {
        out.beginText();
        out.setFont(font, size);
        out.newLineAtOffset(x, y);
        out.showText(clean(font, value));
        out.endText();
    }

    private void right(PDType1Font font, float size, float x, String value) throws IOException {
        var clean = clean(font, value);
        text(font, size, x - font.getStringWidth(clean) / 1000 * size, clean);
    }

    /** Shortens the text to the width at 10 pt. */
    private String fit(String value, float width) throws IOException {
        var clean = clean(regular, value);
        if (regular.getStringWidth(clean) / 100 <= width) {
            return clean;
        }
        while (!clean.isEmpty() && regular.getStringWidth(clean + "…") / 100 > width) {
            clean = clean.substring(0, clean.length() - 1);
        }
        return clean + "…";
    }

    /** Replaces characters the standard font cannot show. */
    private static String clean(PDType1Font font, String value) {
        var sb = new StringBuilder();
        value.codePoints().forEach(cp -> {
            var s = new String(Character.toChars(cp));
            try {
                font.encode(s);
                sb.append(s);
            } catch (IOException | IllegalArgumentException e) {
                sb.append('?');
            }
        });
        return sb.toString();
    }
}
