-- The history records more than status changes: edits and new documents too. Those keep the status, so
-- to_status is the claim's status at the time.
ALTER TABLE claim_events ADD COLUMN kind VARCHAR(20) NOT NULL DEFAULT 'STATUS_CHANGED'
    CHECK (kind IN ('STATUS_CHANGED', 'TAKEN_OVER', 'EDITED', 'DOCUMENT_ADDED'));
ALTER TABLE claim_events ALTER COLUMN kind DROP DEFAULT;

-- Take-overs were the only entries that kept the status
UPDATE claim_events SET kind = 'TAKEN_OVER' WHERE from_status = to_status;
