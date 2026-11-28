package lsit.invoices.api.rest.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectRequest(
        @Schema(example = "Budget for coats is used up") @NotBlank @Size(max = 1000) String reason) {
}
