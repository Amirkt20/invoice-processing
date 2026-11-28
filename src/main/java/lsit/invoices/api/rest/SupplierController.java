package lsit.invoices.api.rest;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lsit.invoices.api.rest.dto.LinkGitlabUserRequest;
import lsit.invoices.api.rest.dto.SupplierRequest;
import lsit.invoices.api.rest.dto.SupplierResponse;
import lsit.invoices.application.SupplierService;
import lsit.invoices.core.model.Supplier;

/** Supplier master data, kept by the buyer's AP team. */
@RestController
@RequestMapping("/suppliers")
@Tag(name = "Suppliers")
public class SupplierController {

    private final SupplierService suppliers;

    public SupplierController(SupplierService suppliers) {
        this.suppliers = suppliers;
    }

    @PostMapping
    @PreAuthorize("hasRole('AP_CLERK')")
    @Operation(summary = "Register a supplier company (optionally linked to a GitLab user)")
    public ResponseEntity<SupplierResponse> create(@Valid @RequestBody SupplierRequest request) {
        Supplier s = suppliers.create(request.name(), request.contactEmail(), request.gitlabUserId());
        return ResponseEntity.created(URI.create("/suppliers/" + s.id())).body(SupplierResponse.from(s));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('AP_CLERK', 'FINANCE_MANAGER')")
    @Operation(summary = "List supplier companies")
    public List<SupplierResponse> list() {
        return suppliers.list().stream().map(SupplierResponse::from).toList();
    }

    @PutMapping("/{id}/gitlab-user")
    @PreAuthorize("hasRole('AP_CLERK')")
    @Operation(summary = "Link the GitLab user that acts for this supplier (the 'sub' shown by GET /me)")
    public SupplierResponse link(@PathVariable UUID id, @Valid @RequestBody LinkGitlabUserRequest request) {
        return SupplierResponse.from(suppliers.linkGitlabUser(id, request.gitlabUserId()));
    }
}
