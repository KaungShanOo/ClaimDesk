package com.kaungshanoo.claimdesk.claim;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.kaungshanoo.claimdesk.user.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;

public final class ClaimDtos {

    private ClaimDtos() {}

    /** A new claim, or the corrected details of one that hasn't been reviewed yet. */
    public record CreateClaimRequest(
            @NotNull ClaimType type,
            @NotNull @PastOrPresent(message = "must be today or earlier") LocalDate incidentDate,
            @NotBlank @Size(min = 20, max = 2000, message = "must be between 20 and 2000 characters") String description,
            @NotNull
                    @DecimalMin(value = "0.01", message = "must be greater than 0")
                    @DecimalMax(value = "1000000.00", message = "must be at most 1,000,000")
                    @Digits(integer = 7, fraction = 2, message = "must have at most 2 decimal places")
                    BigDecimal amountClaimed) {}

    public record CustomerSummary(UUID id, String fullName, String email) {}

    public record ReviewerSummary(UUID id, String fullName) {}

    public record ClaimResponse(
            UUID id,
            String reference,
            ClaimType type,
            ClaimStatus status,
            LocalDate incidentDate,
            String description,
            BigDecimal amountClaimed,
            CustomerSummary customer,
            @Schema(description = "The adjuster reviewing the claim, or who decided it; null until review starts")
                    ReviewerSummary reviewer,
            Instant createdAt,
            Instant updatedAt) {

        static ClaimResponse from(Claim claim) {
            var c = claim.getCustomer();
            var r = claim.getReviewer();
            return new ClaimResponse(
                    claim.getId(),
                    claim.getReference(),
                    claim.getType(),
                    claim.getStatus(),
                    claim.getIncidentDate(),
                    claim.getDescription(),
                    claim.getAmountClaimed(),
                    new CustomerSummary(c.getId(), c.getFullName(), c.getEmail()),
                    r == null ? null : new ReviewerSummary(r.getId(), r.getFullName()),
                    claim.getCreatedAt(),
                    claim.getUpdatedAt());
        }
    }

    public record TransitionRequest(
            @NotNull ClaimStatus status,
            @Size(max = 1000, message = "must be at most 1000 characters") String note) {}

    public record ActorSummary(String fullName, Role role) {}

    public record ClaimEventResponse(
            UUID id,
            @Schema(description = "What happened. Only `STATUS_CHANGED` changes the status: the others keep it, so "
                            + "`fromStatus` and `toStatus` are both the status at the time")
                    ClaimEventKind kind,
            ClaimStatus fromStatus,
            ClaimStatus toStatus,
            @Schema(description = "A status change's reason, what an edit changed (one change per line), or the "
                            + "file name of a document added or removed")
                    String note,
            ActorSummary actor,
            Instant at) {
        static ClaimEventResponse from(ClaimEvent event) {
            var actor = event.getActor();
            return new ClaimEventResponse(
                    event.getId(),
                    event.getKind(),
                    event.getFromStatus(),
                    event.getToStatus(),
                    event.getNote(),
                    new ActorSummary(actor.getFullName(), actor.getRole()),
                    event.getCreatedAt());
        }
    }

    /**
     * One claim with its full history, plus what the viewer may do with it, so the UI doesn't duplicate the
     * workflow rules: {@code nextStatuses} the statuses they may move it to (always empty for customers, and for
     * adjusters other than the reviewer once review starts), {@code canTakeOver} whether they may take the review
     * over from another adjuster, and {@code editable} whether they may edit or delete it and remove its documents
     * (only its customer, before review starts).
     */
    public record ClaimDetailResponse(
            @JsonUnwrapped ClaimResponse claim,
            List<ClaimEventResponse> history,
            List<AttachmentDtos.AttachmentResponse> documents,
            Set<ClaimStatus> nextStatuses,
            boolean canTakeOver,
            boolean editable) {}

    /**
     * The adjuster queue at a glance: new claims waiting for an adjuster, claims in review, and how many new
     * claims have waited longer than {@code waitingAlertDays} days.
     */
    public record QueueSummary(long submitted, long inReview, long waitingTooLong, int waitingAlertDays) {}

    /** A page of results in a stable shape, rather than serializing Spring's Page directly. */
    public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {
        static <T> PageResponse<T> from(Page<T> page) {
            return new PageResponse<>(
                    page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
        }
    }
}
