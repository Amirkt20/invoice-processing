package lsit.invoices.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lsit.invoices.core.exception.IllegalStatusChangeException;
import lsit.invoices.core.exception.InvalidInputException;
import lsit.invoices.core.exception.NotFoundException;
import lsit.invoices.core.model.DeliveryRecord;
import lsit.invoices.core.model.Money;
import lsit.invoices.core.model.PurchaseOrder;
import lsit.invoices.core.model.Supplier;
import lsit.invoices.core.repository.InvoiceRepository;
import lsit.invoices.core.repository.PurchaseOrderRepository;
import lsit.invoices.core.repository.SupplierRepository;

@Service
@Transactional
public class PurchaseOrderService {

    /** An order together with what has been delivered so far. */
    public record OrderWithDeliveries(PurchaseOrder order, List<DeliveryRecord> deliveries) {
        public int quantityDelivered() {
            return deliveries.stream().mapToInt(DeliveryRecord::quantityReceived).sum();
        }
    }

    private final PurchaseOrderRepository orders;
    private final SupplierRepository suppliers;
    private final InvoiceRepository invoices;
    private final SupplierService supplierService;
    private final Clock clock;

    public PurchaseOrderService(PurchaseOrderRepository orders, SupplierRepository suppliers,
                                InvoiceRepository invoices, SupplierService supplierService, Clock clock) {
        this.orders = orders;
        this.suppliers = suppliers;
        this.invoices = invoices;
        this.supplierService = supplierService;
        this.clock = clock;
    }

    public PurchaseOrder create(String poNumber, UUID supplierId, String itemDescription,
                                int quantityOrdered, Money unitPrice) {
        if (quantityOrdered <= 0) {
            throw new InvalidInputException("The ordered quantity must be a positive whole number");
        }
        if (!unitPrice.isPositive()) {
            throw new InvalidInputException("The unit price must be positive");
        }
        suppliers.findById(supplierId).orElseThrow(() -> new NotFoundException("Supplier", supplierId));
        String number = poNumber.trim();
        if (orders.existsByPoNumber(number)) {
            throw new InvalidInputException("Purchase order number " + number + " already exists");
        }
        return orders.save(new PurchaseOrder(UUID.randomUUID(), number, supplierId, itemDescription.trim(),
                quantityOrdered, unitPrice, Instant.now(clock)));
    }

    /** The warehouse received goods. More than ordered is refused, and so is a delivery for an order that is already invoiced. */
    public DeliveryRecord recordDelivery(UUID purchaseOrderId, int quantityReceived, LocalDate receivedAt, CurrentUser user) {
        PurchaseOrder order = orders.findById(purchaseOrderId)
                .orElseThrow(() -> new NotFoundException("Purchase order", purchaseOrderId));
        if (quantityReceived <= 0) {
            throw new InvalidInputException("The received quantity must be a positive whole number");
        }
        int alreadyDelivered = orders.findDeliveries(purchaseOrderId).stream()
                .mapToInt(DeliveryRecord::quantityReceived).sum();
        if (alreadyDelivered + quantityReceived > order.quantityOrdered()) {
            throw new InvalidInputException("Delivery of " + quantityReceived + " would exceed the ordered quantity "
                    + order.quantityOrdered() + " (already delivered: " + alreadyDelivered + ")");
        }
        if (invoices.existsActiveForOrder(purchaseOrderId)) {
            // R4: once an invoice is accepted for the order, the order is complete.
            throw new IllegalStatusChangeException("Purchase order " + order.poNumber() + " is already invoiced and complete");
        }
        LocalDate date = receivedAt != null ? receivedAt : LocalDate.now(clock);
        return orders.saveDelivery(new DeliveryRecord(UUID.randomUUID(), purchaseOrderId, quantityReceived, date, user.id()));
    }

    @Transactional(readOnly = true)
    public List<PurchaseOrder> list(CurrentUser user) {
        if (user.isOnlySupplier()) {
            Supplier own = supplierService.requireSupplierOf(user);
            return orders.findBySupplier(own.id());
        }
        return orders.findAll();
    }

    @Transactional(readOnly = true)
    public OrderWithDeliveries get(UUID id, CurrentUser user) {
        PurchaseOrder order = orders.findById(id).orElseThrow(() -> new NotFoundException("Purchase order", id));
        if (user.isOnlySupplier()) {
            Supplier own = supplierService.requireSupplierOf(user);
            if (!order.supplierId().equals(own.id())) {
                throw new NotFoundException("Purchase order", id);
            }
        }
        return new OrderWithDeliveries(order, orders.findDeliveries(id));
    }
}
