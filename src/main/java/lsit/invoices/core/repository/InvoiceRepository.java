package lsit.invoices.core.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import lsit.invoices.core.model.Invoice;
import lsit.invoices.core.model.InvoiceStatus;

public interface InvoiceRepository {

    /**
     * Stores a new invoice or the changes of an existing one, together with its new history
     * entries and its payment. Fails with ConcurrentChangeException if the invoice was changed
     * by someone else since it was loaded.
     */
    void save(Invoice invoice);

    Optional<Invoice> findById(UUID id);

    /** Page of invoices, newest first. supplierId and status are optional filters (null = all). */
    List<Invoice> find(UUID supplierId, InvoiceStatus status, int page, int size);

    /** R1: is there an invoice that is not rejected with this number for this supplier? */
    boolean existsActiveByNumber(UUID supplierId, String invoiceNumber);

    /** R1: is the order already billed by an invoice that is not rejected? */
    boolean existsActiveForOrder(UUID purchaseOrderId);
}
