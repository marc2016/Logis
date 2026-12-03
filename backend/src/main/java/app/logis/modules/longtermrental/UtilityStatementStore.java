package app.logis.modules.longtermrental;

import app.logis.core.modules.ConditionalOnLogisModule;
import app.logis.core.realestate.CostAllocation;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Rows of utility statements (change utility-statements, design D2). */
@Repository
@ConditionalOnLogisModule(LongTermRentalConfiguration.MODULE_ID)
class UtilityStatementStore {

    enum State {
        DRAFT, SETTLED
    }

    record Statement(Long id, Long propertyId, LocalDate from, LocalDate to, State state, LocalDate settledOn,
            long version) {
    }

    /** A frozen cost line. */
    record CostLine(Long id, Long costId, LocalDate date, String label, BigDecimal amount, CostAllocation allocation,
            Long unitId, BigDecimal ownerShare, app.logis.core.realestate.Meters.Kind meterKind, Integer baseShare) {
    }

    /** A frozen result; {@code shares}: cost id to the tenancy's share. */
    record Result(Long id, Long tenancyId, Long unitId, int days, BigDecimal share, BigDecimal advances,
            BigDecimal result, Long documentId, Map<Long, BigDecimal> shares, java.time.Instant sentAt, String sentTo) {
    }

    private static final String COLUMNS = "id, property_id, period_from, period_to, state, settled_on, version";

    private final JdbcTemplate jdbc;

    UtilityStatementStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Statement> byId(Long id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM longtermrental.utility_statements WHERE id = ?",
                UtilityStatementStore::statement, id).stream().findFirst();
    }

    List<Statement> ofProperties(Collection<Long> propertyIds) {
        if (propertyIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query("SELECT " + COLUMNS + " FROM longtermrental.utility_statements WHERE property_id = ANY(?) "
                        + "ORDER BY period_from DESC, id DESC", UtilityStatementStore::statement,
                (Object) propertyIds.toArray(Long[]::new));
    }

    /** Throws {@code DataIntegrityViolationException} if the period overlaps another statement of the property. */
    Long insert(Long propertyId, LocalDate from, LocalDate to) {
        return jdbc.queryForObject("INSERT INTO longtermrental.utility_statements (property_id, period_from, period_to) "
                + "VALUES (?, ?, ?) RETURNING id", Long.class, propertyId, Date.valueOf(from), Date.valueOf(to));
    }

    /** Returns false if the statement is no longer a draft. */
    boolean settle(Long id, LocalDate on) {
        return jdbc.update("UPDATE longtermrental.utility_statements SET state = 'SETTLED', settled_on = ?, "
                + "version = version + 1 WHERE id = ? AND state = 'DRAFT'", Date.valueOf(on), id) == 1;
    }

    /** Removes the frozen data and makes the statement a draft again; false if it was not settled. */
    boolean unsettle(Long id) {
        jdbc.update("DELETE FROM longtermrental.utility_statement_results WHERE statement_id = ?", id);
        jdbc.update("DELETE FROM longtermrental.utility_statement_costs WHERE statement_id = ?", id);
        return jdbc.update("UPDATE longtermrental.utility_statements SET state = 'DRAFT', settled_on = NULL, "
                + "version = version + 1 WHERE id = ? AND state = 'SETTLED'", id) == 1;
    }

    /** Deletes a draft; false if it is settled. */
    boolean deleteDraft(Long id) {
        return jdbc.update("DELETE FROM longtermrental.utility_statements WHERE id = ? AND state = 'DRAFT'", id) == 1;
    }

    // --- Frozen data ------------------------------------------------------------------------------

    Long insertCost(Long statementId, int position, UtilityCalculation.CostLine line) {
        var c = line.cost();
        return jdbc.queryForObject("INSERT INTO longtermrental.utility_statement_costs (statement_id, position, cost_id, "
                        + "cost_date, label, amount, allocation, unit_id, owner_share, meter_kind, base_share) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id", Long.class, statementId, position,
                c.id(), Date.valueOf(c.date()), c.label().length() > 200 ? c.label().substring(0, 200) : c.label(),
                c.amount(), c.allocation().name(), c.unitId(), line.ownerShare(),
                c.meterKind() == null ? null : c.meterKind().name(), c.baseShare());
    }

    Long insertResult(Long statementId, UtilityCalculation.TenancyResult r) {
        return jdbc.queryForObject("INSERT INTO longtermrental.utility_statement_results (statement_id, tenancy_id, "
                        + "unit_id, days, share, advances, result) VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id", Long.class,
                statementId, r.tenancyId(), r.unitId(), r.days(), r.share(), r.advances(), r.result());
    }

    void insertShare(Long resultId, Long costLineId, BigDecimal amount) {
        jdbc.update("INSERT INTO longtermrental.utility_statement_shares (result_id, cost_line_id, amount) "
                + "VALUES (?, ?, ?)", resultId, costLineId, amount);
    }

    void setDocument(Long resultId, Long documentId) {
        jdbc.update("UPDATE longtermrental.utility_statement_results SET document_id = ? WHERE id = ?", documentId,
                resultId);
    }

    List<CostLine> costs(Long statementId) {
        return jdbc.query("SELECT id, cost_id, cost_date, label, amount, allocation, unit_id, owner_share, meter_kind, "
                        + "base_share FROM longtermrental.utility_statement_costs WHERE statement_id = ? ORDER BY position",
                (rs, i) -> new CostLine(rs.getLong(1), rs.getLong(2), rs.getDate(3).toLocalDate(), rs.getString(4),
                        rs.getBigDecimal(5), CostAllocation.valueOf(rs.getString(6)),
                        (Long) rs.getObject(7, Long.class), rs.getBigDecimal(8),
                        rs.getString(9) == null ? null : app.logis.core.realestate.Meters.Kind.valueOf(rs.getString(9)),
                        (Integer) rs.getObject(10, Integer.class)), statementId);
    }

    List<Result> results(Long statementId) {
        var shares = new LinkedHashMap<Long, Map<Long, BigDecimal>>();
        jdbc.query("SELECT s.result_id, c.cost_id, s.amount FROM longtermrental.utility_statement_shares s "
                + "JOIN longtermrental.utility_statement_costs c ON c.id = s.cost_line_id "
                + "WHERE c.statement_id = ? ORDER BY c.position", rs -> {
            shares.computeIfAbsent(rs.getLong(1), k -> new LinkedHashMap<>()).put(rs.getLong(2), rs.getBigDecimal(3));
        }, statementId);
        var list = new ArrayList<Result>();
        jdbc.query("SELECT id, tenancy_id, unit_id, days, share, advances, result, document_id, sent_at, sent_to "
                + "FROM longtermrental.utility_statement_results WHERE statement_id = ? ORDER BY id", rs -> {
            var sentAt = rs.getTimestamp(9);
            list.add(new Result(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getInt(4), rs.getBigDecimal(5),
                    rs.getBigDecimal(6), rs.getBigDecimal(7), (Long) rs.getObject(8, Long.class),
                    shares.getOrDefault(rs.getLong(1), Map.of()), sentAt == null ? null : sentAt.toInstant(),
                    rs.getString(10)));
        }, statementId);
        return list;
    }

    void markSent(Long resultId, java.time.Instant at, String to) {
        jdbc.update("UPDATE longtermrental.utility_statement_results SET sent_at = ?, sent_to = ? WHERE id = ?",
                java.sql.Timestamp.from(at), to.length() > 2000 ? to.substring(0, 2000) : to, resultId);
    }

    private static Statement statement(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        var settled = rs.getDate("settled_on");
        return new Statement(rs.getLong("id"), rs.getLong("property_id"), rs.getDate("period_from").toLocalDate(),
                rs.getDate("period_to").toLocalDate(), State.valueOf(rs.getString("state")),
                settled == null ? null : settled.toLocalDate(), rs.getLong("version"));
    }
}
