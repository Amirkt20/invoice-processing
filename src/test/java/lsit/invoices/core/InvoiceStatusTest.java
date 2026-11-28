package lsit.invoices.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import lsit.invoices.core.model.InvoiceStatus;

class InvoiceStatusTest {

    @ParameterizedTest
    @EnumSource(InvoiceStatus.class)
    void finalStatesNeverChange(InvoiceStatus target) {
        assertFalse(InvoiceStatus.PAID.canMoveTo(target));
        assertFalse(InvoiceStatus.REJECTED.canMoveTo(target));
    }

    @Test
    void pathsFromTheLifecycle() {
        assertTrue(InvoiceStatus.SUBMITTED.canMoveTo(InvoiceStatus.MATCHED));
        assertTrue(InvoiceStatus.SUBMITTED.canMoveTo(InvoiceStatus.MISMATCH));
        assertTrue(InvoiceStatus.MISMATCH.canMoveTo(InvoiceStatus.MATCHED));
        assertTrue(InvoiceStatus.MATCHED.canMoveTo(InvoiceStatus.APPROVED));
        assertTrue(InvoiceStatus.APPROVED.canMoveTo(InvoiceStatus.PAID));
        assertFalse(InvoiceStatus.SUBMITTED.canMoveTo(InvoiceStatus.PAID));
        assertFalse(InvoiceStatus.MISMATCH.canMoveTo(InvoiceStatus.APPROVED));
        assertFalse(InvoiceStatus.APPROVED.canMoveTo(InvoiceStatus.REJECTED));
    }
}
