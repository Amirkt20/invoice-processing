package lsit.invoices.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** The web pages render for every role, and the public endpoints (home, Swagger, health) answer without login. */
class PagesAndDocsIT extends IntegrationTestBase {

    @Test
    void publicEndpointsNeedNoLogin() throws Exception {
        mvc.perform(get("/").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Log in with GitLab")));
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Invoice Processing API")))
                // the logged in user is filled by the server, it must not appear as a request parameter
                .andExpect(content().string(not(containsString("gitlabSubject"))));
    }

    @Test
    void supplierPages() throws Exception {
        String id = idOf(submit(supplierA(), "INV-UI-1", PO_1002, 200, "45.00"));

        mvc.perform(get("/ui/invoices").with(supplierA()).accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("INV-UI-1")))
                .andExpect(content().string(containsString("Submit invoice")));
        mvc.perform(get("/ui/invoices/new").with(supplierA()).accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("PO-1001")));
        mvc.perform(get("/ui/invoices/" + id).with(supplierA()).accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("MISMATCH")))
                .andExpect(content().string(not(containsString("Review mismatch"))));
    }

    @Test
    void clerkSeesReviewFormAndManagerSeesDecision() throws Exception {
        String mismatch = idOf(submit(supplierA(), "INV-UI-2", PO_1002, 200, "45.00"));
        String large = idOf(submit(supplierA(), "INV-UI-3", PO_1004, 100, "80.00"));

        mvc.perform(get("/ui/invoices/" + mismatch).with(clerk()).accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Review mismatch")));
        mvc.perform(get("/ui/invoices/" + large).with(manager()).accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Large invoice: your decision")));
    }

    @Test
    void loggedInWithoutRoleSeesExplanation() throws Exception {
        mvc.perform(get("/ui/invoices").with(user("newcomer")).accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("no role yet")));
    }

    @Test
    void meShowsRolesAndLinkedSupplier() throws Exception {
        getJson("/me", supplierA())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gitlabUserId").value("supplier-a"))
                .andExpect(jsonPath("$.roles[0]").value("SUPPLIER"))
                .andExpect(jsonPath("$.supplierName").value("Textile Supplies B.V."));
    }

    @Test
    void invalidInvoiceIdShowsOurErrorPage() throws Exception {
        mvc.perform(get("/ui/invoices/abc").with(supplierA()).accept(MediaType.TEXT_HTML))
                .andExpect(status().isBadRequest());
        // MockMvc stops at the 400 and does not follow the servlet container's forward to /error
        // (a real server does). So we make that second request ourselves, with the status the
        // container would have set.
        mvc.perform(get("/error").with(supplierA()).accept(MediaType.TEXT_HTML)
                        .requestAttr("jakarta.servlet.error.status_code", 400))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("This page does not exist")))
                // our own templates/error.html, not Spring's default "Whitelabel Error Page"
                .andExpect(content().string(not(containsString("Whitelabel"))));
    }
}
