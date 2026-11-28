package lsit.invoices.core.exception;

/** Someone else changed the same invoice in the meantime (optimistic locking). Becomes 409. */
public class ConcurrentChangeException extends DomainException {

    public ConcurrentChangeException(String message) {
        super("CONCURRENT_CHANGE", message);
    }
}
