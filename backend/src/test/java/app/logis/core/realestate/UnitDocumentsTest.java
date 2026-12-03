package app.logis.core.realestate;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Documents of a unit (spec properties, „Documents of a unit“). Invented files. */
class UnitDocumentsTest extends RealestateTest {

    private static final byte[] PDF = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);

    private ResultActions attach(MockHttpSession session, Long unitId, String name, String category) throws Exception {
        return mvc.perform(multipart("/api/documents").file(new MockMultipartFile("file", name, "application/pdf", PDF))
                .param("ownerType", "realestate.unit").param("ownerId", unitId.toString()).param("category", category)
                .with(csrf()).session(session));
    }

    private String list(Long unitId) {
        return "/api/documents?ownerType=realestate.unit&ownerId=" + unitId;
    }

    @Test
    void floorPlanViewerAndOtherUsers() throws Exception {
        var anna = actor();
        var ids = twoUnitProperty(anna);
        var unit = ids[2];
        var plan = id(attach(anna.session(), unit, "Grundriss.pdf", "PLANS").andExpect(status().isCreated())
                .andExpect(jsonPath("$.category").value("PLANS")));
        attach(anna.session(), unit, "x.pdf", "CONTRACT").andExpect(status().isBadRequest());

        var dieter = actor();
        share(anna, "unit", unit, dieter, "VIEWER");
        getWith(list(unit), dieter.session()).andExpect(status().isOk()).andExpect(jsonPath("$[0].fileName").value("Grundriss.pdf"));
        mvc.perform(get("/api/documents/" + plan).session(dieter.session())).andExpect(status().isOk());
        attach(dieter.session(), unit, "y.pdf", "PLANS").andExpect(status().isForbidden());
        mvc.perform(delete("/api/documents/" + plan).with(csrf()).session(dieter.session())).andExpect(status().isForbidden());
        // Dieter has no role on the other flat.
        getWith(list(ids[1]), dieter.session()).andExpect(status().isNotFound());

        var bert = actor();
        getWith(list(unit), bert.session()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Dokument nicht gefunden"));
    }

    @Test
    void deletingThePropertyDeletesUnitDocuments() throws Exception {
        var anna = actor();
        var ids = twoUnitProperty(anna);
        attach(anna.session(), ids[1], "Foto.pdf", "PHOTOS").andExpect(status().isCreated());
        mvc.perform(delete("/api/properties/" + ids[0]).with(csrf()).session(anna.session()))
                .andExpect(status().is2xxSuccessful());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM core.documents WHERE owner_type = 'realestate.unit' "
                + "AND owner_id = ?", Integer.class, ids[1])).isZero();
    }
}
