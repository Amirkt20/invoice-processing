package lsit.invoices.api.rest.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import lsit.invoices.core.model.Invoice;
import lsit.invoices.core.model.InvoiceStatus;

/** Short form for lists: no history and no payment, so a page of invoices is one database query. */
public record InvoiceSummaryResponse(
        UUID id,
        String invoiceNumber,
        String supplierName,
        InvoiceStatus status,
        BigDecimal totalAmount,
        BigDecimal payableAmount,
        LocalDate dueDate,
        Instant submittedAt) {

    public static InvoiceSummaryResponse from(Invoice i, String supplierName) {
        return new InvoiceSummaryResponse(i.id(), i.invoiceNumber(), supplierName, i.status(),
                i.totalAmount().amount(), i.payableAmount() == null ? null : i.payableAmount().amount(),
                i.dueDate(), i.submittedAt());
    }
}
