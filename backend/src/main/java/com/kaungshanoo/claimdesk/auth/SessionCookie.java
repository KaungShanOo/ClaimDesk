package com.kaungshanoo.claimdesk.auth;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * The browser's login: the JWT in a cookie that page scripts can't read ({@code HttpOnly}), so a script injected
 * into the page (XSS) can't steal it. It goes only to the API ({@code Path=/api}), only over HTTPS, and never with
 * requests started by other sites ({@code SameSite=Strict}).
 */
@Component
public class SessionCookie {

    public static final String NAME = "claimdesk_session";

    private final Duration ttl;
    private final boolean secure;

    public SessionCookie(@Value("${app.jwt.ttl}") Duration ttl, @Value("${app.auth.cookie-secure}") boolean secure) {
        this.ttl = ttl;
        this.secure = secure;
    }

    /** A Set-Cookie header value holding the token, expiring with it. */
    public String issue(String token) {
        return build(token, ttl);
    }

    /** A Set-Cookie header value that deletes the cookie. */
    public String clear() {
        return build("", Duration.ZERO);
    }

    private String build(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path("/api")
                .maxAge(maxAge)
                .build()
                .toString();
    }
}
