package lsit.invoices.core.repository;

import lsit.invoices.core.model.Invoice;

/**
 * Long term storage of finished invoices (PAID or REJECTED) as documents.
 * The database stays the source of truth for running invoices; the archive keeps an
 * immutable copy for audits. Implementations: S3 bucket, or nothing at all.
 */
public interface InvoiceArchive {

    void store(Invoice finishedInvoice);
}
