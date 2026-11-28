package lsit.invoices.api.rest.dto;

import java.math.BigDecimal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PurchaseOrderRequest(
        @Schema(example = "PO-1006") @NotBlank @Size(max = 50) String poNumber,
        @Schema(example = "00000000-0000-0000-0000-000000000001") @NotNull UUID supplierId,
        @Schema(example = "Socks") @NotBlank @Size(max = 500) String itemDescription,
        @Schema(example = "1000") @NotNull @Positive Integer quantityOrdered,
        @Schema(example = "2.50") @NotNull @Positive @Digits(integer = 15, fraction = 2) BigDecimal unitPrice) {
}
