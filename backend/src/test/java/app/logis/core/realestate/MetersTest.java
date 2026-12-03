package app.logis.core.realestate;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Meters and readings (spec meters). Invented meter numbers. */
class MetersTest extends RealestateTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0};

    private Map<String, Object> meter(Long unitId, String kind, String number, String measure) {
        var body = new HashMap<String, Object>(Map.of("kind", kind, "number", number, "measure", measure));
        body.put("unitId", unitId);
        return body;
    }

    private Long reading(Actor actor, Long meterId, String date, String value) throws Exception {
        return id(postJson("/api/meters/" + meterId + "/readings", Map.of("date", date, "value", value), actor.session())
                .andExpect(status().isCreated()));
    }

    @Test
    void meterReadingsConsumptionAndOrder() throws Exception {
        var anna = actor();
        var ids = twoUnitProperty(anna);
        var meters = "/api/properties/" + ids[0] + "/meters";
        var water = id(postJson(meters, meter(ids[1], "HOT_WATER", "WW-1001", "CUBIC_METRES"), anna.session())
                .andExpect(status().isCreated()));
        reading(anna, water, "2027-01-01", "12.5");
        reading(anna, water, "2027-12-31", "48.25");
        getWith(meters, anna.session())
                .andExpect(jsonPath("$[0].number").value("WW-1001"))
                .andExpect(jsonPath("$[0].readings[0].value").value("48.250"))
                .andExpect(jsonPath("$[0].readings[0].consumption").value("35.750"))
                .andExpect(jsonPath("$[0].readings[1].consumption").doesNotExist());

        // Lower than before, higher than after, a second reading on the same day, negative and too many decimals.
        postJson("/api/meters/" + water + "/readings", Map.of("date", "2027-12-31", "value", "50"), anna.session())
                .andExpect(status().isConflict());
        postJson("/api/meters/" + water + "/readings", Map.of("date", "2028-01-31", "value", "10"), anna.session())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Der Zählerstand passt nicht zu den Ablesungen davor und danach."));
        postJson("/api/meters/" + water + "/readings", Map.of("date", "2027-06-30", "value", "60"), anna.session())
                .andExpect(status().isBadRequest());
        postJson("/api/meters/" + water + "/readings", Map.of("date", "2028-02-01", "value", "-1"), anna.session())
                .andExpect(status().isBadRequest());
        postJson("/api/meters/" + water + "/readings", Map.of("date", "2028-02-01", "value", "60.1234"), anna.session())
                .andExpect(status().isBadRequest());

        // A meter with readings is archived, not deleted; archived meters take no readings.
        mvc.perform(delete("/api/meters/" + water).with(csrf()).session(anna.session())).andExpect(status().isConflict());
        postJson("/api/meters/" + water + "/archive", Map.of(), anna.session()).andExpect(jsonPath("$.archived").value(true));
        postJson("/api/meters/" + water + "/readings", Map.of("date", "2028-02-01", "value", "60"), anna.session())
                .andExpect(status().isConflict());
        var replacement = id(postJson(meters, meter(ids[1], "HOT_WATER", "WW-2002", "CUBIC_METRES"), anna.session()));
        mvc.perform(delete("/api/meters/" + replacement).with(csrf()).session(anna.session()))
                .andExpect(status().isNoContent());
        postJson(meters, meter(ids[1], "HOT_WATER", " ", "CUBIC_METRES"), anna.session()).andExpect(status().isBadRequest());
    }

    @Test
    void viewerOfOneFlatSeesOnlyItsMetersAndPhotos() throws Exception {
        var anna = actor();
        var ids = twoUnitProperty(anna);
        var meters = "/api/properties/" + ids[0] + "/meters";
        var flat1 = id(postJson(meters, meter(ids[1], "HEAT", "H-1", "UNITS"), anna.session()));
        var flat2 = id(postJson(meters, meter(ids[2], "COLD_WATER", "KW-2", "CUBIC_METRES"), anna.session()));
        id(postJson(meters, meter(null, "ELECTRICITY", "AS-1", "KWH"), anna.session()));
        var readingId = reading(anna, flat2, "2027-12-31", "100");
        mvc.perform(multipart("/api/documents").file(new MockMultipartFile("file", "Zaehler.png", "image/png", PNG))
                .param("ownerType", "realestate.reading").param("ownerId", readingId.toString())
                .with(csrf()).session(anna.session())).andExpect(status().isCreated());

        var dieter = actor();
        share(anna, "unit", ids[2], dieter, "VIEWER");
        getWith(meters, dieter.session())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[*].number", contains("KW-2")))
                .andExpect(jsonPath("$[0].canEdit").value(false));
        getWith("/api/documents?ownerType=realestate.reading&ownerId=" + readingId, dieter.session())
                .andExpect(jsonPath("$", hasSize(1)));
        postJson("/api/meters/" + flat2 + "/readings", Map.of("date", "2028-01-31", "value", "120"), dieter.session())
                .andExpect(status().isForbidden());
        postJson("/api/meters/" + flat1 + "/readings", Map.of("date", "2028-01-31", "value", "1"), dieter.session())
                .andExpect(status().isNotFound());
        postJson(meters, meter(null, "ELECTRICITY", "X", "KWH"), dieter.session()).andExpect(status().isNotFound());
        getWith(meters, actor().session()).andExpect(status().isNotFound());

        // Deleting a reading deletes its photo; deleting the property deletes meters, readings and photos.
        var other = reading(anna, flat1, "2027-12-31", "5");
        mvc.perform(multipart("/api/documents").file(new MockMultipartFile("file", "H.png", "image/png", PNG))
                .param("ownerType", "realestate.reading").param("ownerId", other.toString())
                .with(csrf()).session(anna.session())).andExpect(status().isCreated());
        mvc.perform(delete("/api/meter-readings/" + other).with(csrf()).session(anna.session()))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.documents WHERE owner_type = 'realestate.reading' "
                + "AND owner_id = ?", Integer.class, other)).isZero();
        mvc.perform(delete("/api/properties/" + ids[0]).with(csrf()).session(anna.session()))
                .andExpect(status().is2xxSuccessful());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.meters WHERE property_id = ?", Integer.class, ids[0]))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.documents WHERE owner_type = 'realestate.reading' "
                + "AND owner_id = ?", Integer.class, readingId)).isZero();
    }
}
