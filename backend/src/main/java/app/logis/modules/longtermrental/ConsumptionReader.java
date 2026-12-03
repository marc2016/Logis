package app.logis.modules.longtermrental;

import app.logis.core.realestate.Meters;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Consumption per unit and tenancy from meter readings (spec utility-statements, „Costs by consumption“; design D2
 * of consumption-costs). Pure: no database, no clock.
 */
final class ConsumptionReader {

    /** A reading counts for a boundary if it lies within this many days of it. */
    static final int WINDOW_DAYS = 31;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    static final Map<Meters.Kind, String> KIND_LABEL = Map.of(Meters.Kind.HEAT, "Heizung", Meters.Kind.HOT_WATER,
            "Warmwasser", Meters.Kind.COLD_WATER, "Kaltwasser", Meters.Kind.ELECTRICITY, "Strom");

    /**
     * {@code units}: unit id to consumption in the period (only units with a usable value); {@code tenancies}: tenancy
     * id to its consumption.
     */
    record Consumption(Map<Long, BigDecimal> units, Map<Long, BigDecimal> tenancies) {

        static final Consumption NONE = new Consumption(Map.of(), Map.of());

        BigDecimal total() {
            return units.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }

    record Reading(Consumption consumption, List<String> missing, List<String> hints) {
    }

    private ConsumptionReader() {
    }

    static Reading read(Meters.Kind kind, LocalDate from, LocalDate to, List<Meters.Meter> meters,
            List<UtilityCalculation.Unit> units, List<UtilityCalculation.Tenancy> tenancies) {
        var label = KIND_LABEL.get(kind);
        var missing = new ArrayList<String>();
        var hints = new ArrayList<String>();
        var unitValues = new LinkedHashMap<Long, BigDecimal>();
        var tenancyValues = new LinkedHashMap<Long, BigDecimal>();
        var periodDays = UtilityCalculation.days(from, to, from, to);
        for (var unit : units) {
            var own = meters.stream().filter(m -> m.kind() == kind && unit.id().equals(m.unitId())).toList();
            var let = tenancies.stream().filter(t -> t.unitId().equals(unit.id()))
                    .filter(t -> UtilityCalculation.days(from, to, t.start(), t.end()) > 0).toList();
            var needed = unit.longTerm() && !let.isEmpty();
            if (own.isEmpty()) {
                if (needed) {
                    missing.add(unit.name() + ": kein Zähler " + label);
                }
                continue;
            }
            var total = BigDecimal.ZERO;
            var complete = true;
            var replaced = own.stream().anyMatch(Meters.Meter::archived);
            for (var meter : own) {
                var value = periodConsumption(meter, from, to, replaced);
                if (value.isEmpty()) {
                    complete = false;
                    if (needed) {
                        var date = near(meter, from).isEmpty() ? from : to;
                        missing.add(unit.name() + ": Ablesung " + label + " zum " + DATE.format(date) + " fehlt");
                    }
                } else {
                    total = total.add(value.get());
                }
            }
            if (!complete) {
                continue;
            }
            unitValues.put(unit.id(), total);
            var split = false;
            for (var t : let) {
                var a = t.start().isAfter(from) ? t.start() : from;
                var b = t.end() == null || t.end().isAfter(to) ? to : t.end();
                if (a.equals(from) && b.equals(to)) {
                    tenancyValues.put(t.id(), total);
                    continue;
                }
                var exact = exactConsumption(own, a, b, from, to);
                if (exact.isPresent()) {
                    tenancyValues.put(t.id(), exact.get());
                } else {
                    split = true;
                    var days = UtilityCalculation.days(from, to, t.start(), t.end());
                    tenancyValues.put(t.id(), total.multiply(BigDecimal.valueOf(days))
                            .divide(BigDecimal.valueOf(periodDays), 6, java.math.RoundingMode.HALF_UP));
                }
            }
            if (split) {
                hints.add(unit.name() + ": Verbrauch " + label + " nach Tagen aufgeteilt");
            }
        }
        return new Reading(new Consumption(unitValues, tenancyValues), missing, hints);
    }

    /**
     * Consumption of a meter in the period. Active meters need a reading near both boundaries, except that a
     * replacement counts from its first reading; an archived (replaced) meter counts from its first to its last
     * reading near or within the period.
     */
    private static Optional<BigDecimal> periodConsumption(Meters.Meter meter, LocalDate from, LocalDate to,
            boolean replaced) {
        if (meter.archived()) {
            var inRange = meter.readings().stream().filter(r -> !r.date().isBefore(from.minusDays(WINDOW_DAYS))
                    && !r.date().isAfter(to.plusDays(WINDOW_DAYS))).toList();
            if (inRange.size() < 2) {
                return Optional.of(BigDecimal.ZERO);
            }
            return Optional.of(inRange.getLast().value().subtract(inRange.getFirst().value()));
        }
        var start = near(meter, from);
        if (start.isEmpty() && replaced && !meter.readings().isEmpty()
                && meter.readings().getFirst().date().isAfter(from)) {
            // The replacement of an archived meter counts from its first reading.
            start = Optional.of(meter.readings().getFirst());
        }
        var end = near(meter, to);
        if (start.isEmpty() || end.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(end.get().value().subtract(start.get().value()));
    }

    /** The tenancy's own consumption if every active meter has readings on its boundaries; archived meters: none. */
    private static Optional<BigDecimal> exactConsumption(List<Meters.Meter> meters, LocalDate a, LocalDate b,
            LocalDate from, LocalDate to) {
        var total = BigDecimal.ZERO;
        for (var meter : meters) {
            if (meter.archived()) {
                return Optional.empty();
            }
            // A move-in reading may be taken the day before, a move-out reading the day after.
            var start = a.equals(from) ? near(meter, from) : on(meter, a, a.minusDays(1));
            var end = b.equals(to) ? near(meter, to) : on(meter, b, b.plusDays(1));
            if (start.isEmpty() || end.isEmpty()) {
                return Optional.empty();
            }
            total = total.add(end.get().value().subtract(start.get().value()));
        }
        return Optional.of(total);
    }

    private static Optional<Meters.Reading> on(Meters.Meter meter, LocalDate day, LocalDate alternative) {
        return meter.readings().stream().filter(r -> r.date().equals(day)).findFirst()
                .or(() -> meter.readings().stream().filter(r -> r.date().equals(alternative)).findFirst());
    }

    /** The reading nearest to the day within the window; on a tie the earlier one. */
    static Optional<Meters.Reading> near(Meters.Meter meter, LocalDate day) {
        Meters.Reading best = null;
        long bestDistance = Long.MAX_VALUE;
        for (var r : meter.readings()) {
            var distance = Math.abs(r.date().toEpochDay() - day.toEpochDay());
            if (distance <= WINDOW_DAYS && distance < bestDistance) {
                best = r;
                bestDistance = distance;
            }
        }
        return Optional.ofNullable(best);
    }
}
