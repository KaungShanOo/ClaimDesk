package com.kaungshanoo.claimdesk.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

    /** Emails are stored lowercased, so callers must normalize before looking up. */
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
