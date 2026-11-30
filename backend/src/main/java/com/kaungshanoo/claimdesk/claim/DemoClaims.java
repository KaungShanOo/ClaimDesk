package com.kaungshanoo.claimdesk.claim;

import com.kaungshanoo.claimdesk.user.User;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Sample claims in every status, so the demo adjuster has a realistic queue to work through. */
@Component
public class DemoClaims {

    private final ClaimRepository claims;
    private final ClaimService service;

    public DemoClaims(ClaimRepository claims, ClaimService service) {
        this.claims = claims;
        this.service = service;
    }

    @Transactional
    public void seedFor(User customer) {
        if (claims.existsByCustomerId(customer.getId())) {
            return;
        }
        LocalDate today = LocalDate.now();
        add(customer, ClaimType.AUTO, today.minusDays(3), "1450.00", ClaimStatus.SUBMITTED,
                "Rear-ended at a red light on the way to work. Rear bumper and tail light need replacing.");
        add(customer, ClaimType.TRAVEL, today.minusDays(12), "620.50", ClaimStatus.IN_REVIEW,
                "Checked bag lost on a connecting flight and never returned. Receipts for replacement clothes attached.");
        add(customer, ClaimType.PROPERTY, today.minusDays(30), "3200.00", ClaimStatus.IN_REVIEW,
                "A burst pipe in the kitchen flooded the floor overnight and damaged the cabinets.");
        add(customer, ClaimType.HEALTH, today.minusDays(45), "880.00", ClaimStatus.APPROVED,
                "Emergency room visit and X-ray after a sprained ankle while hiking.");
        add(customer, ClaimType.AUTO, today.minusDays(60), "5400.00", ClaimStatus.REJECTED,
                "Engine failure on the highway. The car was towed to a garage for repairs.");
    }

    private void add(
            User customer, ClaimType type, LocalDate date, String amount, ClaimStatus status, String description) {
        var claim = new Claim(service.nextReference(), customer, type, date, description, new BigDecimal(amount));
        // Submitted the day after the incident, so dates in the demo read naturally
        claim.backdateForDemo(status, date.plusDays(1).atTime(10, 0).toInstant(ZoneOffset.UTC));
        claims.save(claim);
    }
}
