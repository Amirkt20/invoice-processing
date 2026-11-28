-- Invoice processing: initial schema.
-- The schema is owned by Flyway; the application never creates or changes tables itself.

CREATE TABLE supplier (
    id              UUID PRIMARY KEY,
    name            VARCHAR(200) NOT NULL,
    contact_email   VARCHAR(320),
    gitlab_user_id  VARCHAR(100) UNIQUE          -- GitLab "sub" of the account acting for this supplier
);

CREATE TABLE purchase_order (
    id                UUID PRIMARY KEY,
    po_number         VARCHAR(50)    NOT NULL UNIQUE,
    supplier_id       UUID           NOT NULL REFERENCES supplier (id),
    item_description  VARCHAR(500)   NOT NULL,
    quantity_ordered  INTEGER        NOT NULL CHECK (quantity_ordered > 0),
    unit_price        NUMERIC(19, 2) NOT NULL CHECK (unit_price > 0),
    created_at        TIMESTAMPTZ    NOT NULL
);
CREATE INDEX idx_purchase_order_supplier ON purchase_order (supplier_id);

CREATE TABLE delivery_record (
    id                 UUID PRIMARY KEY,
    purchase_order_id  UUID         NOT NULL REFERENCES purchase_order (id),
    quantity_received  INTEGER      NOT NULL CHECK (quantity_received > 0),
    received_at        DATE         NOT NULL,
    recorded_by        VARCHAR(300) NOT NULL
);
CREATE INDEX idx_delivery_record_order ON delivery_record (purchase_order_id);

CREATE TABLE invoice (
    id                 UUID PRIMARY KEY,
    invoice_number     VARCHAR(100)   NOT NULL,
    supplier_id        UUID           NOT NULL REFERENCES supplier (id),
    purchase_order_id  UUID           NOT NULL REFERENCES purchase_order (id),
    quantity_invoiced  INTEGER        NOT NULL CHECK (quantity_invoiced > 0),
    unit_price         NUMERIC(19, 2) NOT NULL CHECK (unit_price > 0),
    total_amount       NUMERIC(19, 2) NOT NULL,
    payable_amount     NUMERIC(19, 2),
    status             VARCHAR(20)    NOT NULL
                       CHECK (status IN ('SUBMITTED', 'MATCHED', 'MISMATCH', 'APPROVED', 'PAID', 'REJECTED')),
    rejection_reason   VARCHAR(1000),
    due_date           DATE           NOT NULL,
    submitted_by       VARCHAR(300)   NOT NULL,
    submitted_at       TIMESTAMPTZ    NOT NULL,
    approved_by        VARCHAR(300),
    version            BIGINT         NOT NULL DEFAULT 0
);

-- R1 enforced by the database itself, so it also holds when several service instances run at once.
-- Rejected invoices are ignored: a supplier may send a corrected invoice with the same number.
CREATE UNIQUE INDEX uq_invoice_number_active ON invoice (supplier_id, invoice_number) WHERE status <> 'REJECTED';
CREATE UNIQUE INDEX uq_invoice_order_active  ON invoice (purchase_order_id)           WHERE status <> 'REJECTED';

CREATE INDEX idx_invoice_status   ON invoice (status);
CREATE INDEX idx_invoice_supplier ON invoice (supplier_id);
CREATE INDEX idx_invoice_submitted_at ON invoice (submitted_at DESC);

CREATE TABLE payment (
    id            UUID PRIMARY KEY,
    invoice_id    UUID           NOT NULL UNIQUE REFERENCES invoice (id),  -- one payment per invoice, last guard against double payment
    amount        NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    paid_date     DATE           NOT NULL,
    confirmed_by  VARCHAR(300)   NOT NULL
);

-- Append only. The application has no update or delete statement for this table.
CREATE TABLE invoice_status_history (
    id               BIGSERIAL PRIMARY KEY,
    invoice_id       UUID          NOT NULL REFERENCES invoice (id),
    from_status      VARCHAR(20),
    to_status        VARCHAR(20)   NOT NULL,
    changed_by       VARCHAR(300)  NOT NULL,
    changed_by_name  VARCHAR(300),
    changed_at       TIMESTAMPTZ   NOT NULL,
    comment          VARCHAR(2000)
);
CREATE INDEX idx_history_invoice ON invoice_status_history (invoice_id, id);
