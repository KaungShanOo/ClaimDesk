package com.kaungshanoo.claimdesk.auth;

import com.kaungshanoo.claimdesk.auth.AuthDtos.AuthResponse;
import com.kaungshanoo.claimdesk.auth.AuthDtos.LoginRequest;
import com.kaungshanoo.claimdesk.auth.AuthDtos.RegisterRequest;
import com.kaungshanoo.claimdesk.auth.AuthDtos.UserResponse;
import com.kaungshanoo.claimdesk.auth.AuthExceptions.EmailAlreadyRegisteredException;
import com.kaungshanoo.claimdesk.auth.AuthExceptions.InvalidCredentialsException;
import com.kaungshanoo.claimdesk.auth.AuthExceptions.SignupDisabledException;
import com.kaungshanoo.claimdesk.user.Role;
import com.kaungshanoo.claimdesk.user.User;
import com.kaungshanoo.claimdesk.user.UserRepository;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokens;
    // Compared against when the email is unknown, so a login takes the same time whether or not the account exists
    private final String dummyHash;
    private final boolean signupEnabled;

    public AuthService(
            UserRepository users,
            PasswordEncoder passwordEncoder,
            TokenService tokens,
            @Value("${app.demo.signup-enabled:true}") boolean signupEnabled) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.signupEnabled = signupEnabled;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /** Public sign-up always creates a customer; adjusters are never self-registered. */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (!signupEnabled) {
            throw new SignupDisabledException();
        }
        String email = normalize(request.email());
        if (users.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException();
        }
        User user = users.save(new User(
                email, passwordEncoder.encode(request.password()), request.fullName().trim(), Role.CUSTOMER));
        return respond(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        Optional<User> user = users.findByEmail(normalize(request.email()));
        String hash = user.map(User::getPasswordHash).orElse(dummyHash);
        boolean matches = passwordEncoder.matches(request.password(), hash);
        if (user.isEmpty() || !matches) {
            throw new InvalidCredentialsException();
        }
        return respond(user.get());
    }

    @Transactional(readOnly = true)
    public Optional<UserResponse> findUser(UUID id) {
        return users.findById(id).map(UserResponse::from);
    }

    static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private AuthResponse respond(User user) {
        TokenService.IssuedToken token = tokens.issue(user);
        return new AuthResponse(token.value(), token.expiresAt(), UserResponse.from(user));
    }
}
