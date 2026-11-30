package com.kaungshanoo.claimdesk.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.jayway.jsonpath.JsonPath;
import com.kaungshanoo.claimdesk.ApiTestSupport;
import jakarta.mail.internet.MimeMessage;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** Real emails through the outbox to GreenMail, an in-memory SMTP server. */
class NotificationIntegrationTests extends ApiTestSupport {

    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(ServerSetupTest.SMTP);

    @Autowired
    NotificationSender sender;

    @Autowired
    Notifications notifications;

    @Autowired
    NotificationRepository repository;

    @Autowired
    TransactionTemplate transactions;

    String customerEmail;
    String customer;

    String newClaim() throws Exception {
        customerEmail = uniqueEmail();
        customer = tokenFrom(register(customerEmail, "s3cret-pass", "").andExpect(status().isCreated()));
        String json = """
                {"type": "AUTO", "incidentDate": "%s", "amountClaimed": 900,
                 "description": "Hit a pothole and bent the front wheel rim on the highway."}
                """.formatted(LocalDate.now().minusDays(1));
        return JsonPath.read(postJson("/api/claims", json, customer)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    /** Emails delivered to this customer so far, after running the sender until nothing is due. */
    List<MimeMessage> inbox() {
        while (sender.sendDue() > 0) {
            // drain
        }
        return List.of(greenMail.getReceivedMessagesForDomain(customerEmail));
    }

    @Test
    void submittingAClaimEmailsTheCustomerWithALink() throws Exception {
        String claimId = newClaim();

        // Nothing is sent during the request itself: it waits in the outbox
        assertThat(greenMail.getReceivedMessagesForDomain(customerEmail)).isEmpty();

        List<MimeMessage> inbox = inbox();
        assertThat(inbox).hasSize(1);
        assertThat(inbox.get(0).getSubject()).matches("We received your claim CLM-\\d{6}");
        assertThat(GreenMailUtil.getBody(inbox.get(0)))
                .contains("Hi Test User")
                .contains("http://localhost:5173/claims/" + claimId);
    }

    @Test
    void reviewAndRejectionEmailsIncludeTheReason() throws Exception {
        String claimId = newClaim();
        String adjuster = adjusterToken();
        postJson("/api/claims/" + claimId + "/transitions", "{\"status\": \"IN_REVIEW\"}", adjuster)
                .andExpect(status().isOk());
        postJson("/api/claims/" + claimId + "/transitions",
                "{\"status\": \"REJECTED\", \"note\": \"Wear and tear isn't covered.\"}", adjuster)
                .andExpect(status().isOk());

        List<MimeMessage> inbox = inbox();
        // One email per step, in order
        assertThat(inbox).extracting(MimeMessage::getSubject).satisfiesExactly(
                subject -> assertThat(subject).startsWith("We received your claim"),
                subject -> assertThat(subject).endsWith("is being reviewed"),
                subject -> assertThat(subject).endsWith("was not approved"));
        assertThat(GreenMailUtil.getBody(inbox.get(2))).contains("Reason: Wear and tear isn't covered.");
    }

    @Test
    void aRefusedChangeSendsNoEmail() throws Exception {
        String claimId = newClaim();
        inbox(); // the "received" email

        // Skipping review is refused, so its transaction rolls back and no email is queued
        postJson("/api/claims/" + claimId + "/transitions", "{\"status\": \"APPROVED\"}", adjusterToken())
                .andExpect(status().isConflict());

        assertThat(inbox()).hasSize(1);
    }

    @Test
    void concurrentSendersDeliverEachEmailExactlyOnce() throws Exception {
        customerEmail = "bulk-" + UUID.randomUUID() + "@example.com";
        int count = 45;
        transactions.executeWithoutResult(tx -> {
            for (int i = 0; i < count; i++) {
                notifications.queue(customerEmail, "Message " + i, "Body " + i);
            }
        });

        // Two senders at once, like two server instances; SKIP LOCKED gives each its own rows
        Callable<Integer> drain = () -> {
            int total = 0;
            for (int sent; (sent = sender.sendDue()) > 0; ) {
                total += sent;
            }
            return total;
        };
        var pool = Executors.newFixedThreadPool(2);
        var results = new ArrayList<>(pool.invokeAll(List.of(drain, drain)));
        pool.shutdown();
        for (var r : results) {
            r.get();
        }

        assertThat(greenMail.getReceivedMessagesForDomain(customerEmail)).hasSize(count);
        assertThat(repository.findByRecipientOrderByCreatedAtAsc(customerEmail))
                .allSatisfy(n -> {
                    assertThat(n.getStatus()).isEqualTo(Notification.Status.SENT);
                    assertThat(n.getAttempts()).isEqualTo(1);
                });
    }
}
