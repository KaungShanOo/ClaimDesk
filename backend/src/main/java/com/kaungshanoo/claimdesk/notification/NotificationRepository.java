package com.kaungshanoo.claimdesk.notification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    /**
     * Locks a batch of due emails for this transaction. SKIP LOCKED makes concurrent senders (for example, several
     * server instances) take different rows instead of waiting for, or double-sending, the same ones.
     */
    @Query(value = """
            SELECT * FROM notifications
            WHERE status = 'PENDING' AND next_attempt_at <= :now
            ORDER BY next_attempt_at
            LIMIT :batch
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<Notification> lockDue(@Param("now") Instant now, @Param("batch") int batch);

    List<Notification> findByRecipientOrderByCreatedAtAsc(String recipient);
}
