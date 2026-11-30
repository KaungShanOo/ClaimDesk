package com.kaungshanoo.claimdesk.notification;

import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Queues emails. Never sends anything itself: NotificationSender does that after the transaction commits. */
@Service
public class Notifications {

    private final NotificationRepository notifications;
    private final Clock clock;

    public Notifications(NotificationRepository notifications, Clock clock) {
        this.notifications = notifications;
        this.clock = clock;
    }

    /** Must join the caller's transaction, so the email is saved only if the caller's change is. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void queue(String recipient, String subject, String body) {
        notifications.save(new Notification(recipient, subject, body, clock.instant()));
    }
}
