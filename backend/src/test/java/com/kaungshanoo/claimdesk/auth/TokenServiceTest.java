package com.kaungshanoo.claimdesk.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kaungshanoo.claimdesk.user.Role;
import com.kaungshanoo.claimdesk.user.User;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class TokenServiceTest {

    static SecretKeySpec key(String secret) {
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    static User userWithId(Role role) {
        var user = new User("ana@example.com", "hash", "Ana", role);
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }

    final SecretKeySpec key = key("test-secret-0123456789abcdef-0123456789");
    final TokenService service = new TokenService(new NimbusJwtEncoder(new ImmutableSecret<>(key)), Duration.ofMinutes(30));

    @Test
    void issuedTokenCarriesTheUserIdEmailAndRole() {
        var user = userWithId(Role.ADJUSTER);

        var token = service.issue(user);
        var jwt = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build().decode(token.value());

        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getClaimAsString("email")).isEqualTo("ana@example.com");
        assertThat(jwt.getClaimAsString(TokenService.ROLE_CLAIM)).isEqualTo("ADJUSTER");
        assertThat(jwt.getExpiresAt()).isEqualTo(token.expiresAt());
    }

    @Test
    void aTokenSignedWithAnotherKeyIsRejected() {
        var token = service.issue(userWithId(Role.CUSTOMER));
        var otherDecoder = NimbusJwtDecoder.withSecretKey(key("another-secret-0123456789abcdef-012345"))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        assertThatThrownBy(() -> otherDecoder.decode(token.value())).isInstanceOf(JwtException.class);
    }
}
