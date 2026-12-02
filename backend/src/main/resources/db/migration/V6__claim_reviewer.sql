-- The adjuster reviewing a claim: set when review starts, changed only by taking it over, and kept once the
-- claim is decided as the adjuster who decided it. Only they may approve or reject it.
ALTER TABLE claims ADD COLUMN reviewer_id UUID REFERENCES users (id);

-- Claims already in review or decided: the adjuster who last started the review
UPDATE claims c
SET reviewer_id = (
    SELECT e.actor_id FROM claim_events e
    WHERE e.claim_id = c.id AND e.to_status = 'IN_REVIEW'
    ORDER BY e.created_at DESC
    LIMIT 1)
WHERE c.status <> 'SUBMITTED';

-- The queue's "Mine" filter
CREATE INDEX claims_reviewer_idx ON claims (reviewer_id);
