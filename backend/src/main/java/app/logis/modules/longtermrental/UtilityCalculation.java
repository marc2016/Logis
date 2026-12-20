package app.logis.modules.longtermrental;

import app.logis.core.realestate.CostAllocation;
import app.logis.modules.longtermrental.TenancyStore.ItemKind;
import app.logis.modules.longtermrental.TenancyStore.RentItem;
import app.logis.modules.longtermrental.TenancyStore.RentTerm;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The distribution of a utility statement (spec utility-statements, „Distribution of costs“ and „Result per
 * tenancy“; design D3). Pure: no database, no clock.
 */
final class UtilityCalculation {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    /** A unit of the property; {@code longTerm}: its usage is „Dauermiete“. */
    record Unit(Long id, String name, boolean longTerm, BigDecimal area) {
    }

    /** {@code label}: unit and tenants, for missing data. */
    record Tenancy(Long id, Long unitId, LocalDate start, LocalDate end, Integer occupants, List<RentTerm> terms,
            String label) {
    }

    /** {@code meterKind} and {@code baseShare} only for „nach Verbrauch“ (change consumption-costs). */
    record Cost(Long id, LocalDate date, String label, BigDecimal amount, CostAllocation allocation, Long unitId,
            app.logis.core.realestate.Meters.Kind meterKind, Integer baseShare) {

        Cost(Long id, LocalDate date, String label, BigDecimal amount, CostAllocation allocation, Long unitId) {
            this(id, date, label, amount, allocation, unitId, null, null);
        }
    }

    record CostLine(Cost cost, BigDecimal ownerShare) {
    }

    /** {@code shares}: cost id to the tenancy's share; {@code result} positive is an additional payment. */
    record TenancyResult(Long tenancyId, Long unitId, int days, Map<Long, BigDecimal> shares, BigDecimal share,
            BigDecimal advances, BigDecimal result) {
    }

    /** {@code hints}: worth knowing, but no reason not to settle. */
    record Result(List<CostLine> costs, List<TenancyResult> results, List<String> missing, List<String> hints) {

        Result(List<CostLine> costs, List<TenancyResult> results, List<String> missing) {
            this(costs, results, missing, List.of());
        }
    }

    private UtilityCalculation() {
    }

    static Result compute(LocalDate from, LocalDate to, List<Unit> units, List<Tenancy> tenancies, List<Cost> costs) {
        return compute(from, to, units, tenancies, costs, Map.of());
    }

