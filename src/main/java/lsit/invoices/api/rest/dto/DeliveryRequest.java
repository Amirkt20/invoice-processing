package lsit.invoices.api.rest.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;

public record DeliveryRequest(
        @Schema(example = "1000") @NotNull @Positive Integer quantityReceived,
        @Schema(description = "Defaults to today") @PastOrPresent LocalDate receivedAt) {
}
