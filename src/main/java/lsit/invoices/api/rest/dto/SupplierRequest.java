package lsit.invoices.api.rest.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SupplierRequest(
        @Schema(example = "Sock Factory Ltd.") @NotBlank @Size(max = 200) String name,
        @Schema(example = "billing@socks.example") @Email @Size(max = 320) String contactEmail,
        @Schema(description = "GitLab 'sub' of the account that acts for this supplier (see GET /me)", example = "12345")
        @Size(max = 100) String gitlabUserId) {
}
