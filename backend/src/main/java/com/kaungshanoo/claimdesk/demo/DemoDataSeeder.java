package com.kaungshanoo.claimdesk.demo;

import com.kaungshanoo.claimdesk.user.Role;
import com.kaungshanoo.claimdesk.user.User;
import com.kaungshanoo.claimdesk.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates one demo customer and one demo adjuster so visitors can try both sides of the app.
 * Off by default; enable with DEMO_ENABLED=true. Adjusters can only be created this way.
 */
@Component
@ConditionalOnBooleanProperty("app.demo.enabled")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final String password;

    public DemoDataSeeder(
            UserRepository users, PasswordEncoder passwordEncoder, @Value("${app.demo.password}") String password) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        seed("customer@demo.claimdesk.dev", "Demo Customer", Role.CUSTOMER);
        seed("adjuster@demo.claimdesk.dev", "Demo Adjuster", Role.ADJUSTER);
    }

    private void seed(String email, String name, Role role) {
        if (!users.existsByEmail(email)) {
            users.save(new User(email, passwordEncoder.encode(password), name, role));
            log.info("Created demo {} account {}", role, email);
        }
    }
}
