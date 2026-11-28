package lsit.invoices.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import lsit.invoices.core.model.Actor;
import lsit.invoices.core.model.DeliveryRecord;
import lsit.invoices.core.model.Invoice;
import lsit.invoices.core.model.Money;
import lsit.invoices.core.model.PurchaseOrder;
import lsit.invoices.core.service.InvoiceMatchingService;
import lsit.invoices.core.service.MatchResult;

class InvoiceMatchingServiceTest {

    final InvoiceMatchingService matcher = new InvoiceMatchingService();
    final UUID supplier = UUID.randomUUID();

    PurchaseOrder order(int quantity, String price) {
        return new PurchaseOrder(UUID.randomUUID(), "PO-1", supplier, "Shirts", quantity, Money.euro(price), Instant.now());
    }

    List<DeliveryRecord> delivered(PurchaseOrder o, int... quantities) {
        return java.util.Arrays.stream(quantities)
                .mapToObj(q -> new DeliveryRecord(UUID.randomUUID(), o.id(), q, LocalDate.now(), "warehouse"))
                .toList();
    }

    Invoice invoice(PurchaseOrder o, int quantity, String price) {
        return Invoice.submit("INV-1", supplier, o.id(), quantity, Money.euro(price), LocalDate.now().plusDays(10),
                new Actor("s", "s"), Instant.now());
    }

    @Test
    void exactMatch() {
        PurchaseOrder o = order(500, "10");
        MatchResult r = matcher.match(invoice(o, 500, "10.00"), o, delivered(o, 500));
        assertTrue(r.matched());
        assertEquals(Money.euro("5000"), r.maxPayable());
    }

    @Test
    void wrongPrice() {
        PurchaseOrder o = order(200, "40");
        MatchResult r = matcher.match(invoice(o, 200, "45"), o, delivered(o, 200));
        assertFalse(r.matched());
        assertEquals(1, r.problems().size());
        assertEquals(Money.euro("8000"), r.maxPayable());
    }

    @Test
    void lessDeliveredThanBilled() {
        PurchaseOrder o = order(500, "10");
        MatchResult r = matcher.match(invoice(o, 500, "10"), o, delivered(o, 300, 180));
        assertFalse(r.matched());
        assertEquals(480, r.quantityDelivered());
        assertEquals(Money.euro("4800"), r.maxPayable());
    }

    @Test
    void partialDeliveryBilledExactlyMatches() {
        PurchaseOrder o = order(100, "30");
        assertTrue(matcher.match(invoice(o, 80, "30"), o, delivered(o, 80)).matched());
    }

    @Test
    void moreThanOrderedNeverMatches() {
        PurchaseOrder o = order(100, "30");
        MatchResult r = matcher.match(invoice(o, 120, "30"), o, delivered(o, 100));
        assertFalse(r.matched());
        assertEquals(2, r.problems().size());
    }

    @Test
    void nothingDeliveredYet() {
        PurchaseOrder o = order(100, "30");
        assertFalse(matcher.match(invoice(o, 100, "30"), o, List.of()).matched());
    }
}
