package com.kaungshanoo.claimdesk.web;

import com.kaungshanoo.claimdesk.auth.TokenService;
import com.kaungshanoo.claimdesk.user.Role;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;

/** The signed-in user as stated by their verified access token. */
public record CurrentUser(UUID id, Role role) {

    public static CurrentUser from(Jwt jwt) {
        return new CurrentUser(
                UUID.fromString(jwt.getSubject()), Role.valueOf(jwt.getClaimAsString(TokenService.ROLE_CLAIM)));
    }
}