    /** {@code consumption}: per meter kind, from {@link ConsumptionReader}. */
    static Result compute(LocalDate from, LocalDate to, List<Unit> units, List<Tenancy> tenancies, List<Cost> costs,
            Map<app.logis.core.realestate.Meters.Kind, ConsumptionReader.Consumption> consumption) {
        var periodDays = days(from, to, from, to);
        var longTerm = units.stream().filter(Unit::longTerm).map(Unit::id).toList();
        var relevant = tenancies.stream().filter(t -> longTerm.contains(t.unitId()))
                .filter(t -> days(from, to, t.start(), t.end()) > 0)
                .sorted(Comparator.comparing(Tenancy::unitId).thenComparing(Tenancy::start)).toList();
        var tenancyDays = new LinkedHashMap<Long, Long>();
        relevant.forEach(t -> tenancyDays.put(t.id(), days(from, to, t.start(), t.end())));

        var missing = new ArrayList<String>();
        if (costs.stream().anyMatch(c -> c.allocation() == CostAllocation.AREA
                || c.allocation() == CostAllocation.CONSUMPTION && c.baseShare() != null && c.baseShare() > 0)) {
            units.stream().filter(u -> u.area() == null).forEach(u -> missing.add(u.name() + ": Wohnfläche fehlt"));
        }
        if (costs.stream().anyMatch(c -> c.allocation() == CostAllocation.OCCUPANTS)) {
            relevant.stream().filter(t -> t.occupants() == null)
                    .forEach(t -> missing.add(t.label() + ": Personenzahl fehlt"));
        }

        var shares = new LinkedHashMap<Long, Map<Long, BigDecimal>>();
        relevant.forEach(t -> shares.put(t.id(), new LinkedHashMap<>()));
        var lines = new ArrayList<CostLine>();
        for (var cost : costs) {
            if (cost.allocation() == CostAllocation.CONSUMPTION) {
                lines.add(byConsumption(cost, units, relevant, tenancyDays, periodDays, shares,
                        consumption.getOrDefault(cost.meterKind(), ConsumptionReader.Consumption.NONE)));
                continue;
            }
            // Weight of each tenancy and the total weight including vacant days and units not let long-term.
            var weights = new LinkedHashMap<Long, BigDecimal>();
            BigDecimal total;
            switch (cost.allocation()) {
                case AREA -> {
                    total = units.stream().map(u -> area(u).multiply(BigDecimal.valueOf(periodDays)))
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    for (var t : relevant) {
                        weights.put(t.id(), area(unit(units, t.unitId()))
                                .multiply(BigDecimal.valueOf(tenancyDays.get(t.id()))));
                    }
                }
                case UNITS -> {
                    total = BigDecimal.valueOf((long) units.size() * periodDays);
                    relevant.forEach(t -> weights.put(t.id(), BigDecimal.valueOf(tenancyDays.get(t.id()))));
                }
                case OCCUPANTS -> {
                    // A vacant day of a long-term unit and every day of a unit not let long-term weigh like one
                    // person; they are the owner's share.
                    var vacant = (long) units.size() * periodDays
                            - tenancyDays.values().stream().mapToLong(Long::longValue).sum();
                    var sum = BigDecimal.valueOf(Math.max(vacant, 0));
                    for (var t : relevant) {
                        var w = BigDecimal.valueOf((long) occupants(t) * tenancyDays.get(t.id()));
                        weights.put(t.id(), w);
                        sum = sum.add(w);
                    }
                    total = sum;
                }
                case DIRECT -> {
                    total = BigDecimal.valueOf(periodDays);
                    relevant.stream().filter(t -> t.unitId().equals(cost.unitId()))
                            .forEach(t -> weights.put(t.id(), BigDecimal.valueOf(tenancyDays.get(t.id()))));
                }
                default -> throw new IllegalArgumentException("Not allocable: " + cost.allocation());
            }
            var distributed = ZERO;
            for (var entry : weights.entrySet()) {
                var share = total.signum() == 0 ? ZERO
                        : cost.amount().multiply(entry.getValue()).divide(total, 2, RoundingMode.HALF_UP);
                shares.get(entry.getKey()).put(cost.id(), share);
                distributed = distributed.add(share);
            }
            // The owner's share is the remainder, so rounding never loses a cent.
            lines.add(new CostLine(cost, cost.amount().setScale(2, RoundingMode.HALF_UP).subtract(distributed)));
        }

        var results = relevant.stream().map(t -> {
            var own = shares.get(t.id());
            var share = own.values().stream().reduce(ZERO, BigDecimal::add);
            var advances = advances(t, from, to);
            return new TenancyResult(t.id(), t.unitId(), tenancyDays.get(t.id()).intValue(), own, share, advances,
                    share.subtract(advances));
        }).toList();
        return new Result(lines, results, missing);
    }

