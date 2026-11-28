package lsit.invoices.application;

import java.util.Set;

import lsit.invoices.core.model.Actor;
import lsit.invoices.core.model.Role;

/**
 * The logged in user as the use cases see it. The api layer builds it from the Spring Security
 * login, so the application layer does not depend on OIDC classes.
 *
 * @param id            globally unique id: issuer + "#" + sub
 * @param gitlabSubject the stable "sub" claim from GitLab, used to find the supplier company
 */
public record CurrentUser(String id, String gitlabSubject, String name, Set<Role> roles) {

    public CurrentUser {
        roles = Set.copyOf(roles);
    }

    public boolean has(Role role) {
        return roles.contains(role);
    }

    /** Suppliers only see their own company; the buyer's staff see everything. */
    public boolean isOnlySupplier() {
        return has(Role.SUPPLIER) && !has(Role.AP_CLERK) && !has(Role.FINANCE_MANAGER);
    }

    public Actor actor() {
        return new Actor(id, name);
    }
}
