-- Removing a document is recorded in the history too
ALTER TABLE claim_events DROP CONSTRAINT claim_events_kind_check;
ALTER TABLE claim_events ADD CONSTRAINT claim_events_kind_check
    CHECK (kind IN ('STATUS_CHANGED', 'TAKEN_OVER', 'EDITED', 'DOCUMENT_ADDED', 'DOCUMENT_REMOVED'));
