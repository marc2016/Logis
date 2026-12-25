package app.logis.modules.vacationrental;

import app.logis.core.modules.ConditionalOnLogisModule;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Providers, invoices, positions and the costs of confirmed invoices (change service-invoices, design D2). */
@Repository
@ConditionalOnLogisModule(VacationRentalConfiguration.MODULE_ID)
class ServiceInvoiceStore {

    enum State {
        OPEN, CONFIRMED, DISCARDED
    }

    record Provider(Long id, Long ownerUserId, String name, Long unitId) {
    }

    record Invoice(Long id, Long providerId, String provider, Long ownerUserId, Long unitId, String number,
            LocalDate date, BigDecimal net, BigDecimal vatRate, BigDecimal vat, BigDecimal gross, boolean sumDiffers,
            State state, long version) {
    }

    record Position(Long id, int line, int position, BigDecimal quantity, String description, BigDecimal net,
            LocalDate stayFrom, LocalDate stayTo, Long categoryId) {

        boolean stay() {
            return stayFrom != null && stayTo != null;
        }
    }

    record Cost(Long id, Long costId, Long bookingId, BigDecimal amount) {
    }

    /** A cost linked to a booking, with its invoice. */
    record BookingCost(Long invoiceId, String invoiceNumber, String provider, LocalDate invoiceDate,
            BigDecimal amount) {
    }

    private static final String INVOICE_SELECT = "SELECT i.id, i.provider_id, p.name, p.owner_user_id, i.unit_id, "
            + "i.invoice_number, i.invoice_date, i.net, i.vat_rate, i.vat, i.gross, i.sum_differs, i.state, i.version "
            + "FROM vacationrental.service_invoices i JOIN vacationrental.service_providers p ON p.id = i.provider_id ";

    private static final RowMapper<Invoice> INVOICE = (rs, n) -> new Invoice(rs.getLong(1), rs.getLong(2),
            rs.getString(3), rs.getLong(4), (Long) rs.getObject(5), rs.getString(6), rs.getDate(7).toLocalDate(),
            rs.getBigDecimal(8), rs.getBigDecimal(9), rs.getBigDecimal(10), rs.getBigDecimal(11), rs.getBoolean(12),
            State.valueOf(rs.getString(13)), rs.getLong(14));

    private static final RowMapper<Position> POSITION = (rs, n) -> new Position(rs.getLong(1), rs.getInt(2),
            rs.getInt(3), rs.getBigDecimal(4), rs.getString(5), rs.getBigDecimal(6), date(rs.getDate(7)),
            date(rs.getDate(8)), (Long) rs.getObject(9));

    private final JdbcTemplate jdbc;

    ServiceInvoiceStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static LocalDate date(Date date) {
        return date == null ? null : date.toLocalDate();
    }

    // --- Providers -----------------------------------------------------------------------------

    Provider provider(Long ownerUserId, String name) {
        var found = jdbc.query("SELECT id, owner_user_id, name, unit_id FROM vacationrental.service_providers "
                        + "WHERE owner_user_id = ? AND lower(name) = lower(?)",
                (rs, n) -> new Provider(rs.getLong(1), rs.getLong(2), rs.getString(3), (Long) rs.getObject(4)),
                ownerUserId, name);
        if (!found.isEmpty()) {
            return found.getFirst();
        }
        var id = jdbc.queryForObject("INSERT INTO vacationrental.service_providers (owner_user_id, name) "
                + "VALUES (?, ?) RETURNING id", Long.class, ownerUserId, name);
        return new Provider(id, ownerUserId, name, null);
    }

    void rememberUnit(Long providerId, Long unitId) {
        jdbc.update("UPDATE vacationrental.service_providers SET unit_id = ? WHERE id = ?", unitId, providerId);
    }

    // --- Invoices ------------------------------------------------------------------------------

    Optional<Long> findByNumber(Long providerId, String number) {
        return jdbc.queryForList("SELECT id FROM vacationrental.service_invoices WHERE provider_id = ? "
                + "AND invoice_number = ?", Long.class, providerId, number).stream().findFirst();
    }

    Long create(Long providerId, Long unitId, ServiceInvoiceReader.Invoice read, Instant now) {
        var id = jdbc.queryForObject("INSERT INTO vacationrental.service_invoices (provider_id, unit_id, "
                        + "invoice_number, invoice_date, net, vat_rate, vat, gross, sum_differs, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id", Long.class, providerId, unitId,
                read.number(), Date.valueOf(read.date()), read.net(), read.vatRate(), read.vat(), read.gross(),
                !read.sumMatches(), Timestamp.from(now));
        var line = 0;
        for (var p : read.positions()) {
            line++;
            jdbc.update("INSERT INTO vacationrental.service_invoice_positions (invoice_id, line, position, quantity, "
                            + "description, net, stay_from, stay_to) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", id, line,
                    p.number(), p.quantity(), p.description(), p.net(),
                    p.stayFrom() == null ? null : Date.valueOf(p.stayFrom()),
                    p.stayTo() == null ? null : Date.valueOf(p.stayTo()));
        }
        return id;
    }

