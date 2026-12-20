package app.logis.modules.longtermrental;

import app.logis.core.realestate.CostAllocation;
import app.logis.modules.longtermrental.TenancyStore.ItemKind;
import app.logis.modules.longtermrental.TenancyStore.RentItem;
import app.logis.modules.longtermrental.TenancyStore.RentTerm;
import app.logis.modules.longtermrental.UtilityCalculation.Cost;
import app.logis.modules.longtermrental.UtilityCalculation.Result;
import app.logis.modules.longtermrental.UtilityCalculation.Tenancy;
import app.logis.modules.longtermrental.UtilityCalculation.TenancyResult;
import app.logis.modules.longtermrental.UtilityCalculation.Unit;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Distribution and results of utility statements (spec utility-statements). All values are invented. */
class UtilityCalculationTest {

    private static final LocalDate FROM = LocalDate.of(2027, 1, 1);
    private static final LocalDate TO = LocalDate.of(2027, 12, 31);
    private static final Unit W1 = new Unit(1L, "Whg. 1", true, new BigDecimal("60"));
    private static final Unit W2 = new Unit(2L, "Whg. 2", true, new BigDecimal("40"));

    private static List<RentTerm> advance(String amount) {
        return List.of(new RentTerm(1L, FROM.minusYears(1), List.of(
                new RentItem(ItemKind.COLD_RENT, null, new BigDecimal("650.00")),
                new RentItem(ItemKind.UTILITIES_ADVANCE, null, new BigDecimal(amount)))));
    }

    private static Tenancy tenancy(long id, long unitId, String start, String end, Integer occupants) {
        return new Tenancy(id, unitId, LocalDate.parse(start), end == null ? null : LocalDate.parse(end), occupants,
                advance("150.00"), "Whg. " + unitId + ", Erika Musterfrau");
    }

    private static Cost cost(long id, String amount, CostAllocation allocation, Long unitId) {
        return new Cost(id, LocalDate.of(2027, 6, 1), "Grundsteuer", new BigDecimal(amount), allocation, unitId);
    }

    private static TenancyResult of(Result r, long tenancyId) {
        return r.results().stream().filter(t -> t.tenancyId() == tenancyId).findFirst().orElseThrow();
    }

    private static BigDecimal share(Result r, long tenancyId, long costId) {
        return of(r, tenancyId).shares().getOrDefault(costId, BigDecimal.ZERO);
    }

    @Test
    void byAreaOverAFullYear() {
        var r = UtilityCalculation.compute(FROM, TO, List.of(W1, W2),
                List.of(tenancy(10, 1, "2026-01-01", null, 2), tenancy(20, 2, "2026-05-01", null, 1)),
                List.of(cost(100, "1000.00", CostAllocation.AREA, null)));
        assertThat(share(r, 10, 100)).isEqualByComparingTo("600.00");
        assertThat(share(r, 20, 100)).isEqualByComparingTo("400.00");
        assertThat(r.costs().getFirst().ownerShare()).isEqualByComparingTo("0.00");
        assertThat(r.missing()).isEmpty();
    }

    @Test
    void changeOfTenantLeavesTheVacancyToTheOwner() {
        var r = UtilityCalculation.compute(FROM, TO, List.of(W1, W2),
                List.of(tenancy(10, 1, "2026-01-01", null, 2), tenancy(20, 2, "2025-01-01", "2027-06-30", 1)),
                List.of(cost(100, "1000.00", CostAllocation.AREA, null)));
        assertThat(of(r, 20).days()).isEqualTo(181);
        // 1.000,00 × 40 m² × 181 days / (100 m² × 365 days)
        assertThat(share(r, 20, 100)).isEqualByComparingTo("198.36");
        assertThat(r.costs().getFirst().ownerShare()).isEqualByComparingTo("201.64");
    }

    @Test
    void directCostOnlyToTheTenantsOfTheUnit() {
        var r = UtilityCalculation.compute(FROM, TO, List.of(W1, W2),
                List.of(tenancy(10, 1, "2026-01-01", null, 2), tenancy(20, 2, "2026-01-01", null, 1)),
                List.of(cost(100, "720.00", CostAllocation.DIRECT, 2L)));
        assertThat(share(r, 20, 100)).isEqualByComparingTo("720.00");
        assertThat(share(r, 10, 100)).isEqualByComparingTo("0");
        assertThat(of(r, 10).share()).isEqualByComparingTo("0.00");
    }

    @Test
    void byOccupantsWithVacancyAsOnePerson() {
        var r = UtilityCalculation.compute(FROM, TO, List.of(W1, W2),
                List.of(tenancy(10, 1, "2026-01-01", null, 3), tenancy(20, 2, "2026-01-01", null, 1)),
                List.of(cost(100, "400.00", CostAllocation.OCCUPANTS, null)));
        assertThat(share(r, 10, 100)).isEqualByComparingTo("300.00");
        assertThat(share(r, 20, 100)).isEqualByComparingTo("100.00");

        var vacant = UtilityCalculation.compute(FROM, TO, List.of(W1, W2),
                List.of(tenancy(10, 1, "2026-01-01", null, 3)), List.of(cost(100, "400.00", CostAllocation.OCCUPANTS, null)));
        // 3 persons × 365 days against 1 × 365 vacant days.
        assertThat(share(vacant, 10, 100)).isEqualByComparingTo("300.00");
        assertThat(vacant.costs().getFirst().ownerShare()).isEqualByComparingTo("100.00");
    }

