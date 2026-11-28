package lsit.invoices.core.exception;

/**
 * Becomes 404. Also used when something exists but belongs to another supplier,
 * so that a supplier cannot find out which invoice numbers or orders other companies have.
 */
public class NotFoundException extends DomainException {

    public NotFoundException(String what, Object id) {
        super("NOT_FOUND", what + " " + id + " was not found");
    }
}