    Optional<Invoice> find(Long id) {
        return jdbc.query(INVOICE_SELECT + "WHERE i.id = ?", INVOICE, id).stream().findFirst();
    }

    /** Invoices on the units, and those without unit of the owner. Newest first. */
    List<Invoice> list(Collection<Long> unitIds, Long ownerUserId) {
        return jdbc.query(INVOICE_SELECT + "WHERE i.unit_id = ANY(?) OR (i.unit_id IS NULL AND p.owner_user_id = ?) "
                + "ORDER BY i.invoice_date DESC, i.id DESC", INVOICE, unitIds.toArray(Long[]::new), ownerUserId);
    }

    /** Sets fields and increments the version if it is still {@code version}; false if it changed meanwhile. */
    boolean setUnit(Long id, long version, Long unitId) {
        return jdbc.update("UPDATE vacationrental.service_invoices SET unit_id = ?, version = version + 1 "
                + "WHERE id = ? AND version = ?", unitId, id, version) == 1;
    }

    boolean setState(Long id, long version, State state) {
        return jdbc.update("UPDATE vacationrental.service_invoices SET state = ?, version = version + 1 "
                + "WHERE id = ? AND version = ?", state.name(), id, version) == 1;
    }

    // --- Positions -----------------------------------------------------------------------------

    List<Position> positions(Long invoiceId) {
        return jdbc.query("SELECT id, line, position, quantity, description, net, stay_from, stay_to, category_id "
                + "FROM vacationrental.service_invoice_positions WHERE invoice_id = ? ORDER BY line", POSITION,
                invoiceId);
    }

    /** Positions with category in the provider's confirmed invoices on the units, newest invoice first. */
    List<InvoiceCategorySuggester.Known> knownCategories(Long providerId, Collection<Long> unitIds) {
        return jdbc.query("SELECT p.description, p.category_id FROM vacationrental.service_invoice_positions p "
                        + "JOIN vacationrental.service_invoices i ON i.id = p.invoice_id "
                        + "WHERE i.provider_id = ? AND i.unit_id = ANY(?) AND i.state = 'CONFIRMED' "
                        + "AND p.stay_from IS NULL AND p.category_id IS NOT NULL "
                        + "ORDER BY i.invoice_date DESC, i.id DESC, p.line",
                (rs, n) -> new InvoiceCategorySuggester.Known(rs.getString(1), rs.getLong(2)), providerId,
                unitIds.toArray(Long[]::new));
    }

    void setCategory(Long invoiceId, int line, Long categoryId) {
        jdbc.update("UPDATE vacationrental.service_invoice_positions SET category_id = ? WHERE invoice_id = ? "
                + "AND line = ?", categoryId, invoiceId, line);
    }

    // --- Costs ---------------------------------------------------------------------------------

    void addCost(Long invoiceId, Long costId, Long bookingId, BigDecimal amount) {
        jdbc.update("INSERT INTO vacationrental.service_invoice_costs (invoice_id, cost_id, booking_id, amount) "
                + "VALUES (?, ?, ?, ?)", invoiceId, costId, bookingId, amount);
    }

    List<Cost> costs(Long invoiceId) {
        return jdbc.query("SELECT id, cost_id, booking_id, amount FROM vacationrental.service_invoice_costs "
                        + "WHERE invoice_id = ? ORDER BY id",
                (rs, n) -> new Cost(rs.getLong(1), rs.getLong(2), (Long) rs.getObject(3), rs.getBigDecimal(4)),
                invoiceId);
    }

    void deleteCosts(Long invoiceId) {
        jdbc.update("DELETE FROM vacationrental.service_invoice_costs WHERE invoice_id = ?", invoiceId);
    }

    List<BookingCost> ofBooking(Long bookingId) {
        return jdbc.query("SELECT i.id, i.invoice_number, p.name, i.invoice_date, c.amount "
                        + "FROM vacationrental.service_invoice_costs c "
                        + "JOIN vacationrental.service_invoices i ON i.id = c.invoice_id "
                        + "JOIN vacationrental.service_providers p ON p.id = i.provider_id "
                        + "WHERE c.booking_id = ? ORDER BY i.invoice_date, c.id",
                (rs, n) -> new BookingCost(rs.getLong(1), rs.getString(2), rs.getString(3),
                        rs.getDate(4).toLocalDate(), rs.getBigDecimal(5)), bookingId);
    }
}
