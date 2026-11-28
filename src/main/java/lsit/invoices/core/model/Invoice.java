package lsit.invoices.core.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import lsit.invoices.core.exception.IllegalStatusChangeException;
import lsit.invoices.core.exception.InvalidInputException;

/**
 * Aggregate root of the process. All status changes go through the methods of this class,
 * which check the allowed paths (R9), write the history and refuse anything else.
 * The class has no idea about HTTP, Spring or the database.
 */
public class Invoice {

    public static final String DUPLICATE = "DUPLICATE";

    private final UUID id;
    private final String invoiceNumber;
    private final UUID supplierId;
    private final UUID purchaseOrderId;
    private final int quantityInvoiced;
    private final Money unitPrice;
    private final Money totalAmount;
    private final LocalDate dueDate;
    private final String submittedBy;
    private final Instant submittedAt;

    private Money payableAmount;
    private InvoiceStatus status;
    private String rejectionReason;
    private String approvedBy;
    private Payment payment;
    private long version;

    private final List<StatusChange> history = new ArrayList<>();
    private final List<StatusChange> unsavedChanges = new ArrayList<>();
    private boolean paymentUnsaved;
    private boolean persisted;

    private Invoice(UUID id, String invoiceNumber, UUID supplierId, UUID purchaseOrderId,
                    int quantityInvoiced, Money unitPrice, Money totalAmount, LocalDate dueDate,
                    String submittedBy, Instant submittedAt) {
        this.id = Objects.requireNonNull(id);
        this.invoiceNumber = Objects.requireNonNull(invoiceNumber);
        this.supplierId = Objects.requireNonNull(supplierId);
        this.purchaseOrderId = Objects.requireNonNull(purchaseOrderId);
        this.quantityInvoiced = quantityInvoiced;
        this.unitPrice = Objects.requireNonNull(unitPrice);
        this.totalAmount = Objects.requireNonNull(totalAmount);
        this.dueDate = Objects.requireNonNull(dueDate);
        this.submittedBy = Objects.requireNonNull(submittedBy);
        this.submittedAt = Objects.requireNonNull(submittedAt);
    }

    /**
     * A supplier sends a new invoice. The total is always calculated here (R11);
     * it is never taken from the client.
     */
    public static Invoice submit(String invoiceNumber, UUID supplierId, UUID purchaseOrderId,
                                 int quantityInvoiced, Money unitPrice, LocalDate dueDate,
                                 Actor supplierUser, Instant now) {
        if (invoiceNumber == null || invoiceNumber.isBlank()) {
            throw new InvalidInputException("The invoice number is required");
        }
        if (quantityInvoiced <= 0) {
            throw new InvalidInputException("The quantity must be a positive whole number");
        }
        if (!unitPrice.isPositive()) {
            throw new InvalidInputException("The unit price must be positive");
        }
        Invoice invoice = new Invoice(UUID.randomUUID(), invoiceNumber.trim(), supplierId, purchaseOrderId,
                quantityInvoiced, unitPrice, unitPrice.times(quantityInvoiced), dueDate,
                supplierUser.id(), now);
        invoice.status = InvoiceStatus.SUBMITTED;
        invoice.record(null, InvoiceStatus.SUBMITTED, supplierUser, now, "Submitted by supplier");
        return invoice;
    }

    /** Rebuilds an invoice that was loaded from storage. Nothing is marked as unsaved. */
    public static Invoice restore(UUID id, String invoiceNumber, UUID supplierId, UUID purchaseOrderId,
                                  int quantityInvoiced, Money unitPrice, Money totalAmount,
                                  Money payableAmount, InvoiceStatus status, String rejectionReason,
                                  LocalDate dueDate, String submittedBy, Instant submittedAt,
                                  String approvedBy, long version,
                                  List<StatusChange> history, Payment payment) {
        Invoice invoice = new Invoice(id, invoiceNumber, supplierId, purchaseOrderId, quantityInvoiced,
                unitPrice, totalAmount, dueDate, submittedBy, submittedAt);
        invoice.payableAmount = payableAmount;
        invoice.status = status;
        invoice.rejectionReason = rejectionReason;
        invoice.approvedBy = approvedBy;
        invoice.version = version;
        invoice.history.addAll(history);
        invoice.payment = payment;
        invoice.persisted = true;
        return invoice;
    }

    // ---- System steps -------------------------------------------------------------------

    /** R1: the same invoice number or the same order was already billed by an active invoice. */
    public void rejectAsDuplicate(String explanation, Instant now) {
        rejectionReason = DUPLICATE + ": " + explanation;
        moveTo(InvoiceStatus.REJECTED, Actor.SYSTEM, now, rejectionReason);
    }

    /** R5: three-way match passed, the payable amount is the billed total. */
    public void markMatched(Instant now) {
        requireStatus(InvoiceStatus.SUBMITTED, InvoiceStatus.MATCHED);
        payableAmount = totalAmount;
        moveTo(InvoiceStatus.MATCHED, Actor.SYSTEM, now, "Price and quantity match the order and the delivery");
    }

    /** R5: something does not match; the AP Clerk has to look at it. */
    public void markMismatch(List<String> problems, Instant now) {
        requireStatus(InvoiceStatus.SUBMITTED, InvoiceStatus.MISMATCH);
        moveTo(InvoiceStatus.MISMATCH, Actor.SYSTEM, now, String.join("; ", problems));
    }

    // ---- AP Clerk -----------------------------------------------------------------------

