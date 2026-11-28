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
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lsit.invoices.api.rest.dto.DeliveryRequest;
import lsit.invoices.api.rest.dto.DeliveryResponse;
import lsit.invoices.api.rest.dto.PurchaseOrderRequest;
import lsit.invoices.api.rest.dto.PurchaseOrderResponse;
import lsit.invoices.application.CurrentUser;
import lsit.invoices.application.PurchaseOrderService;
import lsit.invoices.application.SupplierService;
import lsit.invoices.core.model.DeliveryRecord;
import lsit.invoices.core.model.Money;
import lsit.invoices.core.model.PurchaseOrder;

@RestController
@RequestMapping("/purchase-orders")
@Tag(name = "Purchase orders and deliveries")
public class PurchaseOrderController {

    private final PurchaseOrderService orders;
    private final SupplierService suppliers;

    public PurchaseOrderController(PurchaseOrderService orders, SupplierService suppliers) {
        this.orders = orders;
        this.suppliers = suppliers;
    }

    @PostMapping
    @PreAuthorize("hasRole('AP_CLERK')")
    @Operation(summary = "Register a purchase order")
    public ResponseEntity<PurchaseOrderResponse> create(@Valid @RequestBody PurchaseOrderRequest request) {
        PurchaseOrder order = orders.create(request.poNumber(), request.supplierId(), request.itemDescription(),
                request.quantityOrdered(), Money.of(request.unitPrice()));
        return ResponseEntity.created(URI.create("/purchase-orders/" + order.id()))
                .body(PurchaseOrderResponse.from(order, suppliers.namesById().get(order.supplierId()), List.of()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPPLIER', 'AP_CLERK', 'FINANCE_MANAGER')")
    @Operation(summary = "List purchase orders", description = "Suppliers only see their own orders.")
    public List<PurchaseOrderResponse> list(CurrentUser user) {
        Map<UUID, String> names = suppliers.namesById();
        return orders.list(user).stream().map(o -> PurchaseOrderResponse.from(o, names.get(o.supplierId()))).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPPLIER', 'AP_CLERK', 'FINANCE_MANAGER')")
    @Operation(summary = "One purchase order with its deliveries")
    public PurchaseOrderResponse get(@PathVariable UUID id, CurrentUser user) {
        PurchaseOrderService.OrderWithDeliveries result = orders.get(id, user);
        return PurchaseOrderResponse.from(result.order(), suppliers.namesById().get(result.order().supplierId()),
                result.deliveries());
    }

    @PostMapping("/{id}/deliveries")
    @PreAuthorize("hasRole('AP_CLERK')")
    @Operation(summary = "Record what the warehouse received")
    public ResponseEntity<DeliveryResponse> recordDelivery(@PathVariable UUID id, @Valid @RequestBody DeliveryRequest request,
                                                           CurrentUser user) {
        DeliveryRecord delivery = orders.recordDelivery(id, request.quantityReceived(), request.receivedAt(), user);
        return ResponseEntity.created(URI.create("/purchase-orders/" + id)).body(DeliveryResponse.from(delivery));
    }
}
