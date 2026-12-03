package app.logis.modules.vacationrental;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Reads invoices of service providers with a table of positions (spec service-invoices, „Recognise service
 * invoices“; design D1). Pure: no database. Returns empty for every PDF that does not have the expected layout.
 */
final class ServiceInvoiceReader {

    /** A position; {@code stayFrom}/{@code stayTo} for positions that name a guest stay. */
    record Position(int number, BigDecimal quantity, String description, BigDecimal net, LocalDate stayFrom,
            LocalDate stayTo) {
    }

    record Invoice(String number, LocalDate date, List<Position> positions, BigDecimal net, BigDecimal vatRate,
            BigDecimal vat, BigDecimal gross) {

        /** Whether the positions add up to the net sum. */
        boolean sumMatches() {
            return positions.stream().map(Position::net).reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(net) == 0;
        }
    }

    private static final String AMOUNT = "(-?\\d{1,3}(?:\\.\\d{3})*,\\d{2})\\s*€?";
    private static final Pattern NUMBER = Pattern.compile("Rechnungs-?\\s?Nr\\.?:?\\s*([A-Za-z0-9/-]+)");
    private static final Pattern DATE = Pattern.compile("(?m)^\\s*Datum:?\\s+(\\d{2}\\.\\d{2}\\.\\d{4})|\\bDatum:?\\s+(\\d{2}\\.\\d{2}\\.\\d{4})");
    private static final Pattern HEADER = Pattern.compile("^Pos\\.?\\s.*Bezeichnung.*Gesamtpreis");
    private static final Pattern POSITION = Pattern.compile(
            "^(\\d{1,3})\\s+(\\d+(?:,\\d+)?)\\s+(\\S+)\\s+(?:(\\d+)\\s+)?(.+?)\\s+" + AMOUNT + "\\s+" + AMOUNT + "$");
    private static final Pattern SUM = Pattern.compile("^Summe\\s+" + AMOUNT + "$");
    private static final Pattern VAT = Pattern.compile("^Mehrwertsteuer\\s+(\\d+(?:,\\d+)?)\\s*%.*?\\s" + AMOUNT + "$");
    private static final Pattern GROSS = Pattern.compile("^Gesamtbetrag\\s+" + AMOUNT + "$");
    /** Footer lines that end the table on a page. */
    private static final Pattern FOOTER = Pattern.compile(
            "Bankverbindung|IBAN|BIC|Steuernummer|USt|Kto\\b|Seite \\d+ von \\d+|Zahlungsbedingungen");
    private static final Pattern STAY = Pattern.compile(
            "v\\.\\s*(\\d{1,2}\\.\\d{1,2}\\.\\d{2,4})\\s*-\\s*(\\d{1,2}\\.\\d{1,2}\\.\\d{2,4})");
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("d.M.yyyy");
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("d.M.yy");

    private ServiceInvoiceReader() {
    }

    static Optional<Invoice> read(byte[] pdf) {
        try (var doc = Loader.loadPDF(pdf)) {
            var stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return readText(stripper.getText(doc));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    static Optional<Invoice> readText(String text) {
        var number = NUMBER.matcher(text);
        var date = DATE.matcher(text);
        if (!number.find() || !date.find() || text.lines().noneMatch(l -> HEADER.matcher(l.strip()).find())) {
            return Optional.empty();
        }
        var invoiceDate = parseDate(date.group(1) != null ? date.group(1) : date.group(2));
        if (invoiceDate == null) {
            return Optional.empty();
        }
        var positions = new ArrayList<Builder>();
        BigDecimal net = null;
        BigDecimal rate = null;
        BigDecimal vat = null;
        BigDecimal gross = null;
        var inTable = false;
        for (var raw : text.lines().toList()) {
            var line = raw.strip().replaceAll("\\s+", " ");
            if (line.isEmpty()) {
                continue;
            }
            if (HEADER.matcher(line).find()) {
                inTable = true;
                continue;
            }
            var m = SUM.matcher(line);
            if (m.matches()) {
                net = amount(m.group(1));
                inTable = false;
                continue;
            }
            m = VAT.matcher(line);
            if (m.matches()) {
                rate = new BigDecimal(m.group(1).replace(',', '.'));
                vat = amount(m.group(2));
                continue;
            }
            m = GROSS.matcher(line);
            if (m.matches()) {
                gross = amount(m.group(1));
                continue;
            }
            if (!inTable) {
                continue;
            }
            if (FOOTER.matcher(line).find()) {
                inTable = false;
                continue;
            }
            m = POSITION.matcher(line);
            if (m.matches()) {
                positions.add(new Builder(Integer.parseInt(m.group(1)), new BigDecimal(m.group(2).replace(',', '.')),
                        m.group(5).strip(), amount(m.group(7))));
            } else if (!positions.isEmpty()) {
                positions.getLast().more(line);
            }
        }
        if (positions.isEmpty() || net == null || rate == null || gross == null) {
            return Optional.empty();
        }
        return Optional.of(new Invoice(number.group(1), invoiceDate,
                positions.stream().map(Builder::build).toList(), net, rate, vat, gross));
    }

    private static final class Builder {
        private final int number;
        private final BigDecimal quantity;
        private final StringBuilder description;
        private final BigDecimal net;

        Builder(int number, BigDecimal quantity, String description, BigDecimal net) {
            this.number = number;
            this.quantity = quantity;
            this.description = new StringBuilder(description);
            this.net = net;
        }

        void more(String line) {
            description.append(' ').append(line);
        }

        Position build() {
            var text = description.toString().replaceAll("\\s*,\\s*$", "").replaceAll(",\\s+", ", ").strip();
            var stay = STAY.matcher(text);
            LocalDate from = null;
            LocalDate to = null;
            if (stay.find()) {
                from = parseDate(stay.group(1));
                to = parseDate(stay.group(2));
                if (from == null || to == null || !to.isAfter(from)) {
                    from = null;
                    to = null;
                }
            }
            return new Position(number, quantity, text.length() > 500 ? text.substring(0, 500) : text, net, from, to);
        }
    }

    static LocalDate parseDate(String text) {
        try {
            var parts = text.split("\\.");
            return parts[2].length() == 2 ? LocalDate.parse(text, SHORT) : LocalDate.parse(text, FULL);
        } catch (DateTimeParseException | ArrayIndexOutOfBoundsException e) {
            return null;
        }
    }

    private static BigDecimal amount(String text) {
        return new BigDecimal(text.replace(".", "").replace(',', '.'));
    }
}
