package com.kaungshanoo.claimdesk.claim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kaungshanoo.claimdesk.user.Role;
import com.kaungshanoo.claimdesk.user.User;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ClaimTest {

    final User customer = new User("ana@example.com", "hash", "Ana", Role.CUSTOMER);
    final User adjuster = new User("sam@example.com", "hash", "Sam", Role.ADJUSTER);
    final Instant at = Instant.parse("2026-11-30T09:00:00Z");

    Claim newClaim() {
        return new Claim("CLM-000001", customer, ClaimType.AUTO, LocalDate.of(2026, 11, 28),
                "Rear-ended at a red light on the way to work.", new BigDecimal("1450.00"));
    }

    @Test
    void movingAClaimRecordsWhoDidItAndWhen() {
        Claim claim = newClaim();

        ClaimEvent event = claim.moveTo(ClaimStatus.IN_REVIEW, adjuster, "  Looking into it  ", at);

        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.IN_REVIEW);
        assertThat(claim.getUpdatedAt()).isEqualTo(at);
        assertThat(event.getFromStatus()).isEqualTo(ClaimStatus.SUBMITTED);
        assertThat(event.getToStatus()).isEqualTo(ClaimStatus.IN_REVIEW);
        assertThat(event.getNote()).isEqualTo("Looking into it");
        assertThat(event.getActor()).isSameAs(adjuster);
        assertThat(event.getCreatedAt()).isEqualTo(at);
    }

    @Test
    void aBlankNoteIsStoredAsNoNote() {
        assertThat(newClaim().moveTo(ClaimStatus.IN_REVIEW, adjuster, "   ", at).getNote()).isNull();
    }

    @Test
    void skippingReviewIsRefusedAndLeavesTheClaimUnchanged() {
        Claim claim = newClaim();

        assertThatThrownBy(() -> claim.moveTo(ClaimStatus.APPROVED, adjuster, null, at))
                .isInstanceOf(ClaimWorkflowException.class)
                .hasMessage("A claim that is submitted can't be moved to approved");
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.SUBMITTED);
    }

    @Test
    void rejectingNeedsAReason() {
        Claim claim = newClaim();
        claim.moveTo(ClaimStatus.IN_REVIEW, adjuster, null, at);

        assertThatThrownBy(() -> claim.moveTo(ClaimStatus.REJECTED, adjuster, " ", at))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.IN_REVIEW);
    }
}
