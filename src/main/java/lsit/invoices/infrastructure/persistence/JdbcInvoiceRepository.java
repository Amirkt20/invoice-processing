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

import lsit.invoices.core.exception.ConcurrentChangeException;
import lsit.invoices.core.model.Invoice;
import lsit.invoices.core.model.InvoiceStatus;
import lsit.invoices.core.model.Money;
import lsit.invoices.core.model.Payment;
import lsit.invoices.core.model.StatusChange;
import lsit.invoices.core.repository.InvoiceRepository;

/**
 * Stores the invoice aggregate in three tables: invoice, invoice_status_history (append only)
 * and payment. Optimistic locking: every update says "WHERE version = what I loaded";
 * if another request was faster, no row matches and we refuse with 409.
 */
@Repository
public class JdbcInvoiceRepository implements InvoiceRepository {

    private final JdbcClient jdbc;

    public JdbcInvoiceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(Invoice invoice) {
        long newVersion;
        if (invoice.isNew()) {
            insert(invoice);
            newVersion = 0;
        } else {
            newVersion = invoice.version() + 1;
            int updated = jdbc.sql("""
                    UPDATE invoice
                       SET payable_amount = :payable, status = :status, rejection_reason = :reason,
                           approved_by = :approvedBy, version = :newVersion
                     WHERE id = :id AND version = :version
                    """)
                    .param("payable", invoice.payableAmount() == null ? null : invoice.payableAmount().amount())
                    .param("status", invoice.status().name())
                    .param("reason", truncate(invoice.rejectionReason(), 1000))
                    .param("approvedBy", invoice.approvedBy())
                    .param("newVersion", newVersion)
                    .param("id", invoice.id())
                    .param("version", invoice.version())
                    .update();
            if (updated == 0) {
                throw new ConcurrentChangeException("Invoice " + invoice.invoiceNumber()
                        + " was changed by another request in the meantime. Reload it and try again.");
            }
        }

        for (StatusChange change : invoice.unsavedChanges()) {
            jdbc.sql("""
                    INSERT INTO invoice_status_history (invoice_id, from_status, to_status, changed_by, changed_by_name, changed_at, comment)
                    VALUES (:invoice, :from, :to, :by, :byName, :at, :comment)
                    """)
                    .param("invoice", invoice.id())
                    .param("from", change.fromStatus() == null ? null : change.fromStatus().name())
                    .param("to", change.toStatus().name())
                    .param("by", change.changedBy())
                    .param("byName", change.changedByName())
                    .param("at", Timestamp.from(change.changedAt()))
                    .param("comment", truncate(change.comment(), 2000))
                    .update();
        }

        if (invoice.hasUnsavedPayment()) {
            Payment p = invoice.payment();
            jdbc.sql("""
                    INSERT INTO payment (id, invoice_id, amount, paid_date, confirmed_by)
                    VALUES (:id, :invoice, :amount, :date, :by)
                    """)
                    .param("id", p.id())
                    .param("invoice", p.invoiceId())
                    .param("amount", p.amount().amount())
                    .param("date", p.paidDate())
                    .param("by", p.confirmedBy())
                    .update();
        }

        invoice.markSaved(newVersion);
    }

    private void insert(Invoice i) {
        jdbc.sql("""
                INSERT INTO invoice (id, invoice_number, supplier_id, purchase_order_id, quantity_invoiced, unit_price,
                                     total_amount, payable_amount, status, rejection_reason, due_date,
                                     submitted_by, submitted_at, approved_by, version)
                VALUES (:id, :number, :supplier, :order, :qty, :price, :total, :payable, :status, :reason, :due,
                        :submittedBy, :submittedAt, :approvedBy, 0)
                """)
                .param("id", i.id())
                .param("number", i.invoiceNumber())
                .param("supplier", i.supplierId())
                .param("order", i.purchaseOrderId())
                .param("qty", i.quantityInvoiced())
                .param("price", i.unitPrice().amount())
                .param("total", i.totalAmount().amount())
                .param("payable", i.payableAmount() == null ? null : i.payableAmount().amount())
                .param("status", i.status().name())
                .param("reason", truncate(i.rejectionReason(), 1000))
                .param("due", i.dueDate())
                .param("submittedBy", i.submittedBy())
                .param("submittedAt", Timestamp.from(i.submittedAt()))
                .param("approvedBy", i.approvedBy())
                .update();
    }

    @Override
    public Optional<Invoice> findById(UUID id) {
        return jdbc.sql("SELECT * FROM invoice WHERE id = :id").param("id", id).query(this::mapRow).optional()
                .map(this::complete);
    }

