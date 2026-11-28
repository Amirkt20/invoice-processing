package lsit.invoices.api.rest.dto;

import java.util.UUID;

import lsit.invoices.core.model.Supplier;

public record SupplierResponse(UUID id, String name, String contactEmail, String gitlabUserId) {

    public static SupplierResponse from(Supplier s) {
        return new SupplierResponse(s.id(), s.name(), s.contactEmail(), s.gitlabUserId());
    }
}
