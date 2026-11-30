-- Human-friendly claim numbers (CLM-000001), separate from the UUID primary key
CREATE SEQUENCE claim_reference_seq;

CREATE TABLE claims (
    id             UUID PRIMARY KEY,
    reference      VARCHAR(20)    NOT NULL UNIQUE,
    customer_id    UUID           NOT NULL REFERENCES users (id),
    type           VARCHAR(20)    NOT NULL CHECK (type IN ('AUTO', 'PROPERTY', 'TRAVEL', 'HEALTH')),
    incident_date  DATE           NOT NULL,
    description    VARCHAR(2000)  NOT NULL,
    amount_claimed NUMERIC(12, 2) NOT NULL CHECK (amount_claimed > 0),
    status         VARCHAR(20)    NOT NULL CHECK (status IN ('SUBMITTED', 'IN_REVIEW', 'APPROVED', 'REJECTED')),
    created_at     TIMESTAMPTZ    NOT NULL,
    updated_at     TIMESTAMPTZ    NOT NULL
);

-- A customer's own claims, newest first
CREATE INDEX claims_customer_created_idx ON claims (customer_id, created_at DESC);
-- The adjuster queue, filtered by status, newest first
CREATE INDEX claims_status_created_idx ON claims (status, created_at DESC);
