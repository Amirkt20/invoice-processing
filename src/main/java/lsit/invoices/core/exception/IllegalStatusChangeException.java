package lsit.invoices.core.exception;

import lsit.invoices.core.model.InvoiceStatus;

/** A step that is not allowed in the current status (R9). Becomes 409. */
public class IllegalStatusChangeException extends DomainException {

    public IllegalStatusChangeException(InvoiceStatus from, InvoiceStatus to) {
        super("ILLEGAL_STATUS_CHANGE", "An invoice in status " + from + " cannot move to " + to);
    }

    public IllegalStatusChangeException(String message) {
        super("ILLEGAL_STATUS_CHANGE", message);
    }
}
