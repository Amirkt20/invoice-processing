package lsit.invoices.core.model;

/**
 * The three human roles of the process. Roles are not stored in our database:
 * they come from GitLab group membership at login (see infrastructure.security).
 */
public enum Role {
    SUPPLIER,
    AP_CLERK,
    FINANCE_MANAGER
}
