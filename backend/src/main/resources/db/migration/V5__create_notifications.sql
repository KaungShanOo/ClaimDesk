-- Transactional outbox for emails. A notification is written in the same transaction as the change it reports,
-- so it exists if and only if that change was committed. A background job sends pending rows and retries failures.
CREATE TABLE notifications (
    id              UUID PRIMARY KEY,
    recipient       VARCHAR(255)  NOT NULL,
    subject         VARCHAR(255)  NOT NULL,
    body            VARCHAR(5000) NOT NULL,
    status          VARCHAR(20)   NOT NULL CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    attempts        INT           NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ   NOT NULL,
    last_error      VARCHAR(1000),
    created_at      TIMESTAMPTZ   NOT NULL,
    sent_at         TIMESTAMPTZ
);

-- The sender's query: pending rows that are due, oldest first
CREATE INDEX notifications_due_idx ON notifications (next_attempt_at) WHERE status = 'PENDING';
