package com.kaungshanoo.claimdesk.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.kaungshanoo.claimdesk.auth.AuthDtos.AuthResponse;
import com.kaungshanoo.claimdesk.auth.AuthExceptions.AccountGoneException;
import com.kaungshanoo.claimdesk.auth.AuthDtos.LoginRequest;
import com.kaungshanoo.claimdesk.auth.AuthDtos.RegisterRequest;
import com.kaungshanoo.claimdesk.auth.AuthDtos.UserResponse;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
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
    private final SessionCookie cookie;

    public AuthController(AuthService auth, SessionCookie cookie) {
        this.auth = auth;
        this.cookie = cookie;
    }

    @Operation(
            summary = "Create a customer account",
            description = "Always creates a customer, whatever role the request asks for. Logs in like "
                    + "`/login` does. Turned off on the public demo.")
    @SecurityRequirements
    @ApiResponse(responseCode = "201", description = "Account created")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Sign-up is turned off")
    @ApiResponse(responseCode = "409", description = "The email already has an account")
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    AuthResponse register(@Valid @RequestBody RegisterRequest request, HttpServletResponse response) {
        return withCookie(auth.register(request), response);
    }

    @Operation(
            summary = "Log in",
            description = "Returns a token that lasts one hour, for the `Authorization: Bearer` header, and sets "
                    + "it as an HttpOnly cookie for browsers. Demo accounts: `customer@demo.claimdesk.dev`, "
                    + "`adjuster@demo.claimdesk.dev` and `adjuster2@demo.claimdesk.dev`, password `demo-password`.")
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "Logged in")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "401", description = "Wrong email or password (the same answer for both)")
    @PostMapping("/login")
    AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletResponse response) {
        return withCookie(auth.login(request), response);
    }

    @Operation(
            summary = "Log out",
            description = "Deletes the session cookie. A token held elsewhere stays valid until it expires.")
    @SecurityRequirements
    @ApiResponse(responseCode = "204", description = "Logged out")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.clear());
    }

    /** The signed-in user, read fresh from the database rather than from the token's claims. */
    @Operation(summary = "The signed-in user")
    @ApiResponse(responseCode = "200", description = "The user")
    @ApiResponse(responseCode = "401", description = "Missing or expired token, or the account no longer exists")
    @GetMapping("/me")
    UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return auth.findUser(UUID.fromString(jwt.getSubject())).orElseThrow(AccountGoneException::new);
    }

    /** Browsers keep the token in the HttpOnly cookie; API clients use the token in the body as a bearer token. */
    private AuthResponse withCookie(AuthResponse session, HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.issue(session.token()));
        return session;
    }
}
