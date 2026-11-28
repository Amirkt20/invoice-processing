package lsit.invoices.api.rest.dto;

import java.time.LocalDate;
import java.util.UUID;

import lsit.invoices.core.model.DeliveryRecord;

public record DeliveryResponse(UUID id, int quantityReceived, LocalDate receivedAt) {

    public static DeliveryResponse from(DeliveryRecord d) {
        return new DeliveryResponse(d.id(), d.quantityReceived(), d.receivedAt());
    }
}
