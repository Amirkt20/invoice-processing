package lsit.invoices.infrastructure.security;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Component;

import lsit.invoices.core.model.Role;

/** Translates the GitLab group paths of a user into our three roles. */
@Component
public class GitLabRoleMapper {

    private final RoleMappingProperties properties;

    public GitLabRoleMapper(RoleMappingProperties properties) {
        this.properties = properties;
    }

    public Set<Role> rolesFor(Map<String, Object> claims) {
        List<String> groups = groupsFrom(claims);
        Set<Role> roles = EnumSet.noneOf(Role.class);
        if (matches(groups, properties.supplierGroup())) {
            roles.add(Role.SUPPLIER);
        }
        if (matches(groups, properties.apClerkGroup())) {
            roles.add(Role.AP_CLERK);
        }
        if (matches(groups, properties.financeManagerGroup())) {
            roles.add(Role.FINANCE_MANAGER);
        }
        return roles;
    }

    List<String> groupsFrom(Map<String, Object> claims) {
        for (String claim : properties.groupClaims()) {
            Object value = claims.get(claim);
            if (value instanceof Collection<?> collection) {
                return collection.stream().filter(Objects::nonNull).map(Object::toString).toList();
            }
        }
        return List.of();
    }

    private static boolean matches(List<String> groups, String configuredGroup) {
        return configuredGroup != null && !configuredGroup.isBlank()
                && groups.stream().anyMatch(g -> g.equalsIgnoreCase(configuredGroup.trim()));
    }
}
