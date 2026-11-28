package lsit.invoices.core.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import lsit.invoices.core.model.DeliveryRecord;
import lsit.invoices.core.model.PurchaseOrder;

/** Purchase orders and their delivery records (the delivery records belong to the order). */
public interface PurchaseOrderRepository {

    PurchaseOrder save(PurchaseOrder order);

    Optional<PurchaseOrder> findById(UUID id);

    boolean existsByPoNumber(String poNumber);

    List<PurchaseOrder> findAll();

    List<PurchaseOrder> findBySupplier(UUID supplierId);

    DeliveryRecord saveDelivery(DeliveryRecord delivery);

    List<DeliveryRecord> findDeliveries(UUID purchaseOrderId);
}
