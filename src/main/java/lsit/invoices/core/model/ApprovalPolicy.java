package lsit.invoices.core.model;

import java.util.Objects;

/**
 * R7: invoices with a payable amount at or below the limit are approved and paid without a person.
 * Above the limit the Finance Manager decides. The limit is a setting, not a constant in the code.
 */
public record ApprovalPolicy(Money limit) {

    public ApprovalPolicy {
        Objects.requireNonNull(limit, "limit");
    }

    public boolean needsManager(Money payable) {
        return payable.isGreaterThan(limit);
    }
}
