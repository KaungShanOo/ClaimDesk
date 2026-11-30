package com.kaungshanoo.claimdesk.claim;

import com.kaungshanoo.claimdesk.notification.Notifications;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The emails customers get about their claims. Plain text, so there's no HTML to escape or render. */
@Component
class ClaimEmails {

    private final Notifications notifications;
    private final String frontendUrl;

    ClaimEmails(Notifications notifications, @Value("${app.frontend-url}") String frontendUrl) {
        this.notifications = notifications;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    void submitted(Claim claim) {
        send(claim, "We received your claim " + claim.getReference(), """
                We've received your claim %s and it's waiting for an adjuster.
                We'll email you when its status changes.""".formatted(claim.getReference()));
    }

    void statusChanged(Claim claim, ClaimEvent event) {
        String reference = claim.getReference();
        switch (event.getToStatus()) {
            case IN_REVIEW -> send(claim, "Your claim " + reference + " is being reviewed",
                    "An adjuster has started reviewing your claim " + reference + ".");
            case APPROVED -> send(claim, "Your claim " + reference + " was approved",
                    "Good news: your claim " + reference + " was approved." + note("Note from the adjuster", event));
            case REJECTED -> send(claim, "Your claim " + reference + " was not approved",
                    "We're sorry: your claim " + reference + " was not approved." + note("Reason", event));
            case SUBMITTED -> {
                // Only ever the first status; covered by submitted()
            }
        }
    }

    private void send(Claim claim, String subject, String message) {
        var customer = claim.getCustomer();
        String body = """
                Hi %s,

                %s

                View your claim: %s/claims/%s

                ClaimDesk""".formatted(customer.getFullName(), message, frontendUrl, claim.getId());
        notifications.queue(customer.getEmail(), subject, body);
    }

    private static String note(String label, ClaimEvent event) {
        return event.getNote() == null ? "" : "\n\n" + label + ": " + event.getNote();
    }
}
