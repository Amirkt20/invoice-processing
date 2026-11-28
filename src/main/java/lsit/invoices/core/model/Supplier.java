package lsit.invoices.core.model;

import java.util.UUID;

/**
 * A company that sells to us. gitlabUserId links one GitLab account (its stable "sub")
 * to the company, so that a supplier user only ever sees the invoices of their own company.
 */
public record Supplier(UUID id, String name, String contactEmail, String gitlabUserId) {

    public Supplier withGitlabUserId(String newGitlabUserId) {
        return new Supplier(id, name, contactEmail, newGitlabUserId);
    }
}
