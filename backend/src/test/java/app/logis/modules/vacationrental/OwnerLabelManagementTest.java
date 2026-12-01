package app.logis.modules.vacationrental;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Renaming, merging and deleting owner-use labels (spec bookings, „Manage owner-use labels“). Invented values. */
class OwnerLabelManagementTest extends VacationRentalTest {

    private Long ownerUse(Actor actor, Long unitId, String arrival, String departure, List<String> labels)
            throws Exception {
        var body = new HashMap<String, Object>(Map.of("unitId", unitId, "arrival", arrival, "departure", departure,
                "kind", "OWNER", "labels", labels));
        return id(book(actor, body).andExpect(status().isCreated()));
    }

    private String manage(Long unitId) {
        return "/api/vacationrental/units/" + unitId + "/owner-labels/manage";
    }

    private Long labelId(Actor actor, Long unitId, String name) throws Exception {
        List<Number> ids = JsonPath.read(getWith(manage(unitId), actor.session()).andReturn().getResponse()
                .getContentAsString(), "$.labels[?(@.name == '" + name + "')].id");
        return ids.getFirst().longValue();
    }

    @Test
    void renameMergeAndDelete() throws Exception {
        var anna = actor();
        var property = singleUnitProperty(anna, "Haus Waldeck");
        var unit = unitIds(property).getFirst();
        var both = ownerUse(anna, unit, "2027-06-09", "2027-06-14", List.of("Familie A.", "Gäste B"));
        ownerUse(anna, unit, "2027-07-01", "2027-07-04", List.of("Familie A."));
        ownerUse(anna, unit, "2027-08-01", "2027-08-03", List.of("Gäste B"));
        var test = ownerUse(anna, unit, "2027-09-01", "2027-09-02", List.of("Test"));

        getWith(manage(unit), anna.session())
                .andExpect(jsonPath("$.canEdit").value(true))
                .andExpect(jsonPath("$.labels[*].name", contains("Familie A.", "Gäste B", "Test")))
                .andExpect(jsonPath("$.labels[0].ownerUses").value(2))
                .andExpect(jsonPath("$.labels[0].nights").value(8));

        putJson(manage(unit) + "/" + labelId(anna, unit, "Familie A."), Map.of("name", " Familie A "), anna.session())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.labels[0].name").value("Familie A"));
        getWith("/api/vacationrental/bookings/" + both, anna.session())
                .andExpect(jsonPath("$.labels", contains("Familie A", "Gäste B")));

        putJson(manage(unit) + "/" + labelId(anna, unit, "Gäste B"), Map.of("name", "familie a"), anna.session())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Dieses Label gibt es schon. Bitte zusammenführen."));

        // „Gäste B“ into „Familie A“: the owner use with both keeps „Familie A“ once.
        postJson(manage(unit) + "/" + labelId(anna, unit, "Gäste B") + "/merge",
                Map.of("targetId", labelId(anna, unit, "Familie A")), anna.session())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.labels[*].name", contains("Familie A", "Test")))
                .andExpect(jsonPath("$.labels[0].ownerUses").value(3));
        getWith("/api/vacationrental/bookings/" + both, anna.session())
                .andExpect(jsonPath("$.labels", contains("Familie A")));

        mvc.perform(delete(manage(unit) + "/" + labelId(anna, unit, "Test")).with(csrf()).session(anna.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.labels", hasSize(1)));
        getWith("/api/vacationrental/bookings/" + test, anna.session())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.labels", empty()));
    }

    @Test
    void viewersAndOtherUnits() throws Exception {
        var anna = actor();
        var property = singleUnitProperty(anna, "Haus Waldeck");
        var unit = unitIds(property).getFirst();
        var other = unitIds(singleUnitProperty(anna, "Strandhaus")).getFirst();
        ownerUse(anna, unit, "2027-06-09", "2027-06-14", List.of("Familie A"));
        ownerUse(anna, other, "2027-06-09", "2027-06-14", List.of("Familie B"));
        var label = labelId(anna, unit, "Familie A");

        var dieter = actor();
        share(anna, "property", property, dieter, "VIEWER");
        getWith(manage(unit), dieter.session())
                .andExpect(jsonPath("$.canEdit").value(false))
                .andExpect(jsonPath("$.labels", hasSize(1)));
        putJson(manage(unit) + "/" + label, Map.of("name", "X"), dieter.session()).andExpect(status().isForbidden());

        // A label of another unit does not exist under this one, also not as a merge target.
        putJson(manage(other) + "/" + label, Map.of("name", "X"), anna.session()).andExpect(status().isNotFound());
        postJson(manage(unit) + "/" + label + "/merge", Map.of("targetId", labelId(anna, other, "Familie B")),
                anna.session()).andExpect(status().isBadRequest());
        getWith(manage(unit), actor().session()).andExpect(status().isNotFound());
    }
}
