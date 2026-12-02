package com.kaungshanoo.claimdesk.claim;

import com.kaungshanoo.claimdesk.user.User;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sample claims in every status, so the demo adjusters have a realistic queue to work through. One claim in review
 * belongs to the second adjuster, so the first sees a claim someone else is reviewing and can take it over.
 */
@Component
public class DemoClaims {

    private final ClaimRepository claims;
    private final ClaimEventRepository events;
    private final ClaimService service;

    public DemoClaims(ClaimRepository claims, ClaimEventRepository events, ClaimService service) {
        this.claims = claims;
        this.events = events;
        this.service = service;
    }

    @Transactional
    public void seedFor(User customer, User adjuster, User secondAdjuster) {
        if (claims.existsByCustomerId(customer.getId())) {
            return;
        }
        LocalDate today = LocalDate.now();
        add(customer, null, ClaimType.AUTO, today.minusDays(3), "1450.00", ClaimStatus.SUBMITTED,
                "Rear-ended at a red light on the way to work. Rear bumper and tail light need replacing.");
        add(customer, adjuster, ClaimType.TRAVEL, today.minusDays(12), "620.50", ClaimStatus.IN_REVIEW,
                "Checked bag lost on a connecting flight and never returned. Receipts for replacement clothes attached.");
        add(customer, secondAdjuster, ClaimType.PROPERTY, today.minusDays(30), "3200.00", ClaimStatus.IN_REVIEW,
                "A burst pipe in the kitchen flooded the floor overnight and damaged the cabinets.");
        add(customer, adjuster, ClaimType.HEALTH, today.minusDays(45), "880.00", ClaimStatus.APPROVED,
                "Emergency room visit and X-ray after a sprained ankle while hiking.");
        add(customer, adjuster, ClaimType.AUTO, today.minusDays(60), "5400.00", ClaimStatus.REJECTED,
                "Engine failure on the highway. The car was towed to a garage for repairs.");
    }

    private void add(
            User customer, User reviewer, ClaimType type, LocalDate date, String amount, ClaimStatus status, String description) {
        var claim = new Claim(service.nextReference(), customer, type, date, description, new BigDecimal(amount));
        // Submitted the day after the incident, so dates in the demo read naturally
        Instant submitted = date.plusDays(1).atTime(10, 0).toInstant(ZoneOffset.UTC);
        claim.backdateForDemo(ClaimStatus.SUBMITTED, submitted);
        claims.save(claim);
        events.save(claim.submittedBy(customer));

        // Walk the claim through the real workflow, a few days apart, so its history is consistent
        Instant at = submitted;
        if (status != ClaimStatus.SUBMITTED) {
            at = at.plus(Duration.ofDays(1));
            events.save(claim.moveTo(ClaimStatus.IN_REVIEW, reviewer, null, at));
        }
        if (status == ClaimStatus.APPROVED) {
            at = at.plus(Duration.ofDays(3));
            events.save(claim.moveTo(status, reviewer, "Receipts check out. Approved in full.", at));
        } else if (status == ClaimStatus.REJECTED) {
            at = at.plus(Duration.ofDays(3));
            events.save(claim.moveTo(status, reviewer,
                    "Mechanical breakdown isn't covered by this policy; only accident damage is.", at));
        }
    }
}
