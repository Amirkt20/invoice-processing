package lsit.invoices.core.model;

import java.time.Instant;

/**
 * One entry of the invoice status history (a domain event in DDD terms).
 * Append only: entries are never changed or removed.
 */
public record StatusChange(
        InvoiceStatus fromStatus,
        InvoiceStatus toStatus,
        String changedBy,
        String changedByName,
        Instant changedAt,
        String comment) {
}
