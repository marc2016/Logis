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
}
