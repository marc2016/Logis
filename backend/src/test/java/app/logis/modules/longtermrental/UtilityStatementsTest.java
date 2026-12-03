package app.logis.modules.longtermrental;

import app.logis.core.realestate.AllocableCosts;
import app.logis.core.realestate.CostAllocation;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Utility statements (spec utility-statements and rent-payments). All values are invented. */
class UtilityStatementsTest extends LongTermRentalTest {

    private static final String STATEMENTS = "/api/longtermrental/utility-statements";

    @Autowired
    private AllocableCosts allocable;

    private Actor anna;
    private long[] house;
    private Long erika;
    private Long max;
    private Long taxId;

    /** Wednesday, 15 March 2028. Erika rents „Whg. 1“ (60 m²) all year, Max „Whg. 2“ (40 m²) until 30.06.2027. */
    @BeforeEach
    void setUp() throws Exception {
        clock.set(Instant.parse("2028-03-15T10:00:00Z"));
        anna = actor();
        house = rentalHouse(anna);
        area(house[1], "Whg. 1", "60");
        area(house[2], "Whg. 2", "40");
        var first = body(house[1], LocalDate.of(2027, 1, 1), null, "650.00");
        first.put("occupants", 2);
        erika = id(postJson(TENANCIES, first, anna.session()).andExpect(status().isCreated()));
        var second = body(house[2], LocalDate.of(2027, 1, 1), LocalDate.of(2027, 6, 30), "500.00");
        second.put("tenants", java.util.List.of(tenant("Max Mustermann")));
        max = id(postJson(TENANCIES, second, anna.session()).andExpect(status().isCreated()));
        taxId = cost("2027-06-01", "1000.00", null, "AREA", "Stadtkasse");
        cost("2027-03-01", "720.00", house[2], "DIRECT", "Heizöl Beispiel");
        cost("2027-04-01", "99.00", null, "NONE", "Bank");
        cost("2026-12-31", "500.00", null, "AREA", "Stadtkasse");
    }

    private void area(long unitId, String name, String area) throws Exception {
        var body = new HashMap<String, Object>(Map.of("name", name, "usage", "LONG_TERM_RENTAL"));
        if (area != null) {
            body.put("livingArea", area);
        }
        putJson("/api/units/" + unitId, body, anna.session()).andExpect(status().isOk());
    }

    private Long cost(String date, String amount, Long unitId, String allocation, String counterparty) throws Exception {
        var body = new HashMap<String, Object>();
        body.put("date", date);
        body.put("amount", amount);
        body.put("unitId", unitId);
        body.put("allocation", allocation);
        body.put("counterparty", counterparty);
        return id(postJson("/api/properties/" + house[0] + "/costs", body, anna.session())
                .andExpect(status().isCreated()));
    }

    private ResultActions start(Actor actor, Map<String, Object> body) throws Exception {
        return postJson(STATEMENTS, body, actor.session());
    }

    private Long started() throws Exception {
        return id(start(anna, Map.of("propertyId", house[0])).andExpect(status().isCreated()));
    }

    private int index(String json, Long tenancyId) {
        java.util.List<Number> ids = com.jayway.jsonpath.JsonPath.read(json, "$.results[*].tenancyId");
        return ids.stream().map(Number::longValue).toList().indexOf(tenancyId);
    }

