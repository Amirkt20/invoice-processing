package lsit.invoices.infrastructure.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Which GitLab groups give which role (app.security in application.yml).
 * The code only knows the three roles; the group paths are configuration, so renaming
 * a group in GitLab or moving to another top level group does not need a code change.
 *
 * @param groupClaims the claims that contain group paths. GitLab sends "groups" (all
 *                    memberships, also inherited ones) and "https://gitlab.org/claims/groups/owner"
 *                    (only groups where the user is Owner). The first one found is used.
 */
@ConfigurationProperties(prefix = "app.security")
public record RoleMappingProperties(
        List<String> groupClaims,
        String supplierGroup,
        String apClerkGroup,
        String financeManagerGroup) {

    public RoleMappingProperties {
        if (groupClaims == null || groupClaims.isEmpty()) {
            groupClaims = List.of("https://gitlab.org/claims/groups/owner");
        }
    }
}
