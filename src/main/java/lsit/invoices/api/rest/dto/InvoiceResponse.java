package lsit.invoices.api.rest.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import lsit.invoices.core.model.Invoice;
import lsit.invoices.core.model.InvoiceStatus;

/** Full form of one invoice, including the status history and the payment. */
public record InvoiceResponse(
        UUID id,
        String invoiceNumber,
        UUID supplierId,
        String supplierName,
        UUID purchaseOrderId,
        int quantityInvoiced,
        BigDecimal unitPrice,
        BigDecimal totalAmount,
        BigDecimal payableAmount,
        InvoiceStatus status,
        String rejectionReason,
        LocalDate dueDate,
        Instant submittedAt,
        String approvedBy,
        long version,
        PaymentResponse payment,
        List<StatusChangeResponse> history) {

    public static InvoiceResponse from(Invoice i, String supplierName) {
        return new InvoiceResponse(i.id(), i.invoiceNumber(), i.supplierId(), supplierName, i.purchaseOrderId(),
                i.quantityInvoiced(), i.unitPrice().amount(), i.totalAmount().amount(),
                i.payableAmount() == null ? null : i.payableAmount().amount(),
                i.status(), i.rejectionReason(), i.dueDate(), i.submittedAt(),
                i.approvedBy() == null ? null : ("system".equals(i.approvedBy()) ? "system" : "Finance Manager"),
                i.version(), PaymentResponse.from(i.payment()),
                i.history().stream().map(StatusChangeResponse::from).toList());
    }
}
