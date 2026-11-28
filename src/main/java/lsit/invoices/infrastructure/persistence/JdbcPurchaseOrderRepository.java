package lsit.invoices.infrastructure.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import lsit.invoices.core.model.DeliveryRecord;
import lsit.invoices.core.model.Money;
import lsit.invoices.core.model.PurchaseOrder;
import lsit.invoices.core.repository.PurchaseOrderRepository;

@Repository
public class JdbcPurchaseOrderRepository implements PurchaseOrderRepository {

    private final JdbcClient jdbc;

    public JdbcPurchaseOrderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public PurchaseOrder save(PurchaseOrder o) {
        jdbc.sql("""
                INSERT INTO purchase_order (id, po_number, supplier_id, item_description, quantity_ordered, unit_price, created_at)
                VALUES (:id, :number, :supplier, :item, :qty, :price, :created)
                """)
                .param("id", o.id())
                .param("number", o.poNumber())
                .param("supplier", o.supplierId())
                .param("item", o.itemDescription())
                .param("qty", o.quantityOrdered())
                .param("price", o.unitPrice().amount())
                .param("created", Timestamp.from(o.createdAt()))
                .update();
        return o;
    }

    @Override
    public Optional<PurchaseOrder> findById(UUID id) {
        return jdbc.sql("SELECT * FROM purchase_order WHERE id = :id").param("id", id).query(this::mapOrder).optional();
    }

    @Override
    public boolean existsByPoNumber(String poNumber) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM purchase_order WHERE po_number = :n)")
                .param("n", poNumber).query(Boolean.class).single();
    }

    @Override
    public List<PurchaseOrder> findAll() {
        return jdbc.sql("SELECT * FROM purchase_order ORDER BY po_number").query(this::mapOrder).list();
    }

    @Override
    public List<PurchaseOrder> findBySupplier(UUID supplierId) {
        return jdbc.sql("SELECT * FROM purchase_order WHERE supplier_id = :s ORDER BY po_number")
                .param("s", supplierId).query(this::mapOrder).list();
    }

    @Override
    public DeliveryRecord saveDelivery(DeliveryRecord d) {
        jdbc.sql("""
                INSERT INTO delivery_record (id, purchase_order_id, quantity_received, received_at, recorded_by)
                VALUES (:id, :order, :qty, :date, :by)
                """)
                .param("id", d.id())
                .param("order", d.purchaseOrderId())
                .param("qty", d.quantityReceived())
                .param("date", d.receivedAt())
                .param("by", d.recordedBy())
                .update();
        return d;
    }

    @Override
    public List<DeliveryRecord> findDeliveries(UUID purchaseOrderId) {
        return jdbc.sql("SELECT * FROM delivery_record WHERE purchase_order_id = :o ORDER BY received_at, id")
                .param("o", purchaseOrderId)
                .query((rs, row) -> new DeliveryRecord(
                        rs.getObject("id", UUID.class),
                        rs.getObject("purchase_order_id", UUID.class),
                        rs.getInt("quantity_received"),
                        rs.getObject("received_at", LocalDate.class),
                        rs.getString("recorded_by")))
                .list();
    }

    private PurchaseOrder mapOrder(ResultSet rs, int row) throws SQLException {
        return new PurchaseOrder(
                rs.getObject("id", UUID.class),
                rs.getString("po_number"),
                rs.getObject("supplier_id", UUID.class),
                rs.getString("item_description"),
                rs.getInt("quantity_ordered"),
                Money.of(rs.getBigDecimal("unit_price")),
                rs.getTimestamp("created_at").toInstant());
    }
}
