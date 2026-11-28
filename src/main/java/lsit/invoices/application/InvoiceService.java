package lsit.invoices.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lsit.invoices.core.exception.ConcurrentChangeException;
import lsit.invoices.core.exception.InvalidInputException;
import lsit.invoices.core.exception.NotFoundException;
import lsit.invoices.core.model.ApprovalPolicy;
import lsit.invoices.core.model.Actor;
import lsit.invoices.core.model.Invoice;
import lsit.invoices.core.model.InvoiceStatus;
import lsit.invoices.core.model.Money;
import lsit.invoices.core.model.PurchaseOrder;
import lsit.invoices.core.model.Supplier;
import lsit.invoices.core.repository.InvoiceRepository;
import lsit.invoices.core.repository.PurchaseOrderRepository;
import lsit.invoices.core.service.InvoiceMatchingService;
import lsit.invoices.core.service.MatchResult;

/**
 * The use cases of the invoice process. Every public method is one database transaction:
 * either all of its steps (check, match, approve, pay, history) are stored, or none.
 * The steps the system does by itself happen inside the call that triggers them, so there
 * is no background job and no in-memory state that would stop us from running several copies.
 */
@Service
@Transactional
public class InvoiceService {

    public static final int MAX_PAGE_SIZE = 100;

    public enum ReviewDecision { ACCEPT, REJECT }

    public record SubmitInvoice(String invoiceNumber, UUID purchaseOrderId, int quantityInvoiced,
                                Money unitPrice, LocalDate dueDate) {
    }

    private final InvoiceRepository invoices;
    private final PurchaseOrderRepository orders;
    private final SupplierService supplierService;
    private final InvoiceMatchingService matcher;
    private final InvoiceSettings settings;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public InvoiceService(InvoiceRepository invoices, PurchaseOrderRepository orders, SupplierService supplierService,
                          InvoiceMatchingService matcher, InvoiceSettings settings,
                          ApplicationEventPublisher events, Clock clock) {
        this.invoices = invoices;
        this.orders = orders;
        this.supplierService = supplierService;
        this.matcher = matcher;
        this.settings = settings;
        this.events = events;
        this.clock = clock;
    }

    /** Supplier submits an invoice; duplicate check, matching and (small amounts) approval and payment follow at once. */
    public Invoice submit(SubmitInvoice command, CurrentUser user) {
        Supplier supplier = supplierService.requireSupplierOf(user);
        Instant now = Instant.now(clock);

        if (command.dueDate().isBefore(LocalDate.now(clock))) {
            throw new InvalidInputException("The due date must not be in the past");
        }

        // R2: the order must exist and belong to this supplier. Otherwise 404, never "belongs to someone else".
        PurchaseOrder order = orders.findById(command.purchaseOrderId())
                .filter(o -> o.supplierId().equals(supplier.id()))
                .orElseThrow(() -> new NotFoundException("Purchase order", command.purchaseOrderId()));

        Invoice invoice = Invoice.submit(command.invoiceNumber(), supplier.id(), order.id(),
                command.quantityInvoiced(), command.unitPrice(), command.dueDate(), user.actor(), now);

        // R1: duplicates are stored too, but rejected right away, so the supplier sees why.
        if (invoices.existsActiveByNumber(supplier.id(), invoice.invoiceNumber())) {
            invoice.rejectAsDuplicate("invoice number " + invoice.invoiceNumber() + " was already submitted", now);
        } else if (invoices.existsActiveForOrder(order.id())) {
            invoice.rejectAsDuplicate("purchase order " + order.poNumber() + " is already invoiced", now);
        } else {
            // R3 - R5: three-way match
            MatchResult result = matcher.match(invoice, order, orders.findDeliveries(order.id()));
            if (result.matched()) {
                invoice.markMatched(now);
                approveAndPayIfSmall(invoice, now);
            } else {
                invoice.markMismatch(result.problems(), now);
            }
        }
        return store(invoice);
    }

