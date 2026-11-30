package com.kaungshanoo.claimdesk.claim;

import static com.kaungshanoo.claimdesk.claim.ClaimStatus.APPROVED;
import static com.kaungshanoo.claimdesk.claim.ClaimStatus.IN_REVIEW;
import static com.kaungshanoo.claimdesk.claim.ClaimStatus.REJECTED;
import static com.kaungshanoo.claimdesk.claim.ClaimStatus.SUBMITTED;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ClaimStatusTest {

    @ParameterizedTest(name = "{0} -> {1}: {2}")
    @CsvSource({
        "SUBMITTED, IN_REVIEW, true",
        "SUBMITTED, APPROVED,  false",
        "SUBMITTED, REJECTED,  false",
        "IN_REVIEW, APPROVED,  true",
        "IN_REVIEW, REJECTED,  true",
        "IN_REVIEW, SUBMITTED, false",
        "APPROVED,  REJECTED,  false",
        "APPROVED,  IN_REVIEW, false",
        "REJECTED,  APPROVED,  false",
        "REJECTED,  IN_REVIEW, false",
    })
    void onlyForwardMovesAreAllowed(ClaimStatus from, ClaimStatus to, boolean allowed) {
        assertThat(from.canMoveTo(to)).isEqualTo(allowed);
    }

    @ParameterizedTest
    @CsvSource({"APPROVED", "REJECTED"})
    void decisionsAreFinal(ClaimStatus status) {
        assertThat(status.next()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"SUBMITTED", "IN_REVIEW", "APPROVED", "REJECTED"})
    void noStatusMovesToItself(ClaimStatus status) {
        assertThat(status.canMoveTo(status)).isFalse();
        assertThat(status.next()).doesNotContain(status, SUBMITTED);
        assertThat(SUBMITTED.next()).containsExactly(IN_REVIEW);
        assertThat(IN_REVIEW.next()).containsExactlyInAnyOrder(APPROVED, REJECTED);
    }
}
