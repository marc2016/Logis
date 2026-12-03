package app.logis.modules.longtermrental;

import app.logis.core.realestate.CostAllocation;
import app.logis.core.realestate.Meters;
import app.logis.modules.longtermrental.TenancyStore.ItemKind;
import app.logis.modules.longtermrental.TenancyStore.RentItem;
import app.logis.modules.longtermrental.TenancyStore.RentTerm;
import app.logis.modules.longtermrental.UtilityCalculation.Cost;
import app.logis.modules.longtermrental.UtilityCalculation.Tenancy;
import app.logis.modules.longtermrental.UtilityCalculation.Unit;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Costs „nach Verbrauch“ (spec utility-statements, „Costs by consumption“). Invented values. */
class ConsumptionCostsTest {

    private static final LocalDate FROM = LocalDate.of(2027, 1, 1);
    private static final LocalDate TO = LocalDate.of(2027, 12, 31);
    private static final Unit W1 = new Unit(1L, "Whg. 1", true, new BigDecimal("60"));
    private static final Unit W2 = new Unit(2L, "Whg. 2", true, new BigDecimal("40"));
    private static final Cost HOT_WATER = new Cost(100L, LocalDate.of(2027, 12, 1), "Warmwasser", new BigDecimal("1000.00"),
            CostAllocation.CONSUMPTION, null, Meters.Kind.HOT_WATER, 30);

    private static List<RentTerm> terms() {
        return List.of(new RentTerm(1L, FROM.minusYears(1), List.of(
                new RentItem(ItemKind.COLD_RENT, null, new BigDecimal("650.00")),
                new RentItem(ItemKind.UTILITIES_ADVANCE, null, new BigDecimal("150.00")))));
    }

    private static Tenancy tenancy(long id, long unitId, String start, String end) {
        return new Tenancy(id, unitId, LocalDate.parse(start), end == null ? null : LocalDate.parse(end), 1, terms(),
                "Whg. " + unitId);
    }

    private static Meters.Meter meter(long id, long unitId, boolean archived, Object... readings) {
        var list = new java.util.ArrayList<Meters.Reading>();
        for (int i = 0; i < readings.length; i += 2) {
            list.add(new Meters.Reading((long) i, LocalDate.parse((String) readings[i]), new BigDecimal((String) readings[i + 1])));
        }
        return new Meters.Meter(id, 9L, unitId, Meters.Kind.HOT_WATER, "WW-" + id, Meters.Measure.CUBIC_METRES, null,
                archived, 0, list);
    }

    private static UtilityCalculation.Result compute(List<Tenancy> tenancies, List<Meters.Meter> meters) {
        var reading = ConsumptionReader.read(Meters.Kind.HOT_WATER, FROM, TO, meters, List.of(W1, W2), tenancies);
        var result = UtilityCalculation.compute(FROM, TO, List.of(W1, W2), tenancies, List.of(HOT_WATER),
                Map.of(Meters.Kind.HOT_WATER, reading.consumption()));
        var missing = new java.util.ArrayList<>(result.missing());
        missing.addAll(reading.missing());
        return new UtilityCalculation.Result(result.costs(), result.results(), missing, reading.hints());
    }

    private static BigDecimal share(UtilityCalculation.Result r, long tenancyId) {
        return r.results().stream().filter(t -> t.tenancyId() == tenancyId).findFirst().orElseThrow().shares().get(100L);
    }

    @Test
    void hotWaterByConsumptionWithBaseShare() {
        var r = compute(List.of(tenancy(10, 1, "2026-01-01", null), tenancy(20, 2, "2026-01-01", null)),
                List.of(meter(1, 1, false, "2027-01-02", "100", "2027-12-30", "130"),
                        meter(2, 2, false, "2026-12-31", "50", "2028-01-03", "60")));
        // 300,00 base by area 60/40, 700,00 by consumption 30/10 m³.
        assertThat(share(r, 10)).isEqualByComparingTo("705.00");
        assertThat(share(r, 20)).isEqualByComparingTo("295.00");
        assertThat(r.costs().getFirst().ownerShare()).isEqualByComparingTo("0.00");
        assertThat(r.missing()).isEmpty();
        assertThat(r.hints()).isEmpty();
    }

    @Test
    void moveOutReadingGivesTheTenancysOwnConsumption() {
        var r = compute(List.of(tenancy(10, 1, "2026-01-01", null), tenancy(20, 2, "2026-01-01", "2027-06-30")),
                List.of(meter(1, 1, false, "2027-01-01", "100", "2027-12-31", "130"),
                        meter(2, 2, false, "2027-01-01", "50", "2027-06-30", "58", "2027-12-31", "60")));
        // Max used 8 of the 10 m³ of „Whg. 2“; the other 2 m³ are the owner's.
        var usePart = new BigDecimal("700").multiply(new BigDecimal("8")).divide(new BigDecimal("40"));
        var basePart = new BigDecimal("300").multiply(new BigDecimal("40").multiply(new BigDecimal("181")))
                .divide(new BigDecimal("100").multiply(new BigDecimal("365")), 2, java.math.RoundingMode.HALF_UP);
        assertThat(share(r, 20)).isEqualByComparingTo(usePart.add(basePart));
        assertThat(r.hints()).isEmpty();
    }

    @Test
    void withoutMoveOutReadingSplitByDaysWithAHint() {
        var r = compute(List.of(tenancy(10, 1, "2026-01-01", null), tenancy(20, 2, "2026-01-01", "2027-06-30")),
                List.of(meter(1, 1, false, "2027-01-01", "100", "2027-12-31", "130"),
                        meter(2, 2, false, "2027-01-01", "50", "2027-12-31", "60")));
        assertThat(r.hints()).containsExactly("Whg. 2: Verbrauch Warmwasser nach Tagen aufgeteilt");
        assertThat(r.missing()).isEmpty();
    }

    @Test
    void missingReadingAndMissingMeter() {
        var r = compute(List.of(tenancy(10, 1, "2026-01-01", null), tenancy(20, 2, "2026-01-01", null)),
                List.of(meter(1, 1, false, "2027-01-01", "100")));
        assertThat(r.missing()).containsExactly("Whg. 1: Ablesung Warmwasser zum 31.12.2027 fehlt",
                "Whg. 2: kein Zähler Warmwasser");
    }

    @Test
    void replacedMeterCountsWithTheNewOne() {
        var r = compute(List.of(tenancy(10, 1, "2026-01-01", null), tenancy(20, 2, "2026-01-01", null)),
                List.of(meter(1, 1, true, "2027-01-01", "100", "2027-05-31", "110"),
                        meter(3, 1, false, "2027-06-01", "0", "2027-12-31", "20"),
                        meter(2, 2, false, "2027-01-01", "50", "2027-12-31", "60")));
        // „Whg. 1“: 10 m³ on the old and 20 m³ on the new meter.
        assertThat(share(r, 10)).isEqualByComparingTo("705.00");
    }
}
