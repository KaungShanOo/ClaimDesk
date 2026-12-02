package com.kaungshanoo.claimdesk.demo;

import com.kaungshanoo.claimdesk.claim.DemoClaims;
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
 * Creates one demo customer and two demo adjusters so visitors can try both sides of the app, including handing a
 * review from one adjuster to another.
 * Off by default; enable with DEMO_ENABLED=true. Adjusters can only be created this way.
 */
@Component
@ConditionalOnBooleanProperty("app.demo.enabled")
public class DemoDataSeeder implements ApplicationRunner {

    public static final String CUSTOMER_EMAIL = "customer@demo.claimdesk.dev";
    public static final String ADJUSTER_EMAIL = "adjuster@demo.claimdesk.dev";
    public static final String SECOND_ADJUSTER_EMAIL = "adjuster2@demo.claimdesk.dev";

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final DemoClaims demoClaims;
    private final String password;

    public DemoDataSeeder(
            UserRepository users,
            PasswordEncoder passwordEncoder,
            DemoClaims demoClaims,
            @Value("${app.demo.password}") String password) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.demoClaims = demoClaims;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        seed();
    }

    /** Creates the demo accounts and sample claims if they don't exist yet. Safe to run again. */
    public void seed() {
        User customer = seed(CUSTOMER_EMAIL, "Demo Customer", Role.CUSTOMER);
        User adjuster = seed(ADJUSTER_EMAIL, "Demo Adjuster", Role.ADJUSTER);
        User secondAdjuster = seed(SECOND_ADJUSTER_EMAIL, "Demo Adjuster 2", Role.ADJUSTER);
        demoClaims.seedFor(customer, adjuster, secondAdjuster);
    }

    private User seed(String email, String name, Role role) {
        return users.findByEmail(email).orElseGet(() -> {
            log.info("Creating demo {} account {}", role, email);
            return users.save(new User(email, passwordEncoder.encode(password), name, role));
        });
    }
}
