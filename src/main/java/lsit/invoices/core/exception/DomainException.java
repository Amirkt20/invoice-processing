package lsit.invoices.core.exception;

/** Base class for every error that comes from a business rule. The api layer turns each subclass into one HTTP status. */
public abstract class DomainException extends RuntimeException {

    private final String code;

    protected DomainException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
