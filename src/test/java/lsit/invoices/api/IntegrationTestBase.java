package lsit.invoices.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;

/**
 * Runs the whole application (web, security, services, PostgreSQL) and talks to it over HTTP
 * through MockMvc. Logins are simulated with the same kind of OIDC user GitLab gives us.
 * Needs a PostgreSQL database (see README); in the pipeline it is a service container.
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class IntegrationTestBase {

    protected static final String PO_1001 = "00000000-0000-0000-0000-0000000003e9";
    protected static final String PO_1002 = "00000000-0000-0000-0000-0000000003ea";
    protected static final String PO_1003 = "00000000-0000-0000-0000-0000000003eb";
    protected static final String PO_1004 = "00000000-0000-0000-0000-0000000003ec";
    protected static final String PO_1005 = "00000000-0000-0000-0000-0000000003ed";
    protected static final String PO_2001 = "00000000-0000-0000-0000-0000000007d1";

    @Autowired
    protected WebApplicationContext context;

    @Autowired
    protected JdbcClient jdbc;

    protected MockMvc mvc;

    @BeforeEach
    void setUpMockMvcAndCleanInvoices() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        // Demo suppliers and orders stay; invoices are removed so every test starts from the same state.
        jdbc.sql("DELETE FROM payment").update();
        jdbc.sql("DELETE FROM invoice_status_history").update();
        jdbc.sql("DELETE FROM invoice").update();
    }

    // ---- logins ---------------------------------------------------------------------------

    protected static RequestPostProcessor user(String sub, String... roles) {
        SimpleGrantedAuthority[] authorities = new SimpleGrantedAuthority[roles.length];
        for (int i = 0; i < roles.length; i++) {
            authorities[i] = new SimpleGrantedAuthority("ROLE_" + roles[i]);
        }
        return oidcLogin().idToken(t -> t.subject(sub).claim("name", sub)).authorities(authorities);
    }

    protected static RequestPostProcessor supplierA() { return user("supplier-a", "SUPPLIER"); }
    protected static RequestPostProcessor supplierB() { return user("supplier-b", "SUPPLIER"); }
    protected static RequestPostProcessor clerk() { return user("clerk-1", "AP_CLERK"); }
    protected static RequestPostProcessor manager() { return user("manager-1", "FINANCE_MANAGER"); }

    // ---- helpers ----------------------------------------------------------------------------

    protected ResultActions submit(RequestPostProcessor who, String number, String po, int quantity, String price) throws Exception {
        String body = """
                {"invoiceNumber":"%s","purchaseOrderId":"%s","quantityInvoiced":%d,"unitPrice":%s,"dueDate":"%s"}
                """.formatted(number, po, quantity, price, LocalDate.now().plusDays(30));
        return mvc.perform(post("/invoices").with(who).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    protected ResultActions postJson(String url, RequestPostProcessor who, String body) throws Exception {
        return mvc.perform(post(url).with(who).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    protected ResultActions postEmpty(String url, RequestPostProcessor who) throws Exception {
        return mvc.perform(post(url).with(who).with(csrf()));
    }

    protected ResultActions getJson(String url, RequestPostProcessor who) throws Exception {
        return mvc.perform(get(url).with(who).accept(MediaType.APPLICATION_JSON));
    }

    protected static String idOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
    }

    protected int paymentsFor(String invoiceId) {
        return jdbc.sql("SELECT COUNT(*) FROM payment WHERE invoice_id = :id")
                .param("id", UUID.fromString(invoiceId)).query(Integer.class).single();
    }
}
