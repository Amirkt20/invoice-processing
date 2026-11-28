package lsit.invoices.api.rest.dto;

import java.util.Set;
import java.util.UUID;

import lsit.invoices.core.model.Role;

/** Who am I? Safe replacement for the /user debug endpoint of the live coding: no tokens, no raw claims. */
public record MeResponse(String name, String gitlabUserId, Set<Role> roles, UUID supplierId, String supplierName) {
}
