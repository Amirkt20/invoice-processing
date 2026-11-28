package lsit.invoices.application;

import lsit.invoices.core.model.Invoice;

/** Published when an invoice reaches PAID or REJECTED. Listeners run after the commit. */
public record InvoiceFinishedEvent(Invoice invoice) {
}
