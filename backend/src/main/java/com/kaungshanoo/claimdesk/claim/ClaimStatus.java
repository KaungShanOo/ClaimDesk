package com.kaungshanoo.claimdesk.claim;

import java.util.Set;

/**
 * The claim workflow: SUBMITTED → IN_REVIEW → APPROVED or REJECTED. Approved and rejected claims are final.
 */
public enum ClaimStatus {
    SUBMITTED,
    IN_REVIEW,
    APPROVED,
    REJECTED;

    /** The statuses this one can move to. */
    public Set<ClaimStatus> next() {
        return switch (this) {
            case SUBMITTED -> Set.of(IN_REVIEW);
            case IN_REVIEW -> Set.of(APPROVED, REJECTED);
            case APPROVED, REJECTED -> Set.of();
        };
    }

    public boolean canMoveTo(ClaimStatus target) {
        return next().contains(target);
    }

    /**
     * Whether the customer may still edit or delete the claim and remove its documents: only until an adjuster
     * starts the review, so nothing an adjuster is looking at changes under them.
     */
    public boolean customerCanChange() {
        return this == SUBMITTED;
    }
}
