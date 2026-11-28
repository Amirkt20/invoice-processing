package lsit.invoices.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import lsit.invoices.application.CurrentUser;
import lsit.invoices.application.InvoiceService;
import lsit.invoices.core.exception.DomainException;
import lsit.invoices.core.model.InvoiceStatus;
import lsit.invoices.core.model.Role;
import lsit.invoices.core.repository.InvoiceRepository;

/** The acceptance cases T01 to T12 of the project plan (section 12), run against PostgreSQL. */
class InvoiceProcessIT extends IntegrationTestBase {

    @Autowired
    InvoiceService invoiceService;

    @Autowired
    InvoiceRepository invoiceRepository;

    @Test
    void t01_exactMatchAtTheLimitIsPaidAutomatically() throws Exception {
        String id = idOf(submit(supplierA(), "INV-001", PO_1001, 500, "10.00")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/invoices/")))
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.payableAmount").value(5000.00))
                .andExpect(jsonPath("$.payment.amount").value(5000.00))
                .andExpect(jsonPath("$.payment.confirmedBy").value("system"))
                .andExpect(jsonPath("$.history", hasSize(4))));
        assertThat(paymentsFor(id)).isEqualTo(1);
    }

    @Test
    void t02_wrongPriceAcceptedByClerkThenManagerApprovesAndPays() throws Exception {
        String id = idOf(submit(supplierA(), "INV-002", PO_1002, 200, "45.00")
                .andExpect(jsonPath("$.status").value("MISMATCH")));

        // Clerk accepts; without an amount the payable is delivered x order price = 200 x 40 = 8000, above the limit
        postJson("/invoices/" + id + "/review", clerk(), "{\"decision\":\"ACCEPT\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MATCHED"))
                .andExpect(jsonPath("$.payableAmount").value(8000.00));

