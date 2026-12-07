package lsit.invoices.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import lsit.invoices.core.exception.IllegalStatusChangeException;
import lsit.invoices.core.exception.InvalidInputException;
import lsit.invoices.core.model.Actor;
import lsit.invoices.core.model.ApprovalPolicy;
import lsit.invoices.core.model.Invoice;
import lsit.invoices.core.model.InvoiceStatus;
import lsit.invoices.core.model.Money;
import lsit.invoices.core.model.Payment;

class InvoiceTest {

    static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");
    static final LocalDate TODAY = LocalDate.of(2026, 11, 27);
    static final ApprovalPolicy POLICY = new ApprovalPolicy(Money.euro("5000"));
    static final Actor SUPPLIER = new Actor("gitlab#1", "Supplier");
    static final Actor CLERK = new Actor("gitlab#2", "Clerk");
    static final Actor MANAGER = new Actor("gitlab#3", "Manager");

    static Invoice invoice(int quantity, String price) {
        return Invoice.submit("INV-1", UUID.randomUUID(), UUID.randomUUID(), quantity, Money.euro(price),
                TODAY.plusDays(30), SUPPLIER, NOW);
    }

    @Test
    void totalIsCalculatedByTheServer() {
        Invoice i = invoice(3, "10.10");
        assertEquals(Money.euro("30.30"), i.totalAmount());
        assertEquals(InvoiceStatus.SUBMITTED, i.status());
        assertNull(i.payableAmount());
        assertEquals(1, i.history().size());
    }

    @Test
    void invalidInputIsRefused() {
        assertThrows(InvalidInputException.class, () -> invoice(0, "10"));
        assertThrows(InvalidInputException.class, () -> invoice(-5, "10"));
        assertThrows(InvalidInputException.class, () -> invoice(5, "0"));
    }

    @Test
    void smallInvoiceIsApprovedAndPaidBySystem() {
        Invoice i = invoice(500, "10");   // exactly at the limit
        i.markMatched(NOW);
        i.approveAutomatically(POLICY, NOW);
        Payment p = i.pay(POLICY, Actor.SYSTEM, TODAY, NOW);

        assertEquals(InvoiceStatus.PAID, i.status());
        assertEquals(Money.euro("5000"), p.amount());
        assertEquals("system", p.confirmedBy());
        assertEquals("system", i.approvedBy());
        assertEquals(4, i.history().size());
    }

    @Test
    void systemCannotApproveOrPayLargeInvoices() {
        Invoice i = invoice(100, "80");
        i.markMatched(NOW);
        assertThrows(IllegalStatusChangeException.class, () -> i.approveAutomatically(POLICY, NOW));

        i.approveByManager(POLICY, MANAGER, NOW);
        assertThrows(IllegalStatusChangeException.class, () -> i.pay(POLICY, Actor.SYSTEM, TODAY, NOW));
        i.pay(POLICY, MANAGER, TODAY, NOW);
        assertEquals(InvoiceStatus.PAID, i.status());
    }

    @Test
    void managerCannotDecideOnSmallInvoices() {
        Invoice i = invoice(10, "10");
        i.markMatched(NOW);
        assertThrows(IllegalStatusChangeException.class, () -> i.approveByManager(POLICY, MANAGER, NOW));
        assertThrows(IllegalStatusChangeException.class, () -> i.rejectByManager(POLICY, "no", MANAGER, NOW));
    }

    @Test
    void mismatchAcceptedWithCappedAmount() {
        Invoice i = invoice(500, "10");                 // billed 5000
        i.markMismatch(List.of("Billed 500, delivered 480"), NOW);
        Money maxPayable = Money.euro("4800");          // 480 x 10

        assertThrows(InvalidInputException.class, () -> i.acceptMismatch(Money.euro("4800.01"), maxPayable, CLERK, NOW));
        i.acceptMismatch(Money.euro("4800"), maxPayable, CLERK, NOW);
        assertEquals(InvoiceStatus.MATCHED, i.status());
        assertEquals(Money.euro("4800"), i.payableAmount());
    }

    @Test
    void acceptedAmountNeverAboveBilledTotal() {
        Invoice i = invoice(100, "30");                 // billed 3000
        i.markMismatch(List.of("x"), NOW);
        assertThrows(InvalidInputException.class,
                () -> i.acceptMismatch(Money.euro("3200"), Money.euro("4000"), CLERK, NOW));
    }

    @Test
    void rejectingNeedsAReason() {
        Invoice i = invoice(1, "1");
        i.markMismatch(List.of("x"), NOW);
        assertThrows(InvalidInputException.class, () -> i.rejectMismatch(" ", CLERK, NOW));
        i.rejectMismatch("Wrong supplier", CLERK, NOW);
        assertEquals("Wrong supplier", i.rejectionReason());
    }

    @Test
    void duplicateIsStoredAsRejectedWithReason() {
        Invoice i = invoice(1, "1");
        i.rejectAsDuplicate("invoice number INV-1 was already submitted", NOW);
        assertEquals(InvoiceStatus.REJECTED, i.status());
        assertTrue(i.rejectionReason().startsWith(Invoice.DUPLICATE));
    }

    @Test
    void finishedInvoicesNeverChange() {
        Invoice i = invoice(1, "1");
        i.rejectAsDuplicate("dup", NOW);
        assertThrows(IllegalStatusChangeException.class, () -> i.markMatched(NOW));
        assertThrows(IllegalStatusChangeException.class, () -> i.rejectAsDuplicate("again", NOW));
    }

    @Test
    void paymentCanOnlyHappenOnce() {
        Invoice i = invoice(1, "1");
        i.markMatched(NOW);
        i.approveAutomatically(POLICY, NOW);
        assertNotNull(i.pay(POLICY, Actor.SYSTEM, TODAY, NOW));
        assertThrows(IllegalStatusChangeException.class, () -> i.pay(POLICY, Actor.SYSTEM, TODAY, NOW));
    }

    @Test
    void historyRecordsWhoAndWhen() {
        Invoice i = invoice(1, "1");
        i.markMismatch(List.of("x"), NOW);
        i.rejectMismatch("no", CLERK, NOW);
        var last = i.history().get(i.history().size() - 1);
        assertEquals(InvoiceStatus.MISMATCH, last.fromStatus());
        assertEquals(InvoiceStatus.REJECTED, last.toStatus());
        assertEquals(CLERK.id(), last.changedBy());
        assertEquals(NOW, last.changedAt());
    }

    // ---- "is this invoice new?" (the repository decides insert or update with it) ----------------

    @Test
    void freshInvoiceIsNewUntilItIsSaved() {
        Invoice i = invoice(10, "10");
        assertTrue(i.isNew());
        i.markSaved(0);
        assertFalse(i.isNew());
    }

    @Test
    void restoredInvoiceWithoutHistoryIsNotNew() {
        // A list page loads invoices without their history. The old check (history vs. unsaved
        // changes) took such an invoice for a new one and tried to insert it a second time.
        Invoice loaded = Invoice.restore(UUID.randomUUID(), "INV-2", UUID.randomUUID(), UUID.randomUUID(),
                10, Money.euro("10"), Money.euro("100"), null, InvoiceStatus.SUBMITTED, null,
                TODAY.plusDays(30), SUPPLIER.id(), NOW, null, 0L, List.of(), null);
        assertTrue(loaded.history().isEmpty());
        assertFalse(loaded.isNew());
    }
}
