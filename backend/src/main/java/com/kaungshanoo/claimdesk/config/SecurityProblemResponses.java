package com.kaungshanoo.claimdesk.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import tools.jackson.databind.json.JsonMapper;

/**
 * Spring Security answers 401 and 403 itself (and {@link RateLimitFilter} answers 429), before any controller runs, so {@code ApiExceptionHandler} never sees
 * them. This gives them the same problem body (RFC 9457) as every other error, so clients handle one error format.
 */
public class SecurityProblemResponses implements AuthenticationEntryPoint, AccessDeniedHandler {

    // Sets the 401 status and the WWW-Authenticate header that bearer-token clients expect
    private final BearerTokenAuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();
    private final JsonMapper json;

    public SecurityProblemResponses(JsonMapper json) {
        this.json = json;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException {
        bearer.commence(request, response, ex);
        String detail = ex instanceof InvalidBearerTokenException
                ? "Your session has expired or isn't valid. Log in again."
                : "Log in to continue.";
        write(response, HttpStatus.UNAUTHORIZED, detail);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
            throws IOException {
        write(response, HttpStatus.FORBIDDEN, "Your account can't do this.");
    }

    /** For {@link RateLimitFilter}, which also runs before any controller. */
    public void tooManyRequests(HttpServletResponse response) throws IOException {
        write(response, HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Wait a moment and try again.");
    }

    private void write(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        // Same fields as the problems Spring MVC writes for ApiExceptionHandler
        Map<String, Object> problem = new LinkedHashMap<>();
        problem.put("detail", detail);
        problem.put("status", status.value());
        problem.put("title", status.getReasonPhrase());
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), problem);
    }
}
