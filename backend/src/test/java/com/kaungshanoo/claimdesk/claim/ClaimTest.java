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
    final User colleague = new User("kim@example.com", "hash", "Kim", Role.ADJUSTER);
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

    @Test
    void startingTheReviewMakesTheAdjusterItsReviewer() {
        Claim claim = newClaim();
        assertThat(claim.getReviewer()).isNull();

        claim.moveTo(ClaimStatus.IN_REVIEW, adjuster, null, at);

        assertThat(claim.getReviewer()).isSameAs(adjuster);
    }

    @Test
    void onlyTheReviewerCanDecide() {
        Claim claim = newClaim();
        claim.moveTo(ClaimStatus.IN_REVIEW, adjuster, null, at);

        assertThatThrownBy(() -> claim.moveTo(ClaimStatus.APPROVED, colleague, null, at))
                .isInstanceOf(ClaimWorkflowException.class)
                .hasMessage("Sam is reviewing this claim. Take it over to decide it yourself.");
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.IN_REVIEW);

        claim.moveTo(ClaimStatus.APPROVED, adjuster, null, at);
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.APPROVED);
        assertThat(claim.getReviewer()).isSameAs(adjuster);
    }

    @Test
    void takingOverMakesAnotherAdjusterTheReviewerAndSaysFromWhom() {
        Claim claim = newClaim();
        claim.moveTo(ClaimStatus.IN_REVIEW, adjuster, null, at);

        ClaimEvent event = claim.takeOver(colleague, at.plusSeconds(60));

        assertThat(claim.getReviewer()).isSameAs(colleague);
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.IN_REVIEW);
        assertThat(claim.getUpdatedAt()).isEqualTo(at.plusSeconds(60));
        assertThat(event.isTakeOver()).isTrue();
        assertThat(event.getActor()).isSameAs(colleague);
        assertThat(event.getNote()).isEqualTo("Took over the review from Sam");

        claim.moveTo(ClaimStatus.REJECTED, colleague, "Not covered", at);
        assertThat(claim.getStatus()).isEqualTo(ClaimStatus.REJECTED);
    }

    @Test
    void onlyAClaimInReviewCanBeTakenOver() {
        Claim claim = newClaim();
        assertThatThrownBy(() -> claim.takeOver(colleague, at))
                .isInstanceOf(ClaimWorkflowException.class)
                .hasMessage("Only a claim in review can be taken over, and this claim is submitted");

        claim.moveTo(ClaimStatus.IN_REVIEW, adjuster, null, at);
        assertThatThrownBy(() -> claim.takeOver(adjuster, at))
                .isInstanceOf(ClaimWorkflowException.class)
                .hasMessage("You're already reviewing this claim");

        claim.moveTo(ClaimStatus.APPROVED, adjuster, null, at);
        assertThatThrownBy(() -> claim.takeOver(colleague, at)).isInstanceOf(ClaimWorkflowException.class);
        assertThat(claim.getReviewer()).isSameAs(adjuster);
    }

    @Test
    void editingRecordsWhatChanged() {
        Claim claim = newClaim();

        ClaimEvent event = claim.updateDetails(ClaimType.TRAVEL, LocalDate.of(2026, 11, 27),
                "Rear-ended at a red light on the way to work.", new BigDecimal("1600"), customer, at).orElseThrow();

        assertThat(event.getKind()).isEqualTo(ClaimEventKind.EDITED);
        assertThat(event.getFromStatus()).isEqualTo(ClaimStatus.SUBMITTED);
        assertThat(event.getToStatus()).isEqualTo(ClaimStatus.SUBMITTED);
        assertThat(event.getActor()).isSameAs(customer);
        assertThat(event.getCreatedAt()).isEqualTo(at);
        assertThat(event.getNote()).isEqualTo("""
                Type: auto → travel
                Incident date: Nov 28, 2026 → Nov 27, 2026
                Amount claimed: $1,450.00 → $1,600.00""");
        assertThat(event.isTakeOver()).isFalse();
        assertThat(claim.getType()).isEqualTo(ClaimType.TRAVEL);
        assertThat(claim.getUpdatedAt()).isEqualTo(at);
    }

    @Test
    void savingAnEditThatChangesNothingRecordsNothing() {
        Claim claim = newClaim();
        Instant before = claim.getUpdatedAt();

        // 1450 and 1450.00 are the same amount
        assertThat(claim.updateDetails(ClaimType.AUTO, LocalDate.of(2026, 11, 28),
                "Rear-ended at a red light on the way to work.", new BigDecimal("1450"), customer, at)).isEmpty();
        assertThat(claim.getUpdatedAt()).isEqualTo(before);

        ClaimEvent event = claim.updateDetails(ClaimType.AUTO, LocalDate.of(2026, 11, 28),
                "Rear-ended at a red light on the way to work, at low speed.", new BigDecimal("1450"), customer, at)
                .orElseThrow();
        assertThat(event.getNote()).isEqualTo("Description changed");
    }

    @Test
    void addingADocumentNotesItsFileName() {
        Claim claim = newClaim();
        claim.moveTo(ClaimStatus.IN_REVIEW, adjuster, null, at);

        ClaimEvent event = claim.documentAdded(customer, "police-report.pdf", at);

        assertThat(event.getKind()).isEqualTo(ClaimEventKind.DOCUMENT_ADDED);
        assertThat(event.getToStatus()).isEqualTo(ClaimStatus.IN_REVIEW);
        assertThat(event.getNote()).isEqualTo("police-report.pdf");
        assertThat(event.getActor()).isSameAs(customer);
    }

    @Test
    void removingADocumentNotesItsFileName() {
        ClaimEvent event = newClaim().documentRemoved(customer, "old-quote.pdf", at);

        assertThat(event.getKind()).isEqualTo(ClaimEventKind.DOCUMENT_REMOVED);
        assertThat(event.getToStatus()).isEqualTo(ClaimStatus.SUBMITTED);
        assertThat(event.getNote()).isEqualTo("old-quote.pdf");
        assertThat(event.getActor()).isSameAs(customer);
    }
}
