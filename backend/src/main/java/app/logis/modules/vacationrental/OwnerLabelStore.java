package app.logis.modules.vacationrental;

import app.logis.core.modules.ConditionalOnLogisModule;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Labels of owner uses per unit (change booking-notes-labels, design D1). */
@Repository
@ConditionalOnLogisModule(VacationRentalConfiguration.MODULE_ID)
class OwnerLabelStore {

    private final JdbcTemplate jdbc;

    OwnerLabelStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Label names per booking, sorted by name. */
    Map<Long, List<String>> ofBookings(Collection<Long> bookingIds) {
        var result = new LinkedHashMap<Long, List<String>>();
        if (bookingIds.isEmpty()) {
            return result;
        }
        jdbc.query("SELECT bl.booking_id, l.name FROM vacationrental.booking_labels bl "
                + "JOIN vacationrental.owner_labels l ON l.id = bl.label_id WHERE bl.booking_id = ANY(?) "
                + "ORDER BY lower(l.name)", rs -> {
            result.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>()).add(rs.getString(2));
        }, (Object) bookingIds.toArray(Long[]::new));
        return result;
    }

    /** The labels of the unit that an owner use refers to, sorted by name. */
    List<String> ofUnit(Long unitId) {
        return jdbc.queryForList("SELECT l.name FROM vacationrental.owner_labels l WHERE l.unit_id = ? "
                + "AND EXISTS (SELECT 1 FROM vacationrental.booking_labels bl WHERE bl.label_id = l.id) "
                + "ORDER BY lower(l.name)", String.class, unitId);
    }

    /** Replaces the labels of a booking with the given names on its unit, creating missing labels. */
    void replace(Long bookingId, Long unitId, List<String> names) {
        jdbc.update("DELETE FROM vacationrental.booking_labels WHERE booking_id = ?", bookingId);
        for (var name : names) {
            var id = jdbc.query("SELECT id FROM vacationrental.owner_labels WHERE unit_id = ? AND lower(name) = ?",
                    (rs, i) -> rs.getLong(1), unitId, name.toLowerCase(Locale.ROOT)).stream().findFirst()
                    .orElseGet(() -> jdbc.queryForObject("INSERT INTO vacationrental.owner_labels (unit_id, name) "
                            + "VALUES (?, ?) RETURNING id", Long.class, unitId, name));
            jdbc.update("INSERT INTO vacationrental.booking_labels (booking_id, label_id) VALUES (?, ?) "
                    + "ON CONFLICT DO NOTHING", bookingId, id);
        }
    }

    /** Removes labels no owner use refers to any more. */
    void removeUnused() {
        jdbc.update("DELETE FROM vacationrental.owner_labels l WHERE NOT EXISTS "
                + "(SELECT 1 FROM vacationrental.booking_labels bl WHERE bl.label_id = l.id)");
    }

    // --- Management (change owner-label-management) ------------------------------------------

    record Managed(Long id, String name, int ownerUses, int nights) {
    }

    /** Labels of the unit carried by owner uses, with their number and nights (not cancelled), sorted by name. */
    List<Managed> manage(Long unitId) {
        return jdbc.query("SELECT l.id, l.name, count(b.id), "
                + "coalesce(sum(CASE WHEN b.cancelled THEN 0 ELSE b.departure - b.arrival END), 0) "
                + "FROM vacationrental.owner_labels l JOIN vacationrental.booking_labels bl ON bl.label_id = l.id "
                + "JOIN vacationrental.bookings b ON b.id = bl.booking_id WHERE l.unit_id = ? "
                + "GROUP BY l.id, l.name ORDER BY lower(l.name)",
                (rs, i) -> new Managed(rs.getLong(1), rs.getString(2), rs.getInt(3), rs.getInt(4)), unitId);
    }

    /** Whether the label belongs to the unit. */
    boolean belongsTo(Long labelId, Long unitId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM vacationrental.owner_labels "
                + "WHERE id = ? AND unit_id = ?)", Boolean.class, labelId, unitId));
    }

    /** False if another label of the unit has the name already. */
    boolean rename(Long labelId, Long unitId, String name) {
        if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM vacationrental.owner_labels "
                + "WHERE unit_id = ? AND lower(name) = ? AND id <> ?)", Boolean.class, unitId,
                name.toLowerCase(Locale.ROOT), labelId))) {
            return false;
        }
        jdbc.update("UPDATE vacationrental.owner_labels SET name = ? WHERE id = ?", name, labelId);
        return true;
    }

    /** Moves the owner uses of {@code sourceId} to {@code targetId} and removes the source. */
    void merge(Long sourceId, Long targetId) {
        jdbc.update("INSERT INTO vacationrental.booking_labels (booking_id, label_id) SELECT booking_id, ? "
                + "FROM vacationrental.booking_labels WHERE label_id = ? ON CONFLICT DO NOTHING", targetId, sourceId);
        jdbc.update("DELETE FROM vacationrental.owner_labels WHERE id = ?", sourceId);
    }

    void delete(Long labelId) {
        jdbc.update("DELETE FROM vacationrental.owner_labels WHERE id = ?", labelId);
    }
}
