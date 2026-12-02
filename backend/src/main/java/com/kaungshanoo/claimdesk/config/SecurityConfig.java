package com.kaungshanoo.claimdesk.config;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import com.kaungshanoo.claimdesk.auth.TokenService;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import javax.crypto.SecretKey;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.json.JsonMapper;

/**
 * Stateless API secured by JWT bearer tokens signed with a shared HMAC key.
 * Public endpoints are listed explicitly; everything else needs a valid token.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /** A limit of 0 means none. */
    private static RateLimiter limiter(int perMinute, Clock clock) {
        return perMinute > 0 ? new RateLimiter(perMinute, clock) : null;
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JsonMapper json,
            Clock clock,
            @Value("${app.rate-limit.requests-per-minute}") int requestsPerMinute,
            @Value("${app.rate-limit.exports-per-minute}") int exportsPerMinute)
            throws Exception {
        var problems = new SecurityProblemResponses(json);
        if (requestsPerMinute > 0 || exportsPerMinute > 0) {
            // Built here rather than as a bean: Spring Boot would also register a Filter bean on its own, outside
            // the security chain, where it would run before the user is known
            http.addFilterAfter(
                    new RateLimitFilter(limiter(requestsPerMinute, clock), limiter(exportsPerMinute, clock), problems),
                    BearerTokenAuthenticationFilter.class);
        }
        return http
                // The login cookie is guarded against CSRF by SameSite=Strict and BearerOrCookieTokenResolver's
                // header check, so Spring's session-based CSRF tokens aren't used
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/ping", "/actuator/health").permitAll()
                        .requestMatchers("/api/auth/register", "/api/auth/login", "/api/auth/logout").permitAll()
                        .anyRequest().authenticated())
                // 401 and 403 as problem bodies, like every other error: for a missing token, a bad or expired one,
                // and a signed-in user without the right role
                .exceptionHandling(e -> e.authenticationEntryPoint(problems).accessDeniedHandler(problems))
                .oauth2ResourceServer(oauth -> oauth
                        .bearerTokenResolver(new BearerOrCookieTokenResolver())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(roleConverter()))
                        .authenticationEntryPoint(problems)
                        .accessDeniedHandler(problems))
                .build();
    }

    /** Maps the token's "role" claim (e.g. ADJUSTER) to a ROLE_ADJUSTER authority for hasRole checks. */
    private static JwtAuthenticationConverter roleConverter() {
        var authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(TokenService.ROLE_CLAIM);
        authorities.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    @Bean
    SecretKey jwtSigningKey(@Value("${app.jwt.secret}") String secret) {
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes for HS256");
        }
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key) {
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    /** BCrypt by default, with the algorithm stored in each hash so it can be upgraded later. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
