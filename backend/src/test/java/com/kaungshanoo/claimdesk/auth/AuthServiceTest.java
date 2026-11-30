package com.kaungshanoo.claimdesk.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.kaungshanoo.claimdesk.auth.AuthDtos.LoginRequest;
import com.kaungshanoo.claimdesk.auth.AuthDtos.RegisterRequest;
import com.kaungshanoo.claimdesk.auth.AuthExceptions.EmailAlreadyRegisteredException;
import com.kaungshanoo.claimdesk.auth.AuthExceptions.InvalidCredentialsException;
import com.kaungshanoo.claimdesk.auth.AuthExceptions.SignupDisabledException;
import com.kaungshanoo.claimdesk.user.Role;
import com.kaungshanoo.claimdesk.user.User;
import com.kaungshanoo.claimdesk.user.UserRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    UserRepository users;

    @Mock
    PasswordEncoder passwordEncoder;

    @Mock
    TokenService tokens;

    AuthService service;

    @BeforeEach
    void setUp() {
        when(passwordEncoder.encode(anyString())).thenReturn("hashed");
        service = new AuthService(users, passwordEncoder, tokens, true);
    }

    @Test
    void registerNormalizesEmailHashesPasswordAndCreatesACustomer() {
        when(users.existsByEmail("ana@example.com")).thenReturn(false);
        when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tokens.issue(any())).thenReturn(new TokenService.IssuedToken("jwt", Instant.now()));

        service.register(new RegisterRequest("  Ana@Example.COM ", "s3cret-pass", " Ana Lee "));

        var saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("ana@example.com");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("hashed");
        assertThat(saved.getValue().getFullName()).isEqualTo("Ana Lee");
        assertThat(saved.getValue().getRole()).isEqualTo(Role.CUSTOMER);
    }

    @Test
    void registerRejectsAnEmailThatIsAlreadyTaken() {
        when(users.existsByEmail("ana@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest("ana@example.com", "s3cret-pass", "Ana")))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
        verify(users, never()).save(any());
    }

    @Test
    void signUpCanBeTurnedOffForThePublicDemo() {
        var demoService = new AuthService(users, passwordEncoder, tokens, false);

        assertThatThrownBy(() -> demoService.register(new RegisterRequest("ana@example.com", "s3cret-pass", "Ana")))
                .isInstanceOf(SignupDisabledException.class);
        verify(users, never()).save(any());
    }

    @Test
    void loginWithAnUnknownEmailStillChecksAPasswordAndFailsTheSameWay() {
        when(users.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("nobody@example.com", "whatever")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password");
        // Comparing against the dummy hash keeps response times the same for unknown emails
        verify(passwordEncoder).matches("whatever", "hashed");
    }

    @Test
    void loginWithTheWrongPasswordFails() {
        var user = new User("ana@example.com", "real-hash", "Ana", Role.CUSTOMER);
        when(users.findByEmail("ana@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "real-hash")).thenReturn(false);

        assertThatThrownBy(() -> service.login(new LoginRequest("ana@example.com", "wrong")))
                .isInstanceOf(InvalidCredentialsException.class);
    }
}