        postEmpty("/invoices/" + id + "/approve", manager()).andExpect(jsonPath("$.status").value("APPROVED"));
        postEmpty("/invoices/" + id + "/payment/confirm", manager())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.payment.amount").value(8000.00));
        assertThat(paymentsFor(id)).isEqualTo(1);
    }

    @Test
    void t03_lessDeliveredAcceptedBelowLimitIsPaidBySystem() throws Exception {
        String id = idOf(submit(supplierA(), "INV-003", PO_1003, 500, "10.00")
                .andExpect(jsonPath("$.status").value("MISMATCH")));

        // more than delivered x price is refused (R6)
        postJson("/invoices/" + id + "/review", clerk(), "{\"decision\":\"ACCEPT\",\"payableAmount\":4900.00}")
                .andExpect(status().isBadRequest());

        postJson("/invoices/" + id + "/review", clerk(), "{\"decision\":\"ACCEPT\",\"payableAmount\":4800.00}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.payment.amount").value(4800.00));
    }

    @Test
    void t04_largeInvoiceWaitsForTheFinanceManager() throws Exception {
        String id = idOf(submit(supplierA(), "INV-004", PO_1004, 100, "80.00")
                .andExpect(jsonPath("$.status").value("MATCHED"))
                .andExpect(jsonPath("$.payment").doesNotExist()));

        // paying before approving is an illegal step
        postEmpty("/invoices/" + id + "/payment/confirm", manager()).andExpect(status().isConflict());

        postEmpty("/invoices/" + id + "/approve", manager()).andExpect(jsonPath("$.status").value("APPROVED"));
        postEmpty("/invoices/" + id + "/payment/confirm", manager()).andExpect(jsonPath("$.status").value("PAID"));
        assertThat(paymentsFor(id)).isEqualTo(1);

        // PAID is final
        postEmpty("/invoices/" + id + "/approve", manager()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ILLEGAL_STATUS_CHANGE"));
    }

    @Test
    void t05_sameInvoiceNumberAgainIsStoredAsDuplicate() throws Exception {
        String first = idOf(submit(supplierA(), "INV-001", PO_1001, 500, "10.00"));

        submit(supplierA(), "INV-001", PO_1002, 200, "40.00")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason", startsWith("DUPLICATE")))
                .andExpect(jsonPath("$.payment").doesNotExist());

        getJson("/invoices/" + first, supplierA()).andExpect(jsonPath("$.status").value("PAID"));
        assertThat(paymentsFor(first)).isEqualTo(1);
    }

    @Test
    void t06_orderBilledTwiceIsDuplicateButCorrectedInvoiceAfterRejectionIsAccepted() throws Exception {
        String first = idOf(submit(supplierA(), "INV-010", PO_1004, 100, "80.00")
                .andExpect(jsonPath("$.status").value("MATCHED")));

        submit(supplierA(), "INV-011", PO_1004, 100, "80.00")
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason", startsWith("DUPLICATE")));

        postJson("/invoices/" + first + "/reject", manager(), "{\"reason\":\"Wrong cost centre on the invoice\"}")
                .andExpect(jsonPath("$.status").value("REJECTED"));

        // after the rejection the same number may be used again (partial unique index ignores REJECTED)
        submit(supplierA(), "INV-010", PO_1004, 100, "80.00")
                .andExpect(jsonPath("$.status").value("MATCHED"));
    }

    @Test
    void t07_accessRules() throws Exception {
        String id = idOf(submit(supplierA(), "INV-020", PO_1004, 100, "80.00"));

        // another supplier: 404, not 403, so it does not learn that the invoice exists
        getJson("/invoices/" + id, supplierB()).andExpect(status().isNotFound());
        // a supplier cannot use another supplier's order either
        submit(supplierB(), "B-1", PO_1001, 500, "10.00").andExpect(status().isNotFound());
        // list only shows own invoices
        getJson("/invoices", supplierB()).andExpect(jsonPath("$", hasSize(0)));
        getJson("/invoices", supplierA()).andExpect(jsonPath("$", hasSize(1)));

        // wrong role: 403
        postEmpty("/invoices/" + id + "/approve", clerk()).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        postEmpty("/invoices/" + id + "/approve", supplierA()).andExpect(status().isForbidden());
        submit(manager(), "M-1", PO_1001, 1, "1").andExpect(status().isForbidden());

        // logged in but without any role: 403
        getJson("/invoices", user("nobody")).andExpect(status().isForbidden());

        // a supplier login that is not linked to a supplier company: 403
        submit(user("unlinked", "SUPPLIER"), "X-1", PO_1001, 1, "1").andExpect(status().isForbidden());

        // not logged in: API clients get 401, browsers are sent to the GitLab login
        mvc.perform(get("/invoices").accept(MediaType.APPLICATION_JSON)).andExpect(status().isUnauthorized());
        mvc.perform(get("/ui/invoices").accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", org.hamcrest.Matchers.endsWith("/oauth2/authorization/gitlab")));
    }

    @Test
    void t08_doubleClickOnConfirmPaymentPaysOnce() throws Exception {
        String id = idOf(submit(supplierA(), "INV-030", PO_1004, 100, "80.00"));
        postEmpty("/invoices/" + id + "/approve", manager()).andExpect(status().isOk());

        CurrentUser fm = new CurrentUser("test#manager-1", "manager-1", "Manager", Set.of(Role.FINANCE_MANAGER));
        UUID invoiceId = UUID.fromString(id);
        int clicks = 4;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(clicks);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < clicks; i++) {
            Callable<Boolean> click = () -> {
                start.await();
                try {
                    invoiceService.confirmPayment(invoiceId, -1, fm);
                    return true;
                } catch (DomainException expected) {   // 409: concurrent change or already PAID
                    return false;
                }
            };
            results.add(pool.submit(click));
        }
        start.countDown();
        int succeeded = 0;
        for (Future<Boolean> r : results) {
            if (r.get()) {
                succeeded++;
            }
        }
        pool.shutdown();

        assertThat(succeeded).isEqualTo(1);
        assertThat(paymentsFor(id)).isEqualTo(1);
        long paidChanges = jdbc.sql("SELECT COUNT(*) FROM invoice_status_history WHERE invoice_id = :id AND to_status = 'PAID'")
                .param("id", invoiceId).query(Long.class).single();
        assertThat(paidChanges).isEqualTo(1);
    }

    @Test
    void t08_staleVersionIsRefused() throws Exception {
        String id = idOf(submit(supplierA(), "INV-031", PO_1004, 100, "80.00"));
        postEmpty("/invoices/" + id + "/approve", manager());
        postEmpty("/invoices/" + id + "/payment/confirm?expectedVersion=0", manager())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_CHANGE"));
    }

    @Test
    void t09_everythingIsReadBackFromTheDatabase() throws Exception {
        String id = idOf(submit(supplierA(), "INV-040", PO_1003, 500, "10.00"));
        postJson("/invoices/" + id + "/review", clerk(), "{\"decision\":\"ACCEPT\"}");

        // A fresh read goes to PostgreSQL only; nothing is kept in the service between requests.
        var stored = invoiceRepository.findById(UUID.fromString(id)).orElseThrow();
        assertThat(stored.status()).isEqualTo(InvoiceStatus.PAID);
        assertThat(stored.payableAmount().amount()).isEqualByComparingTo("4800.00");
        assertThat(stored.history()).extracting(h -> h.toStatus().name())
                .containsExactly("SUBMITTED", "MISMATCH", "MATCHED", "APPROVED", "PAID");
        assertThat(stored.payment()).isNotNull();
        assertThat(stored.version()).isEqualTo(1);
    }

    @Test
    void t10_invalidInput() throws Exception {
        submit(supplierA(), "INV-050", PO_1001, 0, "10.00").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.quantityInvoiced").exists());
        submit(supplierA(), "INV-050", PO_1001, -3, "10.00").andExpect(status().isBadRequest());
        submit(supplierA(), "INV-050", PO_1001, 500, "10.001").andExpect(status().isBadRequest());
        submit(supplierA(), "INV-050", PO_1001, 500, "-10").andExpect(status().isBadRequest());
        submit(supplierA(), "INV-050", UUID.randomUUID().toString(), 500, "10.00").andExpect(status().isNotFound());
        submit(supplierA(), "", PO_1001, 500, "10.00").andExpect(status().isBadRequest());
        postJson("/invoices", supplierA(), "{not json").andExpect(status().isBadRequest());
        getJson("/invoices/not-a-uuid", supplierA()).andExpect(status().isBadRequest());
        getJson("/invoices?size=1000", clerk()).andExpect(status().isBadRequest());
        // error format never contains a stack trace
        getJson("/invoices/" + UUID.randomUUID(), clerk())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    void t12_partialDeliveryCompletesTheOrder() throws Exception {
        submit(supplierA(), "INV-060", PO_1005, 80, "30.00")
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.payment.amount").value(2400.00));

        // a later invoice for the remaining 20 is a duplicate: the order is complete
        submit(supplierA(), "INV-061", PO_1005, 20, "30.00")
                .andExpect(jsonPath("$.status").value("REJECTED"));
        // and no more deliveries can be recorded for it
        postJson("/purchase-orders/" + PO_1005 + "/deliveries", clerk(), "{\"quantityReceived\":20}")
                .andExpect(status().isConflict());
    }

    @Test
    void clerkSeesAllAndCanFilterByStatus() throws Exception {
        submit(supplierA(), "INV-070", PO_1001, 500, "10.00");
        submit(supplierA(), "INV-071", PO_1002, 200, "45.00");
        getJson("/invoices", clerk()).andExpect(jsonPath("$", hasSize(2)));
        getJson("/invoices?status=MISMATCH", clerk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].invoiceNumber").value("INV-071"))
                .andExpect(jsonPath("$[0].supplierName").value("Textile Supplies B.V."));
    }
}
