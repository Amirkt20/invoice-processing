package lsit.invoices.core.model;

import java.util.EnumSet;
import java.util.Set;

/**
 * Lifecycle of an invoice (plan, section 7). The allowed next states are kept here,
 * in one place, so that no other class can invent a new path through the process.
 */
public enum InvoiceStatus {
    SUBMITTED,
    MATCHED,
    MISMATCH,
    APPROVED,
    PAID,
    REJECTED;

    public Set<InvoiceStatus> allowedNext() {
        return switch (this) {
            case SUBMITTED -> EnumSet.of(MATCHED, MISMATCH, REJECTED);
            case MISMATCH -> EnumSet.of(MATCHED, REJECTED);
            case MATCHED -> EnumSet.of(APPROVED, REJECTED);
            case APPROVED -> EnumSet.of(PAID);
            case PAID, REJECTED -> EnumSet.noneOf(InvoiceStatus.class);
        };
    }

    public boolean canMoveTo(InvoiceStatus next) {
        return allowedNext().contains(next);
    }

    public boolean isFinal() {
        return this == PAID || this == REJECTED;
    }
}
