package lsit.invoices.api.rest.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

public record LinkGitlabUserRequest(
        @Schema(description = "GitLab 'sub' of the user, empty to unlink", example = "12345") @Size(max = 100) String gitlabUserId) {
}
