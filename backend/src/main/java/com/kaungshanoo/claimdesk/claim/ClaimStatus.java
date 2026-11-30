package com.kaungshanoo.claimdesk.claim;

/** Every new claim starts as SUBMITTED; adjusters move it on from there. */
public enum ClaimStatus {
    SUBMITTED,
    IN_REVIEW,
    APPROVED,
    REJECTED
}
