package com.kaungshanoo.claimdesk.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.json.JsonMapper;

class RateLimitFilterTest {

    final RateLimiterTest.TestClock clock = new RateLimiterTest.TestClock();
    final RateLimitFilter filter = new RateLimitFilter(
            new RateLimiter(2, clock), new SecurityProblemResponses(JsonMapper.builder().build()));

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    static void signInAs(String userId) {
        var jwt = Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .subject(userId)
                .issuedAt(Instant.parse("2026-12-02T09:00:00Z"))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    MockHttpServletResponse call() throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/claims"), response, new MockFilterChain());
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
}
