package com.kaungshanoo.claimdesk.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.json.JsonMapper;

class RateLimitFilterTest {

    final RateLimiterTest.TestClock clock = new RateLimiterTest.TestClock();
    final RateLimitFilter filter = new RateLimitFilter(
            new RateLimiter(2, clock),
            new RateLimiter(1, clock),
            new SecurityProblemResponses(JsonMapper.builder().build()));

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    static void signInAs(String userId) {
        signInAs(userId, "ROLE_ADJUSTER");
    }

    static void signInAs(String userId, String role) {
        var jwt = Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .subject(userId)
                .issuedAt(Instant.parse("2026-12-02T09:00:00Z"))
                .build();
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority(role))));
    }

    MockHttpServletResponse call() throws Exception {
        return call("/api/claims");
    }

    MockHttpServletResponse call(String path) throws Exception {
        var response = new MockHttpServletResponse();
        var request = new MockHttpServletRequest("GET", path);
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void answers429WithRetryAfterOnceAUserGoesOverTheLimit() throws Exception {
        signInAs("user-1");

        assertThat(call().getStatus()).isEqualTo(200);
        assertThat(call().getStatus()).isEqualTo(200);

        var limited = call();
        assertThat(limited.getStatus()).isEqualTo(429);
        assertThat(limited.getHeader("Retry-After")).isEqualTo("30");
        assertThat(limited.getContentType()).isEqualTo("application/problem+json");
        assertThat(limited.getContentAsString()).contains("Too many requests. Wait a moment and try again.");
    }

    @Test
    void leavesRequestsWithoutATokenAlone() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(call().getStatus()).isEqualTo(200);
        }
    }

    @Test
    void exportsHaveASmallerLimitOfTheirOwn() throws Exception {
        signInAs("user-1");

        assertThat(call("/api/claims/export").getStatus()).isEqualTo(200);

        var limited = call("/api/claims/export");
        assertThat(limited.getStatus()).isEqualTo(429);
        assertThat(limited.getHeader("Retry-After")).isEqualTo("60");
    }

    @Test
    void aUsedUpExportLimitDoesntBlockOtherRequests() throws Exception {
        signInAs("user-1");
        call("/api/claims/export");
        assertThat(call("/api/claims/export").getStatus()).isEqualTo(429);

        clock.advance(Duration.ofSeconds(30));
        assertThat(call().getStatus()).isEqualTo(200);
    }

    @Test
    void eachUserHasTheirOwnExportLimit() throws Exception {
        signInAs("user-1");
        call("/api/claims/export");

        signInAs("user-2");
        assertThat(call("/api/claims/export").getStatus()).isEqualTo(200);
    }

    @Test
    void anExportLimitOfZeroTurnsItOff() throws Exception {
        var unlimitedExports = new RateLimitFilter(
                new RateLimiter(100, clock), null, new SecurityProblemResponses(JsonMapper.builder().build()));
        signInAs("user-1");

        for (int i = 0; i < 5; i++) {
            var response = new MockHttpServletResponse();
            unlimitedExports.doFilter(
                    new MockHttpServletRequest("GET", "/api/claims/export"), response, new MockFilterChain());
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Test
    void anEncodedSpellingOfTheExportPathStillCounts() throws Exception {
        signInAs("user-1");
        call("/api/claims/export");

        assertThat(call("/api/claims/%65xport").getStatus()).isEqualTo(429);
    }

    @Test
    void customersDontSpendTheExportLimit() throws Exception {
        signInAs("customer-1", "ROLE_CUSTOMER");

        // The general limit (2) still applies; the export limit (1) would have refused the second
        assertThat(call("/api/claims/export").getStatus()).isEqualTo(200);
        assertThat(call("/api/claims/export").getStatus()).isEqualTo(200);
    }
}