    /**
     * „nach Verbrauch“: the base share by living area like „nach Wohnfläche“, the rest by consumption over all units
     * with a value; the owner's share is the remainder.
     */
    private static CostLine byConsumption(Cost cost, List<Unit> units, List<Tenancy> relevant,
            Map<Long, Long> tenancyDays, long periodDays, Map<Long, Map<Long, BigDecimal>> shares,
            ConsumptionReader.Consumption consumption) {
        var amount = cost.amount().setScale(2, RoundingMode.HALF_UP);
        var base = amount.multiply(BigDecimal.valueOf(cost.baseShare() == null ? 0 : cost.baseShare()))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        var rest = amount.subtract(base);
        var areaTotal = units.stream().map(u -> area(u).multiply(BigDecimal.valueOf(periodDays)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        var usage = consumption.total();
        var distributed = ZERO;
        for (var t : relevant) {
            var areaWeight = area(unit(units, t.unitId())).multiply(BigDecimal.valueOf(tenancyDays.get(t.id())));
            var basePart = areaTotal.signum() == 0 ? ZERO
                    : base.multiply(areaWeight).divide(areaTotal, 2, RoundingMode.HALF_UP);
            var used = consumption.tenancies().getOrDefault(t.id(), BigDecimal.ZERO);
            var usePart = usage.signum() == 0 ? ZERO : rest.multiply(used).divide(usage, 2, RoundingMode.HALF_UP);
            var share = basePart.add(usePart);
            shares.get(t.id()).put(cost.id(), share);
            distributed = distributed.add(share);
        }
        return new CostLine(cost, amount.subtract(distributed));
    }

    /**
     * The utilities advance due in the period, month by month and prorated by days exactly as {@link RentLedger}
     * prorates the rent.
     */
    static BigDecimal advances(Tenancy t, LocalDate from, LocalDate to) {
        var start = t.start().isAfter(from) ? t.start() : from;
        var end = t.end() == null || t.end().isAfter(to) ? to : t.end();
        var sorted = t.terms().stream().sorted(Comparator.comparing(RentTerm::validFrom)).toList();
        var total = ZERO;
        if (sorted.isEmpty() || end.isBefore(start)) {
            return total;
        }
        for (var m = YearMonth.from(start); !m.isAfter(YearMonth.from(end)); m = m.plusMonths(1)) {
            var first = m.atDay(1).isBefore(start) ? start : m.atDay(1);
            var last = end.isBefore(m.atEndOfMonth()) ? end : m.atEndOfMonth();
            var amount = termAt(sorted, first).items().stream().filter(i -> i.kind() == ItemKind.UTILITIES_ADVANCE)
                    .map(RentItem::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            var days = last.toEpochDay() - first.toEpochDay() + 1;
            total = total.add(days == m.lengthOfMonth() ? amount.setScale(2, RoundingMode.HALF_UP)
                    : amount.multiply(BigDecimal.valueOf(days))
                            .divide(BigDecimal.valueOf(m.lengthOfMonth()), 2, RoundingMode.HALF_UP));
        }
        return total;
    }

    private static RentTerm termAt(List<RentTerm> sorted, LocalDate day) {
        var found = sorted.getFirst();
        for (var t : sorted) {
            if (!t.validFrom().isAfter(day)) {
                found = t;
            }
        }
        return found;
    }

    /** „2027“ for a calendar year, else „01.01.2027 – 30.06.2027“. */
    static String periodLabel(LocalDate from, LocalDate to) {
        if (from.getDayOfYear() == 1 && to.equals(from.withDayOfYear(from.lengthOfYear()))) {
            return String.valueOf(from.getYear());
        }
        var f = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy");
        return f.format(from) + " – " + f.format(to);
    }

    /** Days of {@code [start, end]} (end null: open) inside {@code [from, to]}. */
    static long days(LocalDate from, LocalDate to, LocalDate start, LocalDate end) {
        var a = start.isAfter(from) ? start : from;
        var b = end == null || end.isAfter(to) ? to : end;
        return Math.max(0, b.toEpochDay() - a.toEpochDay() + 1);
    }

    private static Unit unit(List<Unit> units, Long id) {
        return units.stream().filter(u -> u.id().equals(id)).findFirst().orElseThrow();
    }

    private static BigDecimal area(Unit unit) {
        return unit.area() == null ? BigDecimal.ZERO : unit.area();
    }

    private static int occupants(Tenancy t) {
        return t.occupants() == null ? 0 : t.occupants();
    }
}
