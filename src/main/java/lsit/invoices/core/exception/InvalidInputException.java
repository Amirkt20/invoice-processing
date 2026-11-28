package lsit.invoices.core.exception;

/** Input that breaks a rule (R11, R6 ...). Becomes 400. */
public class InvalidInputException extends DomainException {

    public InvalidInputException(String message) {
        super("INVALID_INPUT", message);
    }
}
