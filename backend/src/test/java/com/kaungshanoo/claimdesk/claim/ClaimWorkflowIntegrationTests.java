package com.kaungshanoo.claimdesk.claim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kaungshanoo.claimdesk.ApiTestSupport;
import com.kaungshanoo.claimdesk.user.UserRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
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
                .andExpect(jsonPath("$.history[0].kind").value("STATUS_CHANGED"))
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

    static final String CORRECTED = """
            {"type": "TRAVEL", "incidentDate": "%s", "amountClaimed": 710,
             "description": "Checked bag lost on the connecting flight to Lisbon; airline report attached."}
            """.formatted(LocalDate.now().minusDays(6));

    static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);

    ResultActions edit(String token, String claimId, String json) throws Exception {
        return mvc.perform(put("/api/claims/" + claimId).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    ResultActions remove(String token, String claimId) throws Exception {
        return mvc.perform(delete("/api/claims/" + claimId).header("Authorization", "Bearer " + token));
    }

    @Test
    void theCustomerCanEditTheirClaimBeforeReviewStarts() throws Exception {
        String id = newClaim();
        detail(customer, id).andExpect(jsonPath("$.editable").value(true));
        detail(adjuster, id).andExpect(jsonPath("$.editable").value(false));

        edit(customer, id, CORRECTED)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amountClaimed").value(710))
                .andExpect(jsonPath("$.incidentDate").value(LocalDate.now().minusDays(6).toString()))
                .andExpect(jsonPath("$.description").value(
                        "Checked bag lost on the connecting flight to Lisbon; airline report attached."))
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.editable").value(true))
                .andExpect(jsonPath("$.history.length()").value(2))
                .andExpect(jsonPath("$.history[1].kind").value("EDITED"))
                .andExpect(jsonPath("$.history[1].note").value(
                        "Incident date: %s → %s\nAmount claimed: $620.50 → $710.00\nDescription changed".formatted(
                                LONG_DATE.format(LocalDate.now().minusDays(5)),
                                LONG_DATE.format(LocalDate.now().minusDays(6)))))
                .andExpect(jsonPath("$.history[1].actor.role").value("CUSTOMER"));
        // Adjusters see the edit too
        detail(adjuster, id)
                .andExpect(jsonPath("$.amountClaimed").value(710))
                .andExpect(jsonPath("$.history[1].kind").value("EDITED"));

        // Saving again with nothing changed adds nothing
        edit(customer, id, CORRECTED).andExpect(status().isOk()).andExpect(jsonPath("$.history.length()").value(2));
    }

    @Test
    void editsAreValidatedLikeNewClaims() throws Exception {
        String id = newClaim();

        edit(customer, id, """
                {"type": "TRAVEL", "incidentDate": "%s", "amountClaimed": 0, "description": "Too short"}
                """.formatted(LocalDate.now()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amountClaimed").value("must be greater than 0"))
                .andExpect(jsonPath("$.errors.description").exists());
    }

    @Test
    void onceReviewStartsTheCustomerCanNeitherEditNorDelete() throws Exception {
        String id = newClaim();
        move(adjuster, id, "IN_REVIEW", null).andExpect(status().isOk());

        detail(customer, id).andExpect(jsonPath("$.editable").value(false));
        edit(customer, id, CORRECTED)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "A claim can be edited only before review starts, and this claim is in review"));
        remove(customer, id)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "A claim can be deleted only before review starts, and this claim is in review"));
        detail(customer, id).andExpect(jsonPath("$.amountClaimed").value(620.50));
    }

    @Test
    void onlyTheClaimsCustomerCanEditOrDeleteIt() throws Exception {
        String id = newClaim();
        String stranger = newCustomerToken();

        // Another customer's claim looks missing; adjusters review claims but don't change them
        edit(stranger, id, CORRECTED).andExpect(status().isNotFound());
        remove(stranger, id).andExpect(status().isNotFound());
        edit(adjuster, id, CORRECTED).andExpect(status().isForbidden());
        remove(adjuster, id).andExpect(status().isForbidden());
        detail(customer, id).andExpect(status().isOk());
    }

    @Test
    void theCustomerCanDeleteTheirClaimBeforeReviewStarts() throws Exception {
        String id = newClaim();

        remove(customer, id).andExpect(status().isNoContent());

        detail(customer, id).andExpect(status().isNotFound());
        detail(adjuster, id).andExpect(status().isNotFound());
        assertThat(claims.findById(UUID.fromString(id))).isEmpty();
    }

    @Test
    void deletingAStaleCopyOfAClaimIsRefused() throws Exception {
        String id = newClaim();
        // The customer's delete loads the claim (version 0)...
        Claim stale = claims.findById(UUID.fromString(id)).orElseThrow();
        // ...meanwhile an adjuster starts the review (version 1)
        move(adjuster, id, "IN_REVIEW", null).andExpect(status().isOk());

        assertThatThrownBy(() -> {
                    claims.delete(stale);
                    claims.flush();
                })
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        detail(adjuster, id).andExpect(jsonPath("$.status").value("IN_REVIEW"));
    }

    /** Counts from the queue summary. Tests share one database, so they compare counts before and after. */
    record Counts(int submitted, int inReview, int waitingTooLong) {}

    Counts summary() throws Exception {
        String body = detail(adjusterToken(), "summary").andExpect(status().isOk())
                .andExpect(jsonPath("$.waitingAlertDays").value(2))
                .andReturn().getResponse().getContentAsString();
        return new Counts(JsonPath.read(body, "$.submitted"), JsonPath.read(body, "$.inReview"),
                JsonPath.read(body, "$.waitingTooLong"));
    }

    @Test
    void theQueueSummaryCountsNewClaimsAndThoseWaitingTooLong() throws Exception {
        Counts before = summary();

        String fresh = newClaim();
        String freshOwner = customer;
        String old = newClaim();
        // Submitted three days ago and nobody has picked it up
        Claim waiting = claims.findById(UUID.fromString(old)).orElseThrow();
        waiting.backdateForDemo(ClaimStatus.SUBMITTED, Instant.now().minus(java.time.Duration.ofDays(3)));
        claims.saveAndFlush(waiting);

        assertThat(summary()).isEqualTo(new Counts(
                before.submitted() + 2, before.inReview(), before.waitingTooLong() + 1));

        // Starting the review takes a claim out of "new", whatever its age
        move(adjuster, old, "IN_REVIEW", null).andExpect(status().isOk());
        assertThat(summary()).isEqualTo(new Counts(
                before.submitted() + 1, before.inReview() + 1, before.waitingTooLong()));

        // A claim its customer deletes is no longer waiting for anyone
        remove(freshOwner, fresh).andExpect(status().isNoContent());
        assertThat(summary()).isEqualTo(new Counts(
                before.submitted(), before.inReview() + 1, before.waitingTooLong()));
    }

    @Test
    void onlyAdjustersSeeTheQueueSummary() throws Exception {
        detail(newCustomerToken(), "summary").andExpect(status().isForbidden());
    }
}
