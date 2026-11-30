package com.kaungshanoo.claimdesk.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class NotificationTest {

    final Instant t0 = Instant.parse("2026-11-30T09:00:00Z");

    @Test
    void failuresAreRetriedWithGrowingGapsThenGivenUp() {
        var n = new Notification("ana@example.com", "Subject", "Body", t0);

        n.recordFailure("connection refused", t0);
        assertThat(n.getNextAttemptAt()).isEqualTo(t0.plus(Duration.ofMinutes(1)));
        n.recordFailure("connection refused", t0);
        assertThat(n.getNextAttemptAt()).isEqualTo(t0.plus(Duration.ofMinutes(2)));
        n.recordFailure("connection refused", t0);
        assertThat(n.getNextAttemptAt()).isEqualTo(t0.plus(Duration.ofMinutes(4)));
        n.recordFailure("connection refused", t0);
        assertThat(n.getNextAttemptAt()).isEqualTo(t0.plus(Duration.ofMinutes(8)));
        assertThat(n.getStatus()).isEqualTo(Notification.Status.PENDING);

        n.recordFailure("connection refused", t0);
        assertThat(n.getStatus()).isEqualTo(Notification.Status.FAILED);
        assertThat(n.getAttempts()).isEqualTo(Notification.MAX_ATTEMPTS);
        assertThat(n.getLastError()).isEqualTo("connection refused");
    }

    @Test
    void sendingClearsTheLastError() {
        var n = new Notification("ana@example.com", "Subject", "Body", t0);
        n.recordFailure("timeout", t0);

        n.markSent(t0);

        assertThat(n.getStatus()).isEqualTo(Notification.Status.SENT);
        assertThat(n.getLastError()).isNull();
        assertThat(n.getAttempts()).isEqualTo(2);
    }
}