    @Test
    void perUnitIncludesUnitsNotLetLongTermAsTheOwnersShare() {
        var holiday = new Unit(3L, "Fewo", false, new BigDecimal("50"));
        var r = UtilityCalculation.compute(FROM, TO, List.of(W1, W2, holiday),
                List.of(tenancy(10, 1, "2026-01-01", null, 2), tenancy(20, 2, "2026-01-01", null, 1)),
                List.of(cost(100, "300.00", CostAllocation.UNITS, null)));
        assertThat(share(r, 10, 100)).isEqualByComparingTo("100.00");
        assertThat(share(r, 20, 100)).isEqualByComparingTo("100.00");
        assertThat(r.costs().getFirst().ownerShare()).isEqualByComparingTo("100.00");
    }

    @Test
    void byOccupantsUnitsNotLetLongTermWeighLikeOnePerson() {
        var holiday = new Unit(3L, "Fewo", false, new BigDecimal("50"));
        var r = UtilityCalculation.compute(FROM, TO, List.of(W1, W2, holiday),
                List.of(tenancy(10, 1, "2026-01-01", null, 2), tenancy(20, 2, "2026-01-01", null, 1)),
                List.of(cost(100, "300.00", CostAllocation.OCCUPANTS, null)));
        assertThat(share(r, 10, 100)).isEqualByComparingTo("150.00");
        assertThat(share(r, 20, 100)).isEqualByComparingTo("75.00");
        assertThat(r.costs().getFirst().ownerShare()).isEqualByComparingTo("75.00");
    }

    @Test
    void roundingRemainderStaysWithTheOwner() {
        var w3 = new Unit(3L, "Whg. 3", true, new BigDecimal("50"));
        var r = UtilityCalculation.compute(FROM, TO, List.of(W1, W2, w3),
                List.of(tenancy(10, 1, "2026-01-01", null, 1), tenancy(20, 2, "2026-01-01", null, 1),
                        tenancy(30, 3, "2026-01-01", null, 1)),
                List.of(cost(100, "100.00", CostAllocation.UNITS, null)));
        assertThat(r.results()).allSatisfy(t -> assertThat(t.share()).isEqualByComparingTo("33.33"));
        assertThat(r.costs().getFirst().ownerShare()).isEqualByComparingTo("0.01");
    }

    @Test
    void additionalPaymentAndCredit() {
        var nachzahlung = UtilityCalculation.compute(FROM, TO, List.of(W1),
                List.of(tenancy(10, 1, "2026-01-01", null, 2)), List.of(cost(100, "1950.00", CostAllocation.DIRECT, 1L)));
        assertThat(of(nachzahlung, 10).advances()).isEqualByComparingTo("1800.00");
        assertThat(of(nachzahlung, 10).result()).isEqualByComparingTo("150.00");

        var guthaben = UtilityCalculation.compute(FROM, TO, List.of(W1),
                List.of(tenancy(10, 1, "2026-01-01", null, 2)), List.of(cost(100, "1700.00", CostAllocation.DIRECT, 1L)));
        assertThat(of(guthaben, 10).result()).isEqualByComparingTo("-100.00");
    }

    @Test
    void advancesProratedLikeTheRent() {
        var t = tenancy(10, 1, "2027-03-15", null, 1);
        // March: 150,00 × 17 / 31 = 82,26; April to December: 9 × 150,00.
        assertThat(UtilityCalculation.advances(t, FROM, TO)).isEqualByComparingTo("1432.26");
    }

    @Test
    void missingAreaAndOccupants() {
        var noArea = new Unit(2L, "Whg. 2", true, null);
        var r = UtilityCalculation.compute(FROM, TO, List.of(W1, noArea),
                List.of(tenancy(10, 1, "2026-01-01", null, null), tenancy(20, 2, "2026-01-01", null, 1)),
                List.of(cost(100, "1000.00", CostAllocation.AREA, null),
                        cost(101, "200.00", CostAllocation.OCCUPANTS, null)));
        assertThat(r.missing()).containsExactly("Whg. 2: Wohnfläche fehlt", "Whg. 1, Erika Musterfrau: Personenzahl fehlt");
    }

    @Test
    void periodLabel() {
        assertThat(UtilityCalculation.periodLabel(FROM, TO)).isEqualTo("2027");
        assertThat(UtilityCalculation.periodLabel(FROM, LocalDate.of(2027, 6, 30))).isEqualTo("01.01.2027 – 30.06.2027");
    }
}
