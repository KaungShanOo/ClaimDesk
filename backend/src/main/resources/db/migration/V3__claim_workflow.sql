-- Optimistic locking: each update bumps the version, so two adjusters can't overwrite each other's decision
ALTER TABLE claims ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- Every status change, including the original submission, in order
CREATE TABLE claim_events (
    id          UUID PRIMARY KEY,
    claim_id    UUID          NOT NULL REFERENCES claims (id),
    from_status VARCHAR(20)   CHECK (from_status IN ('SUBMITTED', 'IN_REVIEW', 'APPROVED', 'REJECTED')),
    to_status   VARCHAR(20)   NOT NULL CHECK (to_status IN ('SUBMITTED', 'IN_REVIEW', 'APPROVED', 'REJECTED')),
    note        VARCHAR(1000),
    actor_id    UUID          NOT NULL REFERENCES users (id),
    created_at  TIMESTAMPTZ   NOT NULL
);

CREATE INDEX claim_events_claim_created_idx ON claim_events (claim_id, created_at);

-- Claims from before this migration get their submission event
INSERT INTO claim_events (id, claim_id, from_status, to_status, actor_id, created_at)
SELECT gen_random_uuid(), id, NULL, 'SUBMITTED', customer_id, created_at FROM claims;
