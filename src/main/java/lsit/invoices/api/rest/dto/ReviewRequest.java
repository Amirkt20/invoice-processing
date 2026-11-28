package lsit.invoices.api.rest.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lsit.invoices.application.InvoiceService.ReviewDecision;

public record ReviewRequest(
        @NotNull ReviewDecision decision,
        @Schema(description = "Only for ACCEPT. Leave empty to pay delivered quantity x order price (capped at the billed total).",
                example = "4800.00")
        @Positive @Digits(integer = 15, fraction = 2) BigDecimal payableAmount,
        @Schema(description = "Required for REJECT", example = "Price does not match the contract")
        @Size(max = 1000) String reason) {
}
