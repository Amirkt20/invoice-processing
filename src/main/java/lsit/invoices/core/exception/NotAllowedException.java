package lsit.invoices.core.exception;

/**
 * The user has a valid login but the business does not allow this action for them,
 * for example a supplier account that is not linked to any supplier company. Becomes 403.
 */
public class NotAllowedException extends DomainException {

    public NotAllowedException(String message) {
        super("FORBIDDEN", message);
    }
}
