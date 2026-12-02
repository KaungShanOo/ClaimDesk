package com.kaungshanoo.claimdesk.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Answers 429 Too Many Requests, with a Retry-After header, to a signed-in user who goes over their request limit,
 * so one user (or a script using their token) can't overload the small free-tier server.
 *
 * <p>Runs in the security chain just after the token is checked, so it knows who is calling. Requests without a
 * token (ping, health, login) aren't limited here: behind the host's proxies every visitor shares the proxy's
 * address, so a per-address limit would block everyone at once.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter limiter;
    private final SecurityProblemResponses problems;

    public RateLimitFilter(RateLimiter limiter, SecurityProblemResponses problems) {
        this.limiter = limiter;
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken user) {
            // The token's subject is the user's id
            long retryAfterSeconds = limiter.tryAcquire(user.getName());
            if (retryAfterSeconds > 0) {
                response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
                problems.tooManyRequests(response);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
