package app.logis.modules.longtermrental;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Categories and previews of tenancy documents (change tenancy-unit-documents). Invented files. */
class TenancyDocumentCategoriesTest extends LongTermRentalTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0};
    private static final byte[] PDF = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);

    private ResultActions attach(MockHttpSession session, Long tenancyId, String name, byte[] content,
            String category) throws Exception {
        var request = multipart("/api/documents").file(new MockMultipartFile("file", name, "application/octet-stream",
                content)).param("ownerType", "longtermrental.tenancy").param("ownerId", tenancyId.toString());
        if (category != null) {
            request.param("category", category);
        }
        return mvc.perform(request.with(csrf()).session(session));
    }

    @Test
    void uploadWithCategoryChangeItAndDefault() throws Exception {
        var anna = actor();
        var house = rentalHouse(anna);
        var tenancy = tenancy(anna, house[1], LocalDate.of(2027, 1, 1), null);
        attach(anna.session(), tenancy, "Mietvertrag.pdf", PDF, "CONTRACT")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.category").value("CONTRACT"));
        var letter = id(attach(anna.session(), tenancy, "Brief.pdf", PDF, null)
                .andExpect(jsonPath("$.category").value("OTHER")));
        attach(anna.session(), tenancy, "x.pdf", PDF, "PHOTOS").andExpect(status().isBadRequest());

        mvc.perform(patch("/api/documents/" + letter).with(csrf()).session(anna.session())
                        .contentType("application/json").content("{\"category\":\"CORRESPONDENCE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.category").value("CORRESPONDENCE"));
        getWith("/api/documents?ownerType=longtermrental.tenancy&ownerId=" + tenancy, anna.session())
                .andExpect(jsonPath("$[1].category").value("CORRESPONDENCE"));

        // An editor of another unit cannot change it.
        var bert = actor();
        share(anna, "unit", house[2], bert, "EDITOR");
        mvc.perform(patch("/api/documents/" + letter).with(csrf()).session(bert.session())
                .contentType("application/json").content("{\"category\":\"CONTRACT\"}")).andExpect(status().isNotFound());
    }

    @Test
    void imagesAndPdfsInlineOnRequestOtherwiseAttachment() throws Exception {
        var anna = actor();
        var house = rentalHouse(anna);
        var tenancy = tenancy(anna, house[1], LocalDate.of(2027, 1, 1), null);
        var photo = id(attach(anna.session(), tenancy, "Zähler.png", PNG, "HANDOVER"));
        var pdf = id(attach(anna.session(), tenancy, "Vertrag.pdf", PDF, "CONTRACT"));
        mvc.perform(get("/api/documents/" + photo + "?inline=true").session(anna.session()))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline")));
        mvc.perform(get("/api/documents/" + photo).session(anna.session()))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment")));
        // PDFs open in the browser too (change open-files).
        mvc.perform(get("/api/documents/" + pdf + "?inline=true").session(anna.session()))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline")));
    }

    @Test
    void documentsWithoutCategoryCountAsOther() throws Exception {
        var anna = actor();
        var house = rentalHouse(anna);
        var tenancy = tenancy(anna, house[1], LocalDate.of(2027, 1, 1), null);
        var id = id(attach(anna.session(), tenancy, "Alt.pdf", PDF, "CONTRACT"));
        jdbc.update("UPDATE core.documents SET category = NULL WHERE id = ?", id);
        getWith("/api/documents?ownerType=longtermrental.tenancy&ownerId=" + tenancy, anna.session())
                .andExpect(jsonPath("$[0].category").value("OTHER"));
    }
}
