package preview;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest(classes = F1Preview.class)
class F1RenderTest {
    private MockMvc mvc;

    @BeforeEach
    void setup(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "frontend/workspace", "accounts/register", "accounts/verification-result", "accounts/login", "accounts/profile",
        "organizations/details", "organizations/form", "organizations/member-verification", "offers/list",
        "offers/form", "offers/details", "documents/list", "applications/list", "applications/submit",
        "organizations/succession", "notifications/list", "notifications/details",
        "applications/details", "applications/review", "internships/list", "internships/details"
    })
    void servesEachPageAndItsPreviewStates(String view) throws Exception {
        mvc.perform(get("/" + view + ".html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<main")))
                .andExpect(content().string(containsString("<h1")));
        for (String state : new String[] {"populated", "empty", "error"}) {
            mvc.perform(get("/api/preview").param("view", view).param("state", state))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.previewState").value(state));
        }
        mvc.perform(get("/api/preview").param("view", view).param("state", "load-error"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void emptyApplicationListExplainsWhereApplicationsAppear() throws Exception {
        mvc.perform(get("/applications/list.html"))
                .andExpect(content().string(containsString("No applications yet")));
        mvc.perform(get("/api/preview").param("view", "applications/list").param("state", "empty"))
                .andExpect(jsonPath("$.applications").doesNotExist());
    }

    @Test
    void populatedApplicationListSuppliesTheDetailsLinkId() throws Exception {
        mvc.perform(get("/api/preview").param("view", "applications/list").param("state", "populated"))
                .andExpect(jsonPath("$.applications[0].offerTitle").value("Product design intern"))
                .andExpect(jsonPath("$.applications[0].id").value(1));
        mvc.perform(get("/api/preview").param("view", "applications/details")
                        .param("state", "populated").param("id", "2"))
                .andExpect(jsonPath("$.application.id").value(2))
                .andExpect(jsonPath("$.application.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.canConfirm").value(true));
        mvc.perform(get("/applications/details.html"))
                .andExpect(status().isOk());
    }

    @Test
    void browserFixturesAreAvailableAsAStaticResource() throws Exception {
        mvc.perform(get("/mock/preview-fixtures.json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$['applications/list'].populated.applications[2].status").value("REJECTED"));
    }

    @Test
    void organizationPreviewIdentifiesTheSelectedViewAndRole() throws Exception {
        mvc.perform(get("/api/preview").param("view", "organizations/details")
                        .param("state", "populated").param("role", "COMPANY_ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previewView").value("organizations/details"))
                .andExpect(jsonPath("$.previewState").value("populated"))
                .andExpect(jsonPath("$.previewRole").value("COMPANY_ADMIN"))
                .andExpect(jsonPath("$.organization.name").value("Atlas Studio"));
    }

    @Test
    void submissionErrorIsAssociatedWithTheCvField() throws Exception {
        mvc.perform(get("/applications/submit.html"))
                .andExpect(content().string(containsString("aria-describedby=\"cvId-error\"")))
                .andExpect(content().string(containsString("id=\"cvId-error\"")));
        mvc.perform(get("/api/preview").param("view", "applications/submit").param("state", "error"))
                .andExpect(jsonPath("$.fieldErrors.cvId").value("Select a CV before submitting."));
    }

    @Test
    void universityReviewIsForAStudentConfirmedApplication() throws Exception {
        mvc.perform(get("/api/preview").param("view", "applications/list")
                        .param("stage", "university").param("state", "populated"))
                .andExpect(jsonPath("$.applications[0].status").value("STUDENT_CONFIRMED"));
        mvc.perform(get("/api/preview").param("view", "applications/review")
                        .param("stage", "university").param("state", "populated"))
                .andExpect(jsonPath("$.reviewStage").value("university"))
                .andExpect(jsonPath("$.application.status").value("STUDENT_CONFIRMED"));
    }
}
