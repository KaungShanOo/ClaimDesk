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
import java.time.Instant;
import java.util.UUID;

/**
 * One entry in a claim's history: a status change, a take-over, an edit or a new document, who made it, and a note
 * (why, what changed, or which file). Never changed once written.
 */
@Entity
@Table(name = "claim_events")
public class ClaimEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ClaimEventKind kind;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "claim_id")
    private Claim claim;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 20)
    private ClaimStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 20)
    private ClaimStatus toStatus;

    @Column(length = 1000)
    private String note;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id")
    private User actor;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ClaimEvent() {
        // for JPA
    }

    ClaimEvent(
            ClaimEventKind kind, Claim claim, ClaimStatus fromStatus, ClaimStatus toStatus, String note, User actor,
            Instant at) {
        this.kind = kind;
        this.claim = claim;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.note = note;
        this.actor = actor;
        this.createdAt = at;
    }

    public UUID getId() {
        return id;
    }

    public ClaimEventKind getKind() {
        return kind;
    }

    public ClaimStatus getFromStatus() {
        return fromStatus;
    }

    public ClaimStatus getToStatus() {
        return toStatus;
    }

    /** An adjuster taking over a review from another. Internal, so customers don't see it. */
    public boolean isTakeOver() {
        return kind == ClaimEventKind.TAKEN_OVER;
    }

    Claim getClaim() {
        return claim;
    }

    public String getNote() {
        return note;
    }

    public User getActor() {
        return actor;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
