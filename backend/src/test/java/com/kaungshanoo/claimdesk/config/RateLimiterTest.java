package com.kaungshanoo.claimdesk.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    /** A clock the test moves forward by hand. */
    static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-02T09:00:00Z");

        void advance(Duration by) {
            now = now.plus(by);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }

    final TestClock clock = new TestClock();
    final RateLimiter limiter = new RateLimiter(60, clock);

    @Test
    void allowsABurstUpToTheLimitThenAsksToWait() {
        for (int i = 0; i < 60; i++) {
            assertThat(limiter.tryAcquire("ana")).isZero();
        }
        // 60 a minute refills one token a second
        assertThat(limiter.tryAcquire("ana")).isEqualTo(1);
    }

    @Test
    void refillsSteadilyOverTime() {
        for (int i = 0; i < 60; i++) {
            limiter.tryAcquire("ana");
        }

        clock.advance(Duration.ofSeconds(5));
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquire("ana")).isZero();
        }
        assertThat(limiter.tryAcquire("ana")).isPositive();

        clock.advance(Duration.ofMinutes(10));
        for (int i = 0; i < 60; i++) {
            assertThat(limiter.tryAcquire("ana")).isZero();
        }
        assertThat(limiter.tryAcquire("ana")).isPositive();
    }

    @Test
    void eachUserHasTheirOwnLimit() {
        for (int i = 0; i < 60; i++) {
            limiter.tryAcquire("ana");
        }

        assertThat(limiter.tryAcquire("ana")).isPositive();
        assertThat(limiter.tryAcquire("ben")).isZero();
    }
}
