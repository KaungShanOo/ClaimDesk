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
import org.springframework.web.util.UrlPathHelper;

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
    private static final String ADJUSTER = "ROLE_ADJUSTER";
    private static final UrlPathHelper PATHS = new UrlPathHelper();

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
            if (retryAfterSeconds == 0 && isExport(request) && isAdjuster(user)) {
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

    /**
     * Matched on the decoded path, as Spring MVC routes it: the raw URI would let {@code /api/claims/%65xport}
     * reach the export without spending from its limit.
     */
    private static boolean isExport(HttpServletRequest request) {
        return EXPORT_PATH.equals(PATHS.getPathWithinApplication(request));
    }

    // Only adjusters may export: a customer's attempt is refused with 403 anyway, and shouldn't turn into a 429
    private static boolean isAdjuster(JwtAuthenticationToken user) {
        return user.getAuthorities().stream().anyMatch(a -> ADJUSTER.equals(a.getAuthority()));
    }

    private static long spend(RateLimiter limiter, String userId) {
        return limiter == null ? 0 : limiter.tryAcquire(userId);
    }
}
