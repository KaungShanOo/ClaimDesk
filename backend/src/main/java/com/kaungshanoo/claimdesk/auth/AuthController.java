package com.kaungshanoo.claimdesk.auth;

import com.kaungshanoo.claimdesk.auth.AuthDtos.AuthResponse;
import com.kaungshanoo.claimdesk.auth.AuthDtos.LoginRequest;
import com.kaungshanoo.claimdesk.auth.AuthDtos.RegisterRequest;
import com.kaungshanoo.claimdesk.auth.AuthDtos.UserResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return auth.register(request);
    }

    @PostMapping("/login")
    AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return auth.login(request);
    }

    /** The signed-in user, read fresh from the database rather than from the token's claims. */
    @GetMapping("/me")
    ResponseEntity<UserResponse> me(@AuthenticationPrincipal Jwt jwt) {
        return auth.findUser(UUID.fromString(jwt.getSubject()))
                .map(ResponseEntity::ok)
                // A valid token for a user that no longer exists
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
    }
}
