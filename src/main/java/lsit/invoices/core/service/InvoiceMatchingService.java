package lsit.invoices.core.service;

import java.util.ArrayList;
import java.util.List;

import lsit.invoices.core.model.DeliveryRecord;
import lsit.invoices.core.model.Invoice;
import lsit.invoices.core.model.PurchaseOrder;

/**
 * Three-way match: invoice against purchase order (price, R3) and against the delivery records (quantity, R4).
 * Pure function, no state, so it can run in any number of service instances.
 */
public class InvoiceMatchingService {

    public MatchResult match(Invoice invoice, PurchaseOrder order, List<DeliveryRecord> deliveries) {
        List<String> problems = new ArrayList<>();

        // R3: billed unit price must equal the agreed price
        if (invoice.unitPrice().compareTo(order.unitPrice()) != 0) {
            problems.add("Unit price " + invoice.unitPrice() + " differs from the order price " + order.unitPrice());
        }

        // R4: billed quantity must equal what was delivered, and never more than ordered
        int delivered = deliveries.stream().mapToInt(DeliveryRecord::quantityReceived).sum();
        if (invoice.quantityInvoiced() > order.quantityOrdered()) {
            problems.add("Billed quantity " + invoice.quantityInvoiced() + " is more than the ordered " + order.quantityOrdered());
        }
        if (invoice.quantityInvoiced() != delivered) {
            problems.add("Billed quantity " + invoice.quantityInvoiced() + " differs from the delivered quantity " + delivered);
        }

        return new MatchResult(problems.isEmpty(), problems, delivered, order.unitPrice().times(delivered));
    }
}