    /** R6: the AP Clerk resolves a mismatch. */
    public Invoice review(UUID invoiceId, ReviewDecision decision, Money payableAmount, String reason, CurrentUser clerk) {
        Invoice invoice = load(invoiceId);
        Instant now = Instant.now(clock);
        if (decision == ReviewDecision.REJECT) {
            invoice.rejectMismatch(reason, clerk.actor(), now);
        } else {
            PurchaseOrder order = orders.findById(invoice.purchaseOrderId())
                    .orElseThrow(() -> new NotFoundException("Purchase order", invoice.purchaseOrderId()));
            MatchResult match = matcher.match(invoice, order, orders.findDeliveries(order.id()));
            Money cap = Money.min(match.maxPayable(), invoice.totalAmount());
            Money payable = payableAmount != null ? payableAmount : cap;
            invoice.acceptMismatch(payable, match.maxPayable(), clerk.actor(), now);
            approveAndPayIfSmall(invoice, now);
        }
        return store(invoice);
    }

    /** R7: Finance Manager approves a large invoice. */
    public Invoice approve(UUID invoiceId, CurrentUser manager) {
        Invoice invoice = load(invoiceId);
        invoice.approveByManager(policy(), manager.actor(), Instant.now(clock));
        return store(invoice);
    }

    /** R7: Finance Manager rejects a large invoice. */
    public Invoice reject(UUID invoiceId, String reason, CurrentUser manager) {
        Invoice invoice = load(invoiceId);
        invoice.rejectByManager(policy(), reason, manager.actor(), Instant.now(clock));
        return store(invoice);
    }

    /** R8: Finance Manager confirms that the money for a large invoice was sent. */
    public Invoice confirmPayment(UUID invoiceId, long expectedVersion, CurrentUser manager) {
        Invoice invoice = load(invoiceId);
        if (expectedVersion >= 0 && invoice.version() != expectedVersion) {
            throw new ConcurrentChangeException(
                    "The invoice was changed in the meantime (version " + invoice.version() + ", you sent " + expectedVersion + ")");
        }
        invoice.pay(policy(), manager.actor(), LocalDate.now(clock), Instant.now(clock));
        return store(invoice);
    }

    @Transactional(readOnly = true)
    public Invoice get(UUID invoiceId, CurrentUser user) {
        Invoice invoice = load(invoiceId);
        if (user.isOnlySupplier()) {
            Supplier own = supplierService.requireSupplierOf(user);
            // R10: another supplier's invoice is reported as "not found"
            if (!invoice.supplierId().equals(own.id())) {
                throw new NotFoundException("Invoice", invoiceId);
            }
        }
        return invoice;
    }

    @Transactional(readOnly = true)
    public List<Invoice> list(InvoiceStatus status, int page, int size, CurrentUser user) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidInputException("page must be >= 0 and size between 1 and " + MAX_PAGE_SIZE);
        }
        UUID supplierFilter = user.isOnlySupplier() ? supplierService.requireSupplierOf(user).id() : null;
        return invoices.find(supplierFilter, status, page, size);
    }

    public ApprovalPolicy policy() {
        return settings.approvalPolicy();
    }

    // ---- internals ----------------------------------------------------------------------

    /** Touchless path: matched and at or below the limit means approved and paid without a person. */
    private void approveAndPayIfSmall(Invoice invoice, Instant now) {
        if (!policy().needsManager(invoice.payableAmount())) {
            invoice.approveAutomatically(policy(), now);
            invoice.pay(policy(), Actor.SYSTEM, LocalDate.now(clock), now);
        }
    }

    private Invoice load(UUID invoiceId) {
        return invoices.findById(invoiceId).orElseThrow(() -> new NotFoundException("Invoice", invoiceId));
    }

    private Invoice store(Invoice invoice) {
        invoices.save(invoice);
        if (invoice.status().isFinal()) {
            events.publishEvent(new InvoiceFinishedEvent(invoice));
        }
        return invoice;
    }
}
