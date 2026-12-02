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
 *
 * <p>A CSV export loads up to thousands of claims, so it also spends from a separate, much smaller limit: the general
 * one alone would let a user export over a hundred times a minute.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    static final String EXPORT_PATH = "/api/claims/export";

    private final RateLimiter limiter;
    private final RateLimiter exportLimiter;
    private final SecurityProblemResponses problems;

    /** Either limiter may be null, which turns that limit off. */
    public RateLimitFilter(RateLimiter limiter, RateLimiter exportLimiter, SecurityProblemResponses problems) {
        this.limiter = limiter;
        this.exportLimiter = exportLimiter;
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken user) {
            // The token's subject is the user's id
            long retryAfterSeconds = spend(limiter, user.getName());
            if (retryAfterSeconds == 0 && EXPORT_PATH.equals(request.getRequestURI())) {
                retryAfterSeconds = spend(exportLimiter, user.getName());
            }
            if (retryAfterSeconds > 0) {
                response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
                problems.tooManyRequests(response);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private static long spend(RateLimiter limiter, String userId) {
        return limiter == null ? 0 : limiter.tryAcquire(userId);
    }
}
