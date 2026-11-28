package lsit.invoices.api.rest.dto;

import java.time.Instant;

import lsit.invoices.core.model.InvoiceStatus;
import lsit.invoices.core.model.StatusChange;

public record StatusChangeResponse(InvoiceStatus from, InvoiceStatus to, String changedBy, Instant changedAt, String comment) {

    public static StatusChangeResponse from(StatusChange c) {
        String who = c.changedByName() != null ? c.changedByName() : c.changedBy();
        return new StatusChangeResponse(c.fromStatus(), c.toStatus(), who, c.changedAt(), c.comment());
    }
}
