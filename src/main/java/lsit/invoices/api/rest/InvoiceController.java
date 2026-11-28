package lsit.invoices.api.rest;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lsit.invoices.api.rest.dto.InvoiceResponse;
import lsit.invoices.api.rest.dto.InvoiceSummaryResponse;
import lsit.invoices.api.rest.dto.RejectRequest;
import lsit.invoices.api.rest.dto.ReviewRequest;
import lsit.invoices.api.rest.dto.SubmitInvoiceRequest;
import lsit.invoices.application.CurrentUser;
import lsit.invoices.application.InvoiceService;
import lsit.invoices.application.SupplierService;
import lsit.invoices.core.model.Invoice;
import lsit.invoices.core.model.InvoiceStatus;
import lsit.invoices.core.model.Money;

/** The handovers between people in the process. Steps done by the system happen inside these calls. */
@RestController
@RequestMapping("/invoices")
@Tag(name = "Invoices")
public class InvoiceController {

    private final InvoiceService invoices;
    private final SupplierService suppliers;

    public InvoiceController(InvoiceService invoices, SupplierService suppliers) {
        this.invoices = invoices;
        this.suppliers = suppliers;
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPPLIER')")
    @Operation(summary = "Submit an invoice",
            description = "Duplicate check and three-way match run at once. The answer can already be PAID "
                    + "(matched, at or below the limit), MATCHED (waits for the Finance Manager), MISMATCH or REJECTED (duplicate).")
    public ResponseEntity<InvoiceResponse> submit(@Valid @RequestBody SubmitInvoiceRequest request, CurrentUser user) {
        Invoice invoice = invoices.submit(new InvoiceService.SubmitInvoice(request.invoiceNumber(),
                request.purchaseOrderId(), request.quantityInvoiced(), Money.of(request.unitPrice()),
                request.dueDate()), user);
        return ResponseEntity.created(URI.create("/invoices/" + invoice.id())).body(toResponse(invoice));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPPLIER', 'AP_CLERK', 'FINANCE_MANAGER')")
    @Operation(summary = "List invoices, newest first", description = "Suppliers only see their own invoices.")
    public List<InvoiceSummaryResponse> list(@RequestParam(required = false) InvoiceStatus status,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size,
                                             CurrentUser user) {
        Map<UUID, String> names = suppliers.namesById();
        return invoices.list(status, page, size, user).stream()
                .map(i -> InvoiceSummaryResponse.from(i, names.get(i.supplierId())))
                .toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPPLIER', 'AP_CLERK', 'FINANCE_MANAGER')")
    @Operation(summary = "One invoice with its status history and payment")
    public InvoiceResponse get(@PathVariable UUID id, CurrentUser user) {
        return toResponse(invoices.get(id, user));
    }

    @PostMapping("/{id}/review")
    @PreAuthorize("hasRole('AP_CLERK')")
    @Operation(summary = "AP Clerk resolves a mismatch",
            description = "ACCEPT moves MISMATCH to MATCHED (at or below the limit it is then approved and paid at once); REJECT needs a reason.")
    public InvoiceResponse review(@PathVariable UUID id, @Valid @RequestBody ReviewRequest request, CurrentUser user) {
        Money payable = request.payableAmount() == null ? null : Money.of(request.payableAmount());
        return toResponse(invoices.review(id, request.decision(), payable, request.reason(), user));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('FINANCE_MANAGER')")
    @Operation(summary = "Finance Manager approves an invoice above the limit (MATCHED to APPROVED)")
    public InvoiceResponse approve(@PathVariable UUID id, CurrentUser user) {
        return toResponse(invoices.approve(id, user));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('FINANCE_MANAGER')")
    @Operation(summary = "Finance Manager rejects an invoice above the limit (MATCHED to REJECTED)")
    public InvoiceResponse reject(@PathVariable UUID id, @Valid @RequestBody RejectRequest request, CurrentUser user) {
        return toResponse(invoices.reject(id, request.reason(), user));
    }

    @PostMapping("/{id}/payment/confirm")
    @PreAuthorize("hasRole('FINANCE_MANAGER')")
    @Operation(summary = "Finance Manager confirms the payment of an approved large invoice (APPROVED to PAID)",
            description = "Optional expectedVersion: the version the manager looked at. If the invoice changed since, the answer is 409.")
    public InvoiceResponse confirmPayment(@PathVariable UUID id,
                                          @RequestParam(required = false, defaultValue = "-1") long expectedVersion,
                                          CurrentUser user) {
        return toResponse(invoices.confirmPayment(id, expectedVersion, user));
    }

    private InvoiceResponse toResponse(Invoice invoice) {
        return InvoiceResponse.from(invoice, suppliers.namesById().get(invoice.supplierId()));
    }
}
