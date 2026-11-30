-- Documents customers attach to a claim. Files live in object storage (S3); this table holds their metadata.
CREATE TABLE attachments (
    id           UUID PRIMARY KEY,
    claim_id     UUID         NOT NULL REFERENCES claims (id),
    uploaded_by  UUID         NOT NULL REFERENCES users (id),
    file_name    VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    size_bytes   BIGINT       NOT NULL CHECK (size_bytes > 0),
    storage_key  VARCHAR(300) NOT NULL UNIQUE,
    -- PENDING: upload link issued; AVAILABLE: uploaded and verified; REJECTED: failed verification and deleted
    status       VARCHAR(20)  NOT NULL CHECK (status IN ('PENDING', 'AVAILABLE', 'REJECTED')),
    created_at   TIMESTAMPTZ  NOT NULL
);

CREATE INDEX attachments_claim_idx ON attachments (claim_id, created_at);