    @Override
    public List<Invoice> find(UUID supplierId, InvoiceStatus status, int page, int size) {
        StringBuilder sql = new StringBuilder("SELECT * FROM invoice WHERE 1 = 1");
        if (supplierId != null) {
            sql.append(" AND supplier_id = :supplier");
        }
        if (status != null) {
            sql.append(" AND status = :status");
        }
        sql.append(" ORDER BY submitted_at DESC, id LIMIT :limit OFFSET :offset");

        JdbcClient.StatementSpec statement = jdbc.sql(sql.toString())
                .param("limit", size)
                .param("offset", page * size);
        if (supplierId != null) {
            statement = statement.param("supplier", supplierId);
        }
        if (status != null) {
            statement = statement.param("status", status.name());
        }
        // The list view only needs the invoice row itself: no history or payment, so one query per page.
        return statement.query(this::mapRow).list().stream().map(Row::withoutDetails).toList();
    }

    @Override
    public boolean existsActiveByNumber(UUID supplierId, String invoiceNumber) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM invoice
                                WHERE supplier_id = :s AND invoice_number = :n AND status <> 'REJECTED')
                """)
                .param("s", supplierId).param("n", invoiceNumber)
                .query(Boolean.class).single();
    }

    @Override
    public boolean existsActiveForOrder(UUID purchaseOrderId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM invoice WHERE purchase_order_id = :o AND status <> 'REJECTED')")
                .param("o", purchaseOrderId)
                .query(Boolean.class).single();
    }

    // ---- mapping ------------------------------------------------------------------------

    /** The invoice columns, before history and payment are attached. */
    private record Row(UUID id, String invoiceNumber, UUID supplierId, UUID purchaseOrderId, int quantityInvoiced,
                       Money unitPrice, Money totalAmount, Money payableAmount, InvoiceStatus status,
                       String rejectionReason, LocalDate dueDate, String submittedBy, java.time.Instant submittedAt,
                       String approvedBy, long version) {

        Invoice toInvoice(List<StatusChange> history, Payment payment) {
            return Invoice.restore(id, invoiceNumber, supplierId, purchaseOrderId, quantityInvoiced, unitPrice,
                    totalAmount, payableAmount, status, rejectionReason, dueDate, submittedBy, submittedAt,
                    approvedBy, version, history, payment);
        }

        Invoice withoutDetails() {
            return toInvoice(List.of(), null);
        }
    }

    private Invoice complete(Row row) {
        List<StatusChange> history = jdbc.sql("SELECT * FROM invoice_status_history WHERE invoice_id = :id ORDER BY id")
                .param("id", row.id())
                .query((rs, n) -> new StatusChange(
                        rs.getString("from_status") == null ? null : InvoiceStatus.valueOf(rs.getString("from_status")),
                        InvoiceStatus.valueOf(rs.getString("to_status")),
                        rs.getString("changed_by"),
                        rs.getString("changed_by_name"),
                        rs.getTimestamp("changed_at").toInstant(),
                        rs.getString("comment")))
                .list();
        Payment payment = jdbc.sql("SELECT * FROM payment WHERE invoice_id = :id")
                .param("id", row.id())
                .query((rs, n) -> new Payment(
                        rs.getObject("id", UUID.class),
                        rs.getObject("invoice_id", UUID.class),
                        Money.of(rs.getBigDecimal("amount")),
                        rs.getObject("paid_date", LocalDate.class),
                        rs.getString("confirmed_by")))
                .optional().orElse(null);
        return row.toInvoice(history, payment);
    }

    private Row mapRow(ResultSet rs, int n) throws SQLException {
        return new Row(
                rs.getObject("id", UUID.class),
                rs.getString("invoice_number"),
                rs.getObject("supplier_id", UUID.class),
                rs.getObject("purchase_order_id", UUID.class),
                rs.getInt("quantity_invoiced"),
                Money.of(rs.getBigDecimal("unit_price")),
                Money.of(rs.getBigDecimal("total_amount")),
                rs.getBigDecimal("payable_amount") == null ? null : Money.of(rs.getBigDecimal("payable_amount")),
                InvoiceStatus.valueOf(rs.getString("status")),
                rs.getString("rejection_reason"),
                rs.getObject("due_date", LocalDate.class),
                rs.getString("submitted_by"),
                rs.getTimestamp("submitted_at").toInstant(),
                rs.getString("approved_by"),
                rs.getLong("version"));
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