    /**
     * R6: the clerk accepts a mismatch. The payable amount may never be more than what was
     * really delivered at the agreed price (maxPayable), and never more than the billed total.
     */
    public void acceptMismatch(Money payable, Money maxPayable, Actor clerk, Instant now) {
        requireStatus(InvoiceStatus.MISMATCH, InvoiceStatus.MATCHED);
        Money cap = Money.min(maxPayable, totalAmount);
        if (!payable.isPositive()) {
            throw new InvalidInputException("The payable amount must be positive");
        }
        if (payable.isGreaterThan(cap)) {
            throw new InvalidInputException("The payable amount " + payable
                    + " is more than delivered quantity x order price or the billed total (" + cap + ")");
        }
        payableAmount = payable;
        moveTo(InvoiceStatus.MATCHED, clerk, now, "Mismatch accepted with payable amount " + payable);
    }

    public void rejectMismatch(String reason, Actor clerk, Instant now) {
        requireStatus(InvoiceStatus.MISMATCH, InvoiceStatus.REJECTED);
        rejectionReason = requireReason(reason);
        moveTo(InvoiceStatus.REJECTED, clerk, now, rejectionReason);
    }

    // ---- Approval (R7) ------------------------------------------------------------------

    public void approveAutomatically(ApprovalPolicy policy, Instant now) {
        requireStatus(InvoiceStatus.MATCHED, InvoiceStatus.APPROVED);
        if (policy.needsManager(payableAmount)) {
            throw new IllegalStatusChangeException("Invoices above the approval limit need the Finance Manager");
        }
        approvedBy = Actor.SYSTEM.id();
        moveTo(InvoiceStatus.APPROVED, Actor.SYSTEM, now, "Approved automatically, at or below the limit of " + policy.limit());
    }

    public void approveByManager(ApprovalPolicy policy, Actor manager, Instant now) {
        requireStatus(InvoiceStatus.MATCHED, InvoiceStatus.APPROVED);
        requireAboveLimit(policy);
        approvedBy = manager.id();
        moveTo(InvoiceStatus.APPROVED, manager, now, "Approved by Finance Manager");
    }

    public void rejectByManager(ApprovalPolicy policy, String reason, Actor manager, Instant now) {
        requireStatus(InvoiceStatus.MATCHED, InvoiceStatus.REJECTED);
        requireAboveLimit(policy);
        rejectionReason = requireReason(reason);
        moveTo(InvoiceStatus.REJECTED, manager, now, rejectionReason);
    }

    // ---- Payment (R8) -------------------------------------------------------------------

    /**
     * One method for both paths: the system pays invoices up to the limit, the Finance Manager
     * confirms the payment of larger ones. Either way exactly one payment record is created.
     */
    public Payment pay(ApprovalPolicy policy, Actor payer, LocalDate today, Instant now) {
        requireStatus(InvoiceStatus.APPROVED, InvoiceStatus.PAID);
        boolean large = policy.needsManager(payableAmount);
        if (payer.isSystem() && large) {
            throw new IllegalStatusChangeException("Payments above the approval limit must be confirmed by the Finance Manager");
        }
        if (!payer.isSystem() && !large) {
            throw new IllegalStatusChangeException("Invoices at or below the limit are paid by the system");
        }
        payment = new Payment(UUID.randomUUID(), id, payableAmount, today, payer.id());
        paymentUnsaved = true;
        moveTo(InvoiceStatus.PAID, payer, now, "Paid " + payableAmount);
        return payment;
    }

    // ---- internals ----------------------------------------------------------------------

    private void moveTo(InvoiceStatus next, Actor actor, Instant now, String comment) {
        if (!status.canMoveTo(next)) {
            throw new IllegalStatusChangeException(status, next);
        }
        InvoiceStatus previous = status;
        status = next;
        record(previous, next, actor, now, comment);
    }

    private void record(InvoiceStatus from, InvoiceStatus to, Actor actor, Instant now, String comment) {
        StatusChange change = new StatusChange(from, to, actor.id(), actor.displayName(), now, comment);
        history.add(change);
        unsavedChanges.add(change);
    }

    private void requireStatus(InvoiceStatus expected, InvoiceStatus target) {
        if (status != expected) {
            throw new IllegalStatusChangeException(status, target);
        }
    }

    private void requireAboveLimit(ApprovalPolicy policy) {
        if (!policy.needsManager(payableAmount)) {
            throw new IllegalStatusChangeException("Invoices at or below the limit are approved by the system, not by the Finance Manager");
        }
    }

    private static String requireReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new InvalidInputException("A reason is required when rejecting an invoice");
        }
        return reason.trim();
    }

    /** Called by the repository after it has stored the pending changes. */
    public void markSaved(long newVersion) {
        this.version = newVersion;
        this.unsavedChanges.clear();
        this.paymentUnsaved = false;
        this.persisted = true;
    }

    public boolean isNew() {
        return !persisted;
    }

    // ---- getters ------------------------------------------------------------------------

    public UUID id() { return id; }
    public String invoiceNumber() { return invoiceNumber; }
    public UUID supplierId() { return supplierId; }
    public UUID purchaseOrderId() { return purchaseOrderId; }
    public int quantityInvoiced() { return quantityInvoiced; }
    public Money unitPrice() { return unitPrice; }
    public Money totalAmount() { return totalAmount; }
    public Money payableAmount() { return payableAmount; }
    public InvoiceStatus status() { return status; }
    public String rejectionReason() { return rejectionReason; }
    public LocalDate dueDate() { return dueDate; }
    public String submittedBy() { return submittedBy; }
    public Instant submittedAt() { return submittedAt; }
    public String approvedBy() { return approvedBy; }
    public long version() { return version; }
    public Payment payment() { return payment; }
    public List<StatusChange> history() { return Collections.unmodifiableList(history); }
    public List<StatusChange> unsavedChanges() { return List.copyOf(unsavedChanges); }
    public boolean hasUnsavedPayment() { return paymentUnsaved; }
}