    @Test
    void allocableCostsOfThePeriod() {
        var costs = allocable.of(house[0], LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31));
        assertThat(costs).extracting(AllocableCosts.Cost::allocation)
                .containsExactly(CostAllocation.DIRECT, CostAllocation.AREA);
        assertThat(costs.getFirst().unitId()).isEqualTo(house[2]);
        assertThat(costs.getLast().label()).isEqualTo("Stadtkasse");
    }

    @Test
    void draftForThePreviousYear() throws Exception {
        var json = start(anna, Map.of("propertyId", house[0]))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.periodFrom").value("2027-01-01"))
                .andExpect(jsonPath("$.periodTo").value("2027-12-31"))
                .andExpect(jsonPath("$.periodLabel").value("2027"))
                .andExpect(jsonPath("$.state").value("DRAFT"))
                .andExpect(jsonPath("$.canEdit").value(true))
                .andExpect(jsonPath("$.costs", hasSize(2)))
                .andExpect(jsonPath("$.results", hasSize(2)))
                .andExpect(jsonPath("$.missing", hasSize(0)))
                .andReturn().getResponse().getContentAsString();
        var e = "$.results[" + index(json, erika) + "]";
        var m = "$.results[" + index(json, max) + "]";
        getWith(STATEMENTS + "/" + id(json), anna.session())
                .andExpect(jsonPath(e + ".share").value("600.00"))
                .andExpect(jsonPath(e + ".advances").value("1800.00"))
                .andExpect(jsonPath(e + ".result").value("-1200.00"))
                .andExpect(jsonPath(e + ".tenants[0]").value("Erika Musterfrau"))
                .andExpect(jsonPath(m + ".days").value(181))
                // 1.000,00 × 40 × 181 / (100 × 365) + 720,00 × 181 / 365
                .andExpect(jsonPath(m + ".share").value("555.40"))
                .andExpect(jsonPath(m + ".shares." + taxId).value("198.36"))
                .andExpect(jsonPath(m + ".advances").value("900.00"));
    }

    private static Long id(String json) {
        return ((Number) com.jayway.jsonpath.JsonPath.read(json, "$.id")).longValue();
    }

    @Test
    void missingAreaBlocksSettling() throws Exception {
        area(house[2], "Whg. 2", null);
        var id = started();
        getWith(STATEMENTS + "/" + id, anna.session())
                .andExpect(jsonPath("$.missing", hasItem("Whg. 2: Wohnfläche fehlt")));
        postJson(STATEMENTS + "/" + id + "/settle", Map.of(), anna.session()).andExpect(status().isConflict());
    }

    @Test
    void settleFreezesCreatesPdfsAndEntersTheRentAccount() throws Exception {
        var id = started();
        postJson(STATEMENTS + "/" + id + "/settle", Map.of(), anna.session())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("SETTLED"))
                .andExpect(jsonPath("$.settledOn").value("2028-03-15"))
                .andExpect(jsonPath("$.results[0].documentId", notNullValue()));
        assertThat(jdbc.queryForList("SELECT file_name FROM core.documents WHERE owner_type = 'longtermrental.tenancy' "
                + "AND owner_id = ?", String.class, erika)).containsExactly("Nebenkostenabrechnung 2027.pdf");
        assertThat(jdbc.queryForList("SELECT category FROM core.documents WHERE owner_type = 'longtermrental.tenancy' "
                + "AND owner_id = ?", String.class, erika)).containsExactly("UTILITY_STATEMENT");

        // A cost changed afterwards does not change the settled statement.
        putJson("/api/costs/" + taxId, Map.of("date", "2027-06-01", "amount", "2000.00",
                "counterparty", "Stadtkasse", "allocation", "AREA", "version", 0), anna.session())
                .andExpect(status().isOk());
        var json = getWith(STATEMENTS + "/" + id, anna.session()).andReturn().getResponse().getContentAsString();
        getWith(STATEMENTS + "/" + id, anna.session())
                .andExpect(jsonPath("$.results[" + index(json, erika) + "].share").value("600.00"));

        // Credit of 1.200,00 against 15 months of 800,00 rent.
        getWith(TENANCIES + "/" + erika + "/rent-account", anna.session())
                .andExpect(jsonPath("$.entries[0].label").value("Nebenkosten 2027"))
                .andExpect(jsonPath("$.entries[0].amount").value("-1200.00"))
                .andExpect(jsonPath("$.entries[0].date").value("2028-03-15"))
                .andExpect(jsonPath("$.arrears").value("10800.00"));

        deleteWith(TENANCIES + "/" + max, anna.session()).andExpect(status().isConflict());
        deleteWith(STATEMENTS + "/" + id, anna.session()).andExpect(status().isConflict());

        postJson(STATEMENTS + "/" + id + "/cancel", Map.of(), anna.session())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("DRAFT"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.documents WHERE owner_type = 'longtermrental.tenancy' "
                + "AND owner_id = ?", Integer.class, erika)).isZero();
        getWith(TENANCIES + "/" + erika + "/rent-account", anna.session())
                .andExpect(jsonPath("$.entries", hasSize(0)))
                .andExpect(jsonPath("$.arrears").value("12000.00"));
        deleteWith(STATEMENTS + "/" + id, anna.session()).andExpect(status().isNoContent());
    }

    @Test
    void pdfListsTenantPeriodCostsAndResult() throws Exception {
        var id = started();
        postJson(STATEMENTS + "/" + id + "/settle", Map.of(), anna.session()).andExpect(status().isOk());
        var pdf = jdbc.queryForObject("SELECT content FROM core.documents WHERE owner_type = 'longtermrental.tenancy' "
                + "AND owner_id = ?", byte[].class, erika);
        try (var doc = Loader.loadPDF(pdf)) {
            var text = new PDFTextStripper().getText(doc);
            assertThat(text).contains("Nebenkostenabrechnung 2027", "Erika Musterfrau", "Whg. 1",
                    "01.01.2027 – 31.12.2027", "Stadtkasse", "1.000,00 €", "600,00 €", "nach Wohnfläche",
                    "1.800,00 €", "Guthaben", "1.200,00 €", "Einwendungen");
            assertThat(text).doesNotContain("Max Mustermann");
        }
    }

    @Test
    void overlappingPeriodAndInvalidPeriods() throws Exception {
        started();
        start(anna, Map.of("propertyId", house[0], "periodFrom", "2027-07-01", "periodTo", "2028-06-30"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Für diesen Zeitraum gibt es bereits eine Nebenkostenabrechnung"));
        start(anna, Map.of("propertyId", house[0], "periodFrom", "2029-01-01", "periodTo", "2030-06-30"))
                .andExpect(status().isBadRequest());
        start(anna, Map.of("propertyId", house[0], "periodFrom", "2029-02-01", "periodTo", "2029-01-01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void viewerOfOneUnitSeesOnlyItsTenancy() throws Exception {
        var id = started();
        var carla = actor();
        share(anna, "unit", house[2], carla, "EDITOR");
        getWith(STATEMENTS + "/" + id, carla.session())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canEdit").value(false))
                .andExpect(jsonPath("$.costs", hasSize(2)))
                .andExpect(jsonPath("$.results", hasSize(1)))
                .andExpect(jsonPath("$.results[0].tenants[0]").value("Max Mustermann"));
        getWith(STATEMENTS, carla.session()).andExpect(jsonPath("$", hasSize(1)));
        postJson(STATEMENTS + "/" + id + "/settle", Map.of(), carla.session()).andExpect(status().isForbidden());
        start(carla, Map.of("propertyId", house[0], "periodFrom", "2026-01-01", "periodTo", "2026-12-31"))
                .andExpect(status().isForbidden());
        getWith(STATEMENTS + "/properties", carla.session()).andExpect(jsonPath("$", hasSize(0)));

        var bert = actor();
        getWith(STATEMENTS + "/" + id, bert.session()).andExpect(status().isNotFound());
        getWith(STATEMENTS, bert.session()).andExpect(jsonPath("$", hasSize(0)));
        getWith(STATEMENTS + "/properties", anna.session()).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void hotWaterByConsumptionInDraftSettlementAndPdf() throws Exception {
        var body = new HashMap<String, Object>(Map.of("date", "2027-12-01", "amount", "1000.00", "counterparty",
                "Warmwasser Beispiel", "allocation", "CONSUMPTION", "meterKind", "HOT_WATER", "baseShare", 30));
        var water = id(postJson("/api/properties/" + house[0] + "/costs", body, anna.session())
                .andExpect(status().isCreated()).andExpect(jsonPath("$.baseShare").value(30)));
        var meters = "/api/properties/" + house[0] + "/meters";
        var w1 = id(postJson(meters, Map.of("unitId", house[1], "kind", "HOT_WATER", "number", "WW-1", "measure",
                "CUBIC_METRES"), anna.session()).andExpect(status().isCreated()));
        var w2 = id(postJson(meters, Map.of("unitId", house[2], "kind", "HOT_WATER", "number", "WW-2", "measure",
                "CUBIC_METRES"), anna.session()).andExpect(status().isCreated()));
        for (var r : new String[][] {{"2027-01-01", "100"}, {"2027-12-31", "130"}}) {
            postJson("/api/meters/" + w1 + "/readings", Map.of("date", r[0], "value", r[1]), anna.session())
                    .andExpect(status().isCreated());
        }
        var id = started();
        // Max moved out on 30.06.2027 without a reading that day: no missing data, but a hint.
        postJson("/api/meters/" + w2 + "/readings", Map.of("date", "2027-01-01", "value", "50"), anna.session());
        postJson("/api/meters/" + w2 + "/readings", Map.of("date", "2027-12-31", "value", "60"), anna.session());
        getWith(STATEMENTS + "/" + id, anna.session())
                .andExpect(jsonPath("$.missing", hasSize(0)))
                .andExpect(jsonPath("$.hints[0]").value("Whg. 2: Verbrauch Warmwasser nach Tagen aufgeteilt"));

        // With the move-out reading Max bears his own 8 m³: 300,00 × 40 × 181 / 36.500 = 59,51 plus 700,00 × 8 / 40.
        postJson("/api/meters/" + w2 + "/readings", Map.of("date", "2027-06-30", "value", "58"), anna.session())
                .andExpect(status().isCreated());
        var json = getWith(STATEMENTS + "/" + id, anna.session())
                .andExpect(jsonPath("$.hints", hasSize(0)))
                .andReturn().getResponse().getContentAsString();
        getWith(STATEMENTS + "/" + id, anna.session())
                .andExpect(jsonPath("$.results[" + index(json, erika) + "].shares." + water).value("705.00"))
                .andExpect(jsonPath("$.results[" + index(json, max) + "].shares." + water).value("199.51"))
                .andExpect(jsonPath("$.costs[?(@.costId == " + water + ")].meterKind").value(hasItem("HOT_WATER")));

        postJson(STATEMENTS + "/" + id + "/settle", Map.of(), anna.session()).andExpect(status().isOk());
        var pdf = jdbc.queryForObject("SELECT content FROM core.documents WHERE owner_type = 'longtermrental.tenancy' "
                + "AND owner_id = ?", byte[].class, erika);
        try (var doc = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(doc)).contains("Verbrauch Warmwasser",
                    "Warmwasser Beispiel: 30 % nach Wohnfläche, 70 % nach Verbrauch", "705,00 €");
        }
        getWith(STATEMENTS + "/" + id, anna.session())
                .andExpect(jsonPath("$.costs[?(@.costId == " + water + ")].baseShare").value(hasItem(30)));
    }

    @Test
    void missingHotWaterMeterBlocksSettling() throws Exception {
        var body = new HashMap<String, Object>(Map.of("date", "2027-12-01", "amount", "1000.00", "counterparty",
                "Warmwasser Beispiel", "allocation", "CONSUMPTION", "meterKind", "HOT_WATER", "baseShare", 30));
        postJson("/api/properties/" + house[0] + "/costs", body, anna.session()).andExpect(status().isCreated());
        var id = started();
        getWith(STATEMENTS + "/" + id, anna.session())
                .andExpect(jsonPath("$.missing", hasItem("Whg. 1: kein Zähler Warmwasser")));
        postJson(STATEMENTS + "/" + id + "/settle", Map.of(), anna.session()).andExpect(status().isConflict());
        body.put("baseShare", 20);
        postJson("/api/properties/" + house[0] + "/costs", body, anna.session())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Bei Heizung und Warmwasser liegt der Grundanteil zwischen 30 und 50 %."));
    }
}
