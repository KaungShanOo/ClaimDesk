package com.kaungshanoo.claimdesk.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Auth", description = "Sign up, log in and the current user")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @Operation(
            summary = "Create a customer account",
            description = "Always creates a customer, whatever role the request asks for. Returns a token, "
                    + "like logging in. Turned off on the public demo.")
    @SecurityRequirements
    @ApiResponse(responseCode = "201", description = "Account created")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(
            responseCode = "403",
            description = "Sign-up is turned off",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(ref = "Problem")))
    @ApiResponse(responseCode = "409", description = "The email already has an account")
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return auth.register(request);
    }

    @Operation(
            summary = "Log in",
            description = "Returns a token that lasts one hour. Demo accounts: `customer@demo.claimdesk.dev` and "
                    + "`adjuster@demo.claimdesk.dev`, password `demo-password`.")
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "Logged in")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "401", description = "Wrong email or password (the same answer for both)")
    @PostMapping("/login")
    AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return auth.login(request);
    }

    /** The signed-in user, read fresh from the database rather than from the token's claims. */
    @Operation(summary = "The signed-in user")
    @ApiResponse(responseCode = "200", description = "The user")
    @ApiResponse(responseCode = "401", description = "Missing or expired token")
    @GetMapping("/me")
    ResponseEntity<UserResponse> me(@AuthenticationPrincipal Jwt jwt) {
        return auth.findUser(UUID.fromString(jwt.getSubject()))
                .map(ResponseEntity::ok)
                // A valid token for a user that no longer exists
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
    }
}
