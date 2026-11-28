package lsit.invoices.infrastructure.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import lsit.invoices.core.model.Role;

/** T11 (part): GitLab group paths become our roles, unrelated groups are ignored. */
class GitLabRoleMapperTest {

    static final String OWNER_CLAIM = "https://gitlab.org/claims/groups/owner";

    final GitLabRoleMapper mapper = new GitLabRoleMapper(new RoleMappingProperties(
            List.of(OWNER_CLAIM, "groups"),
            "lsit-invoices/role-supplier", "lsit-invoices/role-apclerk", "lsit-invoices/role-financemanager"));

    @Test
    void ownerClaimMapsToRoles() {
        Set<Role> roles = mapper.rolesFor(Map.of(OWNER_CLAIM,
                List.of("lsit-invoices", "lsit-invoices/role-apclerk", "some-other-group")));
        assertEquals(Set.of(Role.AP_CLERK), roles);
    }

    @Test
    void fallsBackToGroupsClaim() {
        Set<Role> roles = mapper.rolesFor(Map.of("groups", List.of("lsit-invoices/role-financemanager")));
        assertEquals(Set.of(Role.FINANCE_MANAGER), roles);
    }

    @Test
    void severalRolesArePossible() {
        Set<Role> roles = mapper.rolesFor(Map.of(OWNER_CLAIM,
                List.of("lsit-invoices/role-supplier", "lsit-invoices/role-financemanager")));
        assertEquals(Set.of(Role.SUPPLIER, Role.FINANCE_MANAGER), roles);
    }

    @Test
    void noGroupsNoRoles() {
        assertTrue(mapper.rolesFor(Map.of("sub", "42")).isEmpty());
    }

    @Test
    void similarlyNamedGroupDoesNotCount() {
        assertTrue(mapper.rolesFor(Map.of(OWNER_CLAIM, List.of("other/role-supplier", "lsit-invoices/role-supplier-old"))).isEmpty());
    }
}
