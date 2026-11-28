package lsit.invoices.core.model;

import java.util.Objects;

/**
 * Who caused a change: a logged in person (identified by issuer#sub) or the system itself.
 * The display name is only for people reading the history; decisions use the id.
 */
public record Actor(String id, String displayName) {

    public static final Actor SYSTEM = new Actor("system", "System");

    public Actor {
        Objects.requireNonNull(id, "id");
        if (displayName == null || displayName.isBlank()) {
            displayName = id;
        }
    }

    public boolean isSystem() {
        return SYSTEM.id.equals(id);
    }
}
