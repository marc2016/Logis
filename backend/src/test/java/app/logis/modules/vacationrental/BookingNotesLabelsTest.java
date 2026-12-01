package app.logis.modules.vacationrental;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Notes on bookings and labels of owner uses (change booking-notes-labels). All values are invented. */
class BookingNotesLabelsTest extends VacationRentalTest {

    private Map<String, Object> ownerUse(Long unitId, String arrival, String departure, List<String> labels) {
        var body = new HashMap<String, Object>(Map.of("unitId", unitId, "arrival", arrival, "departure", departure,
                "kind", "OWNER"));
        body.put("labels", labels);
        return body;
    }

    private String labelsOf(Long unitId) {
        return "/api/vacationrental/units/" + unitId + "/owner-labels";
    }

    @Test
    void noteOnAGuestBookingVisibleToViewersAndKeptWhenOmitted() throws Exception {
        var anna = actor();
        var property = singleUnitProperty(anna, "Haus Waldeck");
        var unit = unitIds(property).getFirst();
        var body = stay(unit, "2027-03-05", "2027-03-12");
        body.put("note", "  Anreise erst gegen 20 Uhr, Hund dabei ");
        var id = id(book(anna, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.note").value("Anreise erst gegen 20 Uhr, Hund dabei"))
                .andExpect(jsonPath("$.labels", empty())));

        var dieter = actor();
        share(anna, "property", property, dieter, "VIEWER");
        getWith("/api/vacationrental/bookings/" + id, dieter.session())
                .andExpect(jsonPath("$.note").value("Anreise erst gegen 20 Uhr, Hund dabei"));

        // A request without the note leaves it as it is; an empty note clears it.
        var change = stay(unit, "2027-03-05", "2027-03-13");
        change.put("version", 0);
        putJson("/api/vacationrental/bookings/" + id, change, anna.session())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.note").value("Anreise erst gegen 20 Uhr, Hund dabei"));
        change.put("version", 1);
        change.put("note", "");
        putJson("/api/vacationrental/bookings/" + id, change, anna.session())
                .andExpect(jsonPath("$.note").doesNotExist());

        change.put("version", 2);
        change.put("note", "x".repeat(2001));
        putJson("/api/vacationrental/bookings/" + id, change, anna.session())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Die Notiz darf höchstens 2000 Zeichen lang sein."));
    }

    @Test
    void labelsAreReusedPerUnitAndRemovedWhenUnused() throws Exception {
        var anna = actor();
        var unit = unitIds(singleUnitProperty(anna, "Haus Waldeck")).getFirst();
        var other = unitIds(singleUnitProperty(anna, "Whg. 1")).getFirst();
        var first = id(book(anna, ownerUse(unit, "2027-06-09", "2027-06-14", List.of("Familie A", "Freunde B")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.labels", contains("Familie A", "Freunde B"))));
        getWith(labelsOf(unit), anna.session()).andExpect(jsonPath("$", contains("Familie A", "Freunde B")));
        getWith(labelsOf(other), anna.session()).andExpect(jsonPath("$", empty()));

        // Another spelling selects the existing label.
        book(anna, ownerUse(unit, "2027-07-01", "2027-07-04", List.of(" familie a ", "Familie A")))
                .andExpect(jsonPath("$.labels", contains("Familie A")));
        getWith(labelsOf(unit), anna.session()).andExpect(jsonPath("$", contains("Familie A", "Freunde B")));

        // Dropping „Freunde B“ from its only owner use removes it from the offer.
        var change = ownerUse(unit, "2027-06-09", "2027-06-14", List.of("Familie A"));
        change.put("version", 0);
        putJson("/api/vacationrental/bookings/" + first, change, anna.session())
                .andExpect(jsonPath("$.labels", contains("Familie A")));
        getWith(labelsOf(unit), anna.session()).andExpect(jsonPath("$", contains("Familie A")));

        // Moved to another unit, the owner use takes its labels there.
        var move = ownerUse(other, "2027-06-09", "2027-06-14", null);
        move.put("version", ((Number) JsonPath.read(getWith("/api/vacationrental/bookings/" + first, anna.session())
                .andReturn().getResponse().getContentAsString(), "$.version")).longValue());
        putJson("/api/vacationrental/bookings/" + first, move, anna.session())
                .andExpect(jsonPath("$.labels", contains("Familie A")));
        getWith(labelsOf(other), anna.session()).andExpect(jsonPath("$", contains("Familie A")));

        mvc.perform(delete("/api/vacationrental/bookings/" + first).with(csrf()).session(anna.session()))
                .andExpect(status().isNoContent());
        getWith(labelsOf(other), anna.session()).andExpect(jsonPath("$", empty()));

        getWith(labelsOf(unit), actor().session()).andExpect(status().isNotFound());
    }

    @Test
    void guestBookingsHaveNoLabels() throws Exception {
        var anna = actor();
        var unit = unitIds(singleUnitProperty(anna, "Haus Waldeck")).getFirst();
        var body = stay(unit, "2027-03-05", "2027-03-12");
        body.put("labels", List.of("Familie A"));
        book(anna, body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Nur eine Eigenbelegung kann Labels haben."));
        book(anna, ownerUse(unit, "2027-06-09", "2027-06-14", List.of("x".repeat(65))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void appliedProposalKeepsTheNote() throws Exception {
        var anna = actor();
        var unit = unitIds(singleUnitProperty(anna, "Haus Waldeck")).getFirst();
        var body = stay(unit, "2026-11-06", "2026-11-08");
        body.put("note", "Schlüssel beim Nachbarn");
        var id = id(book(anna, body).andExpect(status().isCreated()));
        jdbc.update("UPDATE vacationrental.bookings SET review_state = 'CHANGE', proposal = ?::jsonb WHERE id = ?",
                "{\"type\":\"CHANGE\",\"departure\":\"2026-11-09\"}", id);
        postJson("/api/vacationrental/bookings/" + id + "/proposal/apply", Map.of(), anna.session())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departure").value("2026-11-09"))
                .andExpect(jsonPath("$.note").value("Schlüssel beim Nachbarn"));
    }

    @Test
    void feedTitlesOwnerUsesWithLabelsAndNeverShowsNotes() throws Exception {
        var anna = actor();
        var unit = unitIds(singleUnitProperty(anna, "Haus Waldeck")).getFirst();
        var arrival = java.time.LocalDate.now().plusDays(10);
        var body = ownerUse(unit, arrival.toString(), arrival.plusDays(5).toString(), List.of("Familie A", "Freunde B"));
        body.put("note", "Heizung prüfen");
        book(anna, body).andExpect(status().isCreated());
        var link = JsonPath.read(postJson("/api/vacationrental/calendar-links", Map.of("unitId", unit,
                "name", "Reinigung", "withGuests", false), anna.session())
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.path").toString();
        var feed = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(link))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(feed)
                .contains("SUMMARY:Eigenbelegung · Familie A\\, Freunde B")
                .doesNotContain("Heizung");
    }

    @Test
    void overviewCountsOwnerNightsPerLabel() throws Exception {
        var anna = actor();
        var unit = unitIds(singleUnitProperty(anna, "Haus Waldeck")).getFirst();
        book(anna, ownerUse(unit, "2027-06-09", "2027-06-14", List.of("Familie A", "Freunde B")));   // 5 nights
        book(anna, ownerUse(unit, "2027-08-01", "2027-08-04", List.of("Familie A")));                 // 3 nights
        book(anna, ownerUse(unit, "2027-12-30", "2028-01-02", List.of()));                             // 2 in 2027
        getWith("/api/vacationrental/occupancy/overview?unitId=" + unit + "&year=2027", anna.session())
                .andExpect(jsonPath("$.ownerLabels[0].label").value("Familie A"))
                .andExpect(jsonPath("$.ownerLabels[0].nights").value(8))
                .andExpect(jsonPath("$.ownerLabels[1].label").value("Freunde B"))
                .andExpect(jsonPath("$.ownerLabels[1].nights").value(5))
                .andExpect(jsonPath("$.ownerLabels[2].label").doesNotExist())
                .andExpect(jsonPath("$.ownerLabels[2].nights").value(2));
    }
}
