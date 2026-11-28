package lsit.invoices.infrastructure.archive;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import lsit.invoices.core.model.Invoice;
import lsit.invoices.core.repository.InvoiceArchive;

/** Default when no object storage is configured: finished invoices stay in the database only. */
@Repository
@ConditionalOnProperty(name = "app.archive.type", havingValue = "none", matchIfMissing = true)
public class NoInvoiceArchive implements InvoiceArchive {

    @Override
    public void store(Invoice finishedInvoice) {
        // nothing to do
    }
}
