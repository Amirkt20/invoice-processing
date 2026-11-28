package lsit.invoices.core.model;

import java.time.LocalDate;
import java.util.UUID;

/** What our warehouse actually received for a purchase order. */
public record DeliveryRecord(
        UUID id,
        UUID purchaseOrderId,
        int quantityReceived,
        LocalDate receivedAt,
        String recordedBy) {
}
