package lsit.invoices.api.rest.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import lsit.invoices.core.model.DeliveryRecord;
import lsit.invoices.core.model.PurchaseOrder;

public record PurchaseOrderResponse(
        UUID id,
        String poNumber,
        UUID supplierId,
        String supplierName,
        String itemDescription,
        int quantityOrdered,
        BigDecimal unitPrice,
        Integer quantityDelivered,
        List<DeliveryResponse> deliveries) {

    /** List form, without deliveries. */
    public static PurchaseOrderResponse from(PurchaseOrder o, String supplierName) {
        return new PurchaseOrderResponse(o.id(), o.poNumber(), o.supplierId(), supplierName, o.itemDescription(),
                o.quantityOrdered(), o.unitPrice().amount(), null, null);
    }

    public static PurchaseOrderResponse from(PurchaseOrder o, String supplierName, List<DeliveryRecord> deliveries) {
        int delivered = deliveries.stream().mapToInt(DeliveryRecord::quantityReceived).sum();
        return new PurchaseOrderResponse(o.id(), o.poNumber(), o.supplierId(), supplierName, o.itemDescription(),
                o.quantityOrdered(), o.unitPrice().amount(), delivered,
                deliveries.stream().map(DeliveryResponse::from).toList());
    }
}
