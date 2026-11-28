package lsit.invoices.infrastructure.demo;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lsit.invoices.core.model.DeliveryRecord;
import lsit.invoices.core.model.Money;
import lsit.invoices.core.model.PurchaseOrder;
import lsit.invoices.core.model.Supplier;
import lsit.invoices.core.repository.PurchaseOrderRepository;
import lsit.invoices.core.repository.SupplierRepository;

/**
 * Loads the demo cases of the plan (section 9) into an empty database.
 * Runs only when app.demo-data.enabled=true and only if there are no suppliers yet,
 * so restarting the service never creates the data twice.
 * The ids are fixed so that demo scripts and tests can refer to them.
 */
@Component
@ConditionalOnProperty(name = "app.demo-data.enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    public static final UUID SUPPLIER_A = id(1);
    public static final UUID SUPPLIER_B = id(2);
    public static final UUID PO_1001 = id(1001);
    public static final UUID PO_1002 = id(1002);
    public static final UUID PO_1003 = id(1003);
    public static final UUID PO_1004 = id(1004);
    public static final UUID PO_1005 = id(1005);
    public static final UUID PO_2001 = id(2001);

    private final SupplierRepository suppliers;
    private final PurchaseOrderRepository orders;
    private final Clock clock;
    private final String supplierAGitlabId;
    private final String supplierBGitlabId;

    public DemoDataSeeder(SupplierRepository suppliers, PurchaseOrderRepository orders, Clock clock,
                          @Value("${app.demo-data.supplier-a-gitlab-id:}") String supplierAGitlabId,
                          @Value("${app.demo-data.supplier-b-gitlab-id:}") String supplierBGitlabId) {
        this.suppliers = suppliers;
        this.orders = orders;
        this.clock = clock;
        this.supplierAGitlabId = supplierAGitlabId;
        this.supplierBGitlabId = supplierBGitlabId;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!suppliers.findAll().isEmpty()) {
            return;
        }
        suppliers.save(new Supplier(SUPPLIER_A, "Textile Supplies B.V.", "billing@textile.example", blankToNull(supplierAGitlabId)));
        suppliers.save(new Supplier(SUPPLIER_B, "Outdoor Wear GmbH", "invoices@outdoor.example", blankToNull(supplierBGitlabId)));

        order(PO_1001, "PO-1001", SUPPLIER_A, "Shirts", 500, "10.00", 500);   // everything correct
        order(PO_1002, "PO-1002", SUPPLIER_A, "Jackets", 200, "40.00", 200);  // supplier will bill a wrong price
        order(PO_1003, "PO-1003", SUPPLIER_A, "Shirts", 500, "10.00", 480);   // less delivered than billed
        order(PO_1004, "PO-1004", SUPPLIER_A, "Coats", 100, "80.00", 100);    // above the approval limit
        order(PO_1005, "PO-1005", SUPPLIER_A, "Jackets", 100, "30.00", 80);   // partial delivery
        order(PO_2001, "PO-2001", SUPPLIER_B, "Rain jackets", 50, "60.00", 50); // other supplier (access test)
        log.info("Demo data loaded: 2 suppliers, 6 purchase orders");
    }

    private void order(UUID id, String number, UUID supplier, String item, int ordered, String price, int delivered) {
        orders.save(new PurchaseOrder(id, number, supplier, item, ordered, Money.euro(price), Instant.now(clock)));
        orders.saveDelivery(new DeliveryRecord(UUID.randomUUID(), id, delivered, LocalDate.now(clock), "demo-data"));
    }

    private static UUID id(long n) {
        return new UUID(0L, n);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
