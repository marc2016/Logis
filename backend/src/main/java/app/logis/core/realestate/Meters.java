package app.logis.core.realestate;

import app.logis.core.documents.Documents;
import app.logis.core.web.ApiException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Meters of a property and its units with dated readings (spec meters). Public API for modules: {@link #ofProperty}
 * returns all meters with readings, without access check, for the utility statement of a property.
 */
@Service
@Transactional
public class Meters {

    static final String NOT_FOUND = "Zähler nicht gefunden";
    static final String READING_NOT_FOUND = "Ablesung nicht gefunden";
    static final String OUT_OF_ORDER = "Der Zählerstand passt nicht zu den Ablesungen davor und danach.";
    static final String READING_TYPE = "realestate.reading";

    public enum Kind {
        HEAT, HOT_WATER, COLD_WATER, ELECTRICITY
    }

    public enum Measure {
        KWH, CUBIC_METRES, UNITS
    }

    public record Reading(Long id, LocalDate date, BigDecimal value) {
    }

    /** {@code unitId} null: a meter of the whole property. Readings oldest first. */
    public record Meter(Long id, Long propertyId, Long unitId, Kind kind, String number, Measure measure, String note,
            boolean archived, long version, List<Reading> readings) {
    }

    record MeterInput(Long unitId, Kind kind, String number, Measure measure, String note) {
    }

    private final JdbcTemplate jdbc;
    private final PropertyAccess access;
    private final UnitRepository units;
    private final Documents documents;

    Meters(JdbcTemplate jdbc, PropertyAccess access, UnitRepository units, Documents documents) {
        this.jdbc = jdbc;
        this.access = access;
        this.units = units;
        this.documents = documents;
    }

    /** All meters of the property with their readings. Performs no access check (caller checked the property). */
    @Transactional(readOnly = true)
    public List<Meter> ofProperty(Long propertyId) {
        var readings = new LinkedHashMap<Long, List<Reading>>();
        jdbc.query("SELECT r.meter_id, r.id, r.reading_date, r.value FROM core.meter_readings r "
                + "JOIN core.meters m ON m.id = r.meter_id WHERE m.property_id = ? ORDER BY r.reading_date", rs -> {
            readings.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                    .add(new Reading(rs.getLong(2), rs.getDate(3).toLocalDate(), rs.getBigDecimal(4)));
        }, propertyId);
        return jdbc.query("SELECT id, property_id, unit_id, kind, number, measure, note, archived, version "
                        + "FROM core.meters WHERE property_id = ? ORDER BY unit_id NULLS FIRST, archived, kind, number, id",
                (rs, i) -> new Meter(rs.getLong(1), rs.getLong(2), (Long) rs.getObject(3, Long.class),
                        Kind.valueOf(rs.getString(4)), rs.getString(5), Measure.valueOf(rs.getString(6)),
                        rs.getString(7), rs.getBoolean(8), rs.getLong(9),
                        readings.getOrDefault(rs.getLong(1), List.of())), propertyId);
    }

    /** The meters the user may see, with whether they may change each. */
    @Transactional(readOnly = true)
    List<Map.Entry<Meter, Boolean>> visible(Long userId, Long propertyId) {
        var view = access.require(propertyId, userId);
        return ofProperty(propertyId).stream().filter(m -> view.roleOn(m.unitId()).isPresent())
                .map(m -> Map.entry(m, view.canEdit(m.unitId()))).toList();
    }

    Meter create(Long userId, Long propertyId, MeterInput input) {
        var view = access.require(propertyId, userId);
        if (input.unitId() != null && units.findById(input.unitId()).filter(u -> u.getPropertyId().equals(propertyId))
                .isEmpty()) {
            throw ApiException.notFound("Einheit nicht gefunden");
        }
        requireEditor(view, input.unitId());
        validate(input);
        var id = jdbc.queryForObject("INSERT INTO core.meters (property_id, unit_id, kind, number, measure, note) "
                        + "VALUES (?, ?, ?, ?, ?, ?) RETURNING id", Long.class, propertyId, input.unitId(),
                input.kind().name(), input.number().trim(), input.measure().name(), note(input.note()));
        return meter(id);
    }

    Meter update(Long userId, Long meterId, MeterInput input) {
        var meter = requireEditable(userId, meterId);
        validate(input);
        jdbc.update("UPDATE core.meters SET kind = ?, number = ?, measure = ?, note = ?, version = version + 1 "
                        + "WHERE id = ?", input.kind().name(), input.number().trim(), input.measure().name(),
                note(input.note()), meter.id());
        return meter(meterId);
    }

    Meter setArchived(Long userId, Long meterId, boolean archived) {
        requireEditable(userId, meterId);
        jdbc.update("UPDATE core.meters SET archived = ?, version = version + 1 WHERE id = ?", archived, meterId);
        return meter(meterId);
    }

    void delete(Long userId, Long meterId) {
        var meter = requireEditable(userId, meterId);
        if (!meter.readings().isEmpty()) {
            throw ApiException.conflict("Der Zähler hat Ablesungen und kann nur archiviert werden.");
        }
        jdbc.update("DELETE FROM core.meters WHERE id = ?", meterId);
    }

    Reading addReading(Long userId, Long meterId, LocalDate date, BigDecimal value) {
        var meter = requireEditable(userId, meterId);
        if (meter.archived()) {
            throw ApiException.conflict("Ein archivierter Zähler nimmt keine Ablesungen mehr an.");
        }
        var clean = value(date, value);
        requireInOrder(meter, null, date, clean);
        try {
            var id = jdbc.queryForObject("INSERT INTO core.meter_readings (meter_id, reading_date, value) VALUES (?, ?, ?) "
                    + "RETURNING id", Long.class, meterId, Date.valueOf(date), clean);
            return new Reading(id, date, clean);
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("Für diesen Tag gibt es schon eine Ablesung.");
        }
    }

    Reading updateReading(Long userId, Long readingId, LocalDate date, BigDecimal value) {
        var meter = requireEditable(userId, meterOfReading(readingId));
        var clean = value(date, value);
        requireInOrder(meter, readingId, date, clean);
        try {
            jdbc.update("UPDATE core.meter_readings SET reading_date = ?, value = ? WHERE id = ?", Date.valueOf(date),
                    clean, readingId);
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("Für diesen Tag gibt es schon eine Ablesung.");
        }
        return new Reading(readingId, date, clean);
    }

    void deleteReading(Long userId, Long readingId) {
        requireEditable(userId, meterOfReading(readingId));
        documents.deleteAll(READING_TYPE, readingId);
        jdbc.update("DELETE FROM core.meter_readings WHERE id = ?", readingId);
    }

    /** Photos of all readings of the property, before the property and its meters are deleted. */
    void deletePhotos(Long propertyId) {
        jdbc.queryForList("SELECT r.id FROM core.meter_readings r JOIN core.meters m ON m.id = r.meter_id "
                + "WHERE m.property_id = ?", Long.class, propertyId)
                .forEach(id -> documents.deleteAll(READING_TYPE, id));
    }

    // --- For the photo owner type -----------------------------------------------------------------

    @Transactional(readOnly = true)
    boolean canReadReading(Long readingId, Long userId) {
        return readingMeter(readingId).map(m -> {
            try {
                return access.require(m.propertyId(), userId).roleOn(m.unitId()).isPresent();
            } catch (ApiException e) {
                return false;
            }
        }).orElse(false);
    }

    @Transactional(readOnly = true)
    boolean canWriteReading(Long readingId, Long userId) {
        return readingMeter(readingId).map(m -> access.require(m.propertyId(), userId).canEdit(m.unitId()))
                .orElse(false);
    }

    // --- Helpers ----------------------------------------------------------------------------------

    private java.util.Optional<Meter> readingMeter(Long readingId) {
        return jdbc.queryForList("SELECT meter_id FROM core.meter_readings WHERE id = ?", Long.class, readingId)
                .stream().findFirst().map(this::meter);
    }

    private Long meterOfReading(Long readingId) {
        return jdbc.queryForList("SELECT meter_id FROM core.meter_readings WHERE id = ?", Long.class, readingId)
                .stream().findFirst().orElseThrow(() -> ApiException.notFound(READING_NOT_FOUND));
    }

    private Meter meter(Long id) {
        var propertyId = jdbc.queryForList("SELECT property_id FROM core.meters WHERE id = ?", Long.class, id).stream()
                .findFirst().orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        return ofProperty(propertyId).stream().filter(m -> m.id().equals(id)).findFirst().orElseThrow();
    }

    /** 404 if invisible, 403 below EDITOR on the meter's target. */
    private Meter requireEditable(Long userId, Long meterId) {
        var meter = meter(meterId);
        var view = access.require(meter.propertyId(), userId);
        if (view.roleOn(meter.unitId()).isEmpty()) {
            throw ApiException.notFound(NOT_FOUND);
        }
        requireEditor(view, meter.unitId());
        return meter;
    }

    private static void requireEditor(PropertyAccess.View view, Long unitId) {
        if (view.roleOn(unitId).isEmpty()) {
            throw ApiException.notFound(NOT_FOUND);
        }
        if (!view.canEdit(unitId)) {
            throw ApiException.forbidden("Dafür fehlt die Berechtigung.");
        }
    }

    private static void requireInOrder(Meter meter, Long exceptId, LocalDate date, BigDecimal value) {
        for (var r : meter.readings()) {
            if (r.id().equals(exceptId)) {
                continue;
            }
            if (r.date().isBefore(date) && r.value().compareTo(value) > 0
                    || r.date().isAfter(date) && r.value().compareTo(value) < 0) {
                throw ApiException.badRequest(OUT_OF_ORDER);
            }
        }
    }

    private static void validate(MeterInput input) {
        if (input.kind() == null || input.measure() == null) {
            throw ApiException.badRequest("Bitte Art und Einheit des Zählers wählen.");
        }
        if (input.number() == null || input.number().isBlank()) {
            throw ApiException.badRequest("Bitte eine Zählernummer angeben.");
        }
        if (input.number().trim().length() > 64) {
            throw ApiException.badRequest("Die Zählernummer darf höchstens 64 Zeichen lang sein.");
        }
    }

    private static String note(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        if (note.trim().length() > 500) {
            throw ApiException.badRequest("Die Notiz darf höchstens 500 Zeichen lang sein.");
        }
        return note.trim();
    }

    private static BigDecimal value(LocalDate date, BigDecimal value) {
        if (date == null) {
            throw ApiException.badRequest("Bitte ein Datum angeben.");
        }
        if (value == null || value.signum() < 0) {
            throw ApiException.badRequest("Bitte einen Zählerstand von mindestens 0 angeben.");
        }
        if (value.stripTrailingZeros().scale() > 3 || value.compareTo(new BigDecimal("99999999999")) > 0) {
            throw ApiException.badRequest("Bitte einen gültigen Zählerstand angeben, z. B. 12.345,678.");
        }
        return value.setScale(3, RoundingMode.UNNECESSARY);
    }
}
