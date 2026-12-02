package com.kaungshanoo.claimdesk.demo;

import com.kaungshanoo.claimdesk.storage.FileStorage;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Puts the public demo back to its starting state: deletes uploaded files, every claim and email, and any
 * non-demo account, then re-creates the sample claims. Runs on a schedule set by DEMO_RESET_CRON (off when unset).
 */
@Component
@ConditionalOnBooleanProperty("app.demo.enabled")
public class DemoReset {

    private static final Logger log = LoggerFactory.getLogger(DemoReset.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final FileStorage storage;
    private final DemoDataSeeder seeder;

    public DemoReset(JdbcTemplate jdbc, TransactionTemplate transactions, FileStorage storage, DemoDataSeeder seeder) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.storage = storage;
        this.seeder = seeder;
    }

    // "-" disables the schedule; production sets e.g. "0 0 3 * * *" (03:00 UTC daily)
    @Scheduled(cron = "${app.demo.reset-cron:-}", zone = "UTC")
    public void reset() {
        List<String> files = jdbc.queryForList("SELECT storage_key FROM attachments", String.class);
        transactions.executeWithoutResult(tx -> {
            jdbc.update("DELETE FROM notifications");
            jdbc.update("DELETE FROM attachments");
            jdbc.update("DELETE FROM claim_events");
            jdbc.update("DELETE FROM claims");
            jdbc.update("DELETE FROM users WHERE email NOT IN (?, ?, ?)",
                    DemoDataSeeder.CUSTOMER_EMAIL, DemoDataSeeder.ADJUSTER_EMAIL,
                    DemoDataSeeder.SECOND_ADJUSTER_EMAIL);
            // So the sample claims are CLM-000001 to CLM-000005 again
            jdbc.execute("ALTER SEQUENCE claim_reference_seq RESTART WITH 1");
        });
        // After the rows are gone, so a failed delete only leaves an unreachable file behind
        for (String key : files) {
            try {
                storage.delete(key);
            } catch (RuntimeException e) {
                log.warn("Could not delete demo file {}: {}", key, e.getMessage());
            }
        }
        seeder.seed();
        log.info("Demo data reset ({} files removed)", files.size());
    }
}
