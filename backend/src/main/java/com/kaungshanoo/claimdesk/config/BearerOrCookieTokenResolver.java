package com.kaungshanoo.claimdesk.config;

import com.kaungshanoo.claimdesk.auth.SessionCookie;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.Set;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;

/**
 * Finds the JWT in the {@code Authorization: Bearer} header (API clients, the API docs) or else in the browser's
 * session cookie.
 *
 * <p>Browsers send cookies on their own, which is what cross-site request forgery (CSRF) abuses. SameSite=Strict
 * already stops other sites' requests carrying the cookie; as a second guard, a request that changes something
 * counts the cookie only with an {@code X-Requested-With} header. A plain form on another site can't add headers,
 * and a script there can't without a CORS preflight, which this API never approves.
 */
public class BearerOrCookieTokenResolver implements BearerTokenResolver {

    public static final String CSRF_HEADER = "X-Requested-With";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private final DefaultBearerTokenResolver header = new DefaultBearerTokenResolver();

    @Override
    public String resolve(HttpServletRequest request) {
        String token = header.resolve(request);
        if (token != null) {
            return token;
        }
        if (!SAFE_METHODS.contains(request.getMethod()) && request.getHeader(CSRF_HEADER) == null) {
            return null;
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        return Arrays.stream(cookies)
                .filter(c -> SessionCookie.NAME.equals(c.getName()) && !c.getValue().isBlank())
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }
}
