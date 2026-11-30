package com.kaungshanoo.claimdesk.notification;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Polls the outbox. Off in tests, which call NotificationSender directly so they control timing. */
@Configuration
@EnableScheduling
@ConditionalOnBooleanProperty(name = "app.notifications.scheduler-enabled", matchIfMissing = true)
class NotificationScheduler {

    private final NotificationSender sender;

    NotificationScheduler(NotificationSender sender) {
        this.sender = sender;
    }

    @Scheduled(fixedDelayString = "${app.notifications.poll-interval:PT5S}")
    void sendPending() {
        // Keep sending while full batches come back, so a backlog clears quickly
        while (sender.sendDue() == NotificationSender.BATCH_SIZE) {
            // next batch
        }
    }
}
