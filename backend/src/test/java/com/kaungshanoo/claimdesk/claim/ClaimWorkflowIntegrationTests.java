package com.kaungshanoo.claimdesk.claim;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kaungshanoo.claimdesk.ApiTestSupport;
import com.kaungshanoo.claimdesk.user.UserRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.ResultActions;

class ClaimWorkflowIntegrationTests extends ApiTestSupport {

    @Autowired
    ClaimRepository claims;

    @Autowired
    UserRepository users;

    String customer;
    String adjuster;

    String newClaim() throws Exception {
        customer = newCustomerToken();
        adjuster = adjusterToken();
        String json = """
                {"type": "TRAVEL", "incidentDate": "%s", "amountClaimed": 620.50,
                 "description": "Checked bag lost on a connecting flight and never returned."}
                """.formatted(LocalDate.now().minusDays(5));
        String body = postJson("/api/claims", json, customer)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    ResultActions move(String token, String claimId, String status, String note) throws Exception {
        String json = note == null
                ? "{\"status\": \"%s\"}".formatted(status)
                : "{\"status\": \"%s\", \"note\": \"%s\"}".formatted(status, note);
        return postJson("/api/claims/" + claimId + "/transitions", json, token);
    }

    ResultActions detail(String token, String claimId) throws Exception {
        return mvc.perform(get("/api/claims/" + claimId).header("Authorization", "Bearer " + token));
    }

    @Test
    void aClaimIsReviewedAndApprovedWithAFullHistory() throws Exception {
        String id = newClaim();

        move(adjuster, id, "IN_REVIEW", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_REVIEW"))
                .andExpect(jsonPath("$.nextStatuses", containsInAnyOrder("APPROVED", "REJECTED")));
        move(adjuster, id, "APPROVED", "Receipts check out.")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nextStatuses", empty()));

        // The customer sees every step, with who made it, but can't act on it
        detail(customer, id)
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.history.length()").value(3))
                .andExpect(jsonPath("$.history[0].toStatus").value("SUBMITTED"))
                .andExpect(jsonPath("$.history[0].actor.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.history[1].fromStatus").value("SUBMITTED"))
                .andExpect(jsonPath("$.history[1].toStatus").value("IN_REVIEW"))
                .andExpect(jsonPath("$.history[2].toStatus").value("APPROVED"))
                .andExpect(jsonPath("$.history[2].note").value("Receipts check out."))
                .andExpect(jsonPath("$.history[2].actor.fullName").value("Demo Adjuster"))
                .andExpect(jsonPath("$.nextStatuses", empty()));
    }

    @Test
    void rejectingWithoutAReasonIsAFieldError() throws Exception {
        String id = newClaim();
        move(adjuster, id, "IN_REVIEW", null).andExpect(status().isOk());

        move(adjuster, id, "REJECTED", "  ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.note").value("is required when rejecting a claim"));

        move(adjuster, id, "REJECTED", "Not covered by this policy.").andExpect(status().isOk());
        detail(customer, id).andExpect(jsonPath("$.history[2].note").value("Not covered by this policy."));
    }

    @Test
    void skippingReviewIsAConflict() throws Exception {
        String id = newClaim();

        move(adjuster, id, "APPROVED", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A claim that is submitted can't be moved to approved"));
    }

    @Test
    void aDecidedClaimCannotBeReopened() throws Exception {
        String id = newClaim();
        move(adjuster, id, "IN_REVIEW", null).andExpect(status().isOk());
        move(adjuster, id, "APPROVED", null).andExpect(status().isOk());

        // e.g. a second adjuster acting on a page that still shows the claim as in review
        move(adjuster, id, "REJECTED", "Too late").andExpect(status().isConflict());
    }

    @Test
    void customersCannotMoveClaims() throws Exception {
        String id = newClaim();

        move(customer, id, "IN_REVIEW", null).andExpect(status().isForbidden());
    }

    @Test
    void movingAMissingClaimIsNotFound() throws Exception {
        newClaim();

        move(adjuster, UUID.randomUUID().toString(), "IN_REVIEW", null).andExpect(status().isNotFound());
    }

    @Test
    void savingAStaleCopyOfAClaimIsRefused() throws Exception {
        String id = newClaim();
        // An adjuster loads the claim (version 0)...
        Claim stale = claims.findById(UUID.fromString(id)).orElseThrow();
        // ...meanwhile another adjuster starts the review (version 1)
        move(adjuster, id, "IN_REVIEW", null).andExpect(status().isOk());

        var actor = users.findByEmail(DEMO_ADJUSTER).orElseThrow();
        stale.moveTo(ClaimStatus.IN_REVIEW, actor, null, Instant.now());

        assertThatThrownBy(() -> claims.saveAndFlush(stale))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }
}
