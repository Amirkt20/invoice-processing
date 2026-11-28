package lsit.invoices.api.rest.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** What a supplier sends. Supplier, total and payable amount are never taken from the client (R11). */
public record SubmitInvoiceRequest(
        @Schema(example = "INV-001") @NotBlank @Size(max = 100) String invoiceNumber,
        @Schema(example = "00000000-0000-0000-0000-0000000003e9") @NotNull UUID purchaseOrderId,
        @Schema(example = "500") @NotNull @Positive Integer quantityInvoiced,
        @Schema(example = "10.00") @NotNull @Positive @Digits(integer = 15, fraction = 2) BigDecimal unitPrice,
        @Schema(example = "2026-12-31") @NotNull LocalDate dueDate) {
}
