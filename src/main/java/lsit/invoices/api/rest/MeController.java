package lsit.invoices.api.rest;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lsit.invoices.api.rest.dto.MeResponse;
import lsit.invoices.application.CurrentUser;
import lsit.invoices.application.SupplierService;
import lsit.invoices.core.model.Supplier;

@RestController
@Tag(name = "Me")
public class MeController {

    private final SupplierService suppliers;

    public MeController(SupplierService suppliers) {
        this.suppliers = suppliers;
    }

    @GetMapping("/me")
    @Operation(summary = "The logged in user, the roles from GitLab and the linked supplier company")
    public MeResponse me(CurrentUser user) {
        Supplier supplier = suppliers.findFor(user).orElse(null);
        return new MeResponse(user.name(), user.gitlabSubject(), user.roles(),
                supplier == null ? null : supplier.id(), supplier == null ? null : supplier.name());
    }
}
