package lsit.invoices.core.model;

import java.time.Instant;
import java.util.UUID;

/** What we ordered from a supplier and at which agreed unit price. */
public record PurchaseOrder(
        UUID id,
        String poNumber,
        UUID supplierId,
        String itemDescription,
        int quantityOrdered,
        Money unitPrice,
        Instant createdAt) {
}
