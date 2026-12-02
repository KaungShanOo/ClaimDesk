package com.kaungshanoo.claimdesk.claim;

import com.kaungshanoo.claimdesk.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "claims")
public class Claim {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 20)
    private String reference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id")
    private User customer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ClaimType type;

    @Column(name = "incident_date", nullable = false)
    private LocalDate incidentDate;

    @Column(nullable = false, length = 2000)
    private String description;

    @Column(name = "amount_claimed", nullable = false, precision = 12, scale = 2)
    private BigDecimal amountClaimed;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ClaimStatus status;

    /** The adjuster reviewing the claim, from when review starts; once decided, the one who decided it. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewer_id")
    private User reviewer;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Claim() {
        // for JPA
    }

    public Claim(
            String reference,
            User customer,
            ClaimType type,
            LocalDate incidentDate,
            String description,
            BigDecimal amountClaimed) {
        this.reference = reference;
        this.customer = customer;
        this.type = type;
        this.incidentDate = incidentDate;
        this.description = description;
        this.amountClaimed = amountClaimed;
        this.status = ClaimStatus.SUBMITTED;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public UUID getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public User getCustomer() {
        return customer;
    }

    public ClaimType getType() {
        return type;
    }

    public LocalDate getIncidentDate() {
        return incidentDate;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getAmountClaimed() {
        return amountClaimed;
    }

    public ClaimStatus getStatus() {
        return status;
    }

    /** Null until review starts. */
    public User getReviewer() {
        return reviewer;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** The history entry for the claim being filed. */
    ClaimEvent submittedBy(User customer) {
        return new ClaimEvent(this, null, ClaimStatus.SUBMITTED, null, customer, createdAt);
    }

    /**
     * Moves the claim along the workflow and returns the history entry to save with it.
     * Starting the review makes the actor its reviewer, and only the reviewer may then approve or reject it, so two
     * adjusters never work on the same claim. Rejecting needs a reason, which the customer will see.
     */
    ClaimEvent moveTo(ClaimStatus target, User actor, String note, Instant at) {
        if (!status.canMoveTo(target)) {
            throw new ClaimWorkflowException(
                    "A claim that is %s can't be moved to %s".formatted(label(status), label(target)));
        }
        if (status == ClaimStatus.IN_REVIEW && reviewer != null && !isReviewer(actor)) {
            throw new ClaimWorkflowException(
                    "%s is reviewing this claim. Take it over to decide it yourself.".formatted(reviewer.getFullName()));
        }
        String trimmed = note == null || note.isBlank() ? null : note.trim();
        if (target == ClaimStatus.REJECTED && trimmed == null) {
            // ClaimService turns a missing reason into a field error first; this guards every other caller
            throw new IllegalArgumentException("A rejection needs a reason");
        }
        ClaimEvent event = new ClaimEvent(this, status, target, trimmed, actor, at);
        if (target == ClaimStatus.IN_REVIEW) {
            this.reviewer = actor;
        }
        this.status = target;
        this.updatedAt = at;
        return event;
    }

    /**
     * Another adjuster takes over the review, for example while the reviewer is away. Returns the history entry
     * to save with it: in review to in review, naming whom it was taken from.
     */
    ClaimEvent takeOver(User actor, Instant at) {
        if (status != ClaimStatus.IN_REVIEW) {
            throw new ClaimWorkflowException(
                    "Only a claim in review can be taken over, and this claim is %s".formatted(label(status)));
        }
        if (reviewer != null && isReviewer(actor)) {
            throw new ClaimWorkflowException("You're already reviewing this claim");
        }
        String note = reviewer == null ? null : "Took over the review from " + reviewer.getFullName();
        ClaimEvent event = new ClaimEvent(this, status, status, note, actor, at);
        this.reviewer = actor;
        this.updatedAt = at;
        return event;
    }

    boolean isReviewedBy(UUID userId) {
        return reviewer != null && userId != null && userId.equals(reviewer.getId());
    }

    // The same object, or the same saved user: an actor loaded by id may be a different object than the reviewer
    private boolean isReviewer(User user) {
        return reviewer == user || isReviewedBy(user.getId());
    }

    /** Anyone may start a review; once it has started, only the reviewer may move the claim on. */
    boolean mayBeMovedBy(UUID userId) {
        return status != ClaimStatus.IN_REVIEW || reviewer == null || isReviewedBy(userId);
    }

    /** The customer corrects their claim. Only before review starts; see {@link ClaimStatus#customerCanChange}. */
    void updateDetails(ClaimType type, LocalDate incidentDate, String description, BigDecimal amountClaimed, Instant at) {
        requireCustomerCanChange("A claim can be edited");
        this.type = type;
        this.incidentDate = incidentDate;
        this.description = description;
        this.amountClaimed = amountClaimed;
        this.updatedAt = at;
    }

    /** Throws unless the customer may still change this claim; {@code change} says what they tried to do. */
    void requireCustomerCanChange(String change) {
        if (!status.customerCanChange()) {
            throw new ClaimWorkflowException(
                    "%s only before review starts, and this claim is %s".formatted(change, label(status)));
        }
    }

    private static String label(ClaimStatus status) {
        return status.name().replace('_', ' ').toLowerCase(Locale.ROOT);
    }

    long getVersion() {
        return version;
    }

    /** Only for seeding demo data: places the claim in the past, in any status. */
    void backdateForDemo(ClaimStatus status, Instant submittedAt) {
        this.status = status;
        this.createdAt = submittedAt;
        this.updatedAt = submittedAt;
    }
}
