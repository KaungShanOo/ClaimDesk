package com.kaungshanoo.claimdesk.claim;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kaungshanoo.claimdesk.ApiTestSupport;
import com.kaungshanoo.claimdesk.user.Role;
import com.kaungshanoo.claimdesk.user.User;
import com.kaungshanoo.claimdesk.user.UserRepository;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;

/** Two adjusters, A and B: once A starts a review, only A decides it, unless B takes it over. */
class ClaimReviewerIntegrationTests extends ApiTestSupport {

    @Autowired
    UserRepository users;

    @Autowired
    PasswordEncoder passwordEncoder;

    String customer;
    String adjusterA;
    String adjusterB;
    String claimId;

    @BeforeEach
    void newClaimAndTwoAdjusters() throws Exception {
        customer = newCustomerToken();
        adjusterA = newAdjusterToken("Adjuster A");
        adjusterB = newAdjusterToken("Adjuster B");
        String json = """
                {"type": "TRAVEL", "incidentDate": "%s", "amountClaimed": 620.50,
                 "description": "Checked bag lost on a connecting flight and never returned."}
                """.formatted(LocalDate.now().minusDays(5));
        String body = postJson("/api/claims", json, customer)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reviewer").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        claimId = JsonPath.read(body, "$.id");
    }

    String newAdjusterToken(String name) throws Exception {
        String email = uniqueEmail();
        users.save(new User(email, passwordEncoder.encode("s3cret-pass"), name, Role.ADJUSTER));
        return tokenFrom(login(email, "s3cret-pass"));
    }

    ResultActions move(String token, String status, String note) throws Exception {
        String json = note == null
                ? "{\"status\": \"%s\"}".formatted(status)
                : "{\"status\": \"%s\", \"note\": \"%s\"}".formatted(status, note);
        return postJson("/api/claims/" + claimId + "/transitions", json, token);
    }

    ResultActions takeOver(String token) throws Exception {
        return postJson("/api/claims/" + claimId + "/take-over", "", token);
    }

    ResultActions detail(String token) throws Exception {
        return mvc.perform(get("/api/claims/" + claimId).header("Authorization", "Bearer " + token));
    }

    @Test
    void startingTheReviewAssignsItAndOnlyTheReviewerCanDecide() throws Exception {
        move(adjusterA, "IN_REVIEW", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewer.fullName").value("Adjuster A"))
                .andExpect(jsonPath("$.nextStatuses", containsInAnyOrder("APPROVED", "REJECTED")))
                .andExpect(jsonPath("$.canTakeOver").value(false));

        // B sees who is reviewing it, can't decide, but may take it over
        detail(adjusterB)
                .andExpect(jsonPath("$.reviewer.fullName").value("Adjuster A"))
                .andExpect(jsonPath("$.nextStatuses", empty()))
                .andExpect(jsonPath("$.canTakeOver").value(true));
        move(adjusterB, "REJECTED", "Not covered")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("Adjuster A is reviewing this claim. Take it over to decide it yourself."));

        move(adjusterA, "APPROVED", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.reviewer.fullName").value("Adjuster A"));
    }

    @Test
    void anotherAdjusterCanTakeOverTheReviewAndThenDecides() throws Exception {
        move(adjusterA, "IN_REVIEW", null).andExpect(status().isOk());

        takeOver(adjusterB)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewer.fullName").value("Adjuster B"))
                .andExpect(jsonPath("$.status").value("IN_REVIEW"))
                .andExpect(jsonPath("$.canTakeOver").value(false))
                .andExpect(jsonPath("$.history[2].kind").value("TAKEN_OVER"))
                .andExpect(jsonPath("$.history[2].note").value("Took over the review from Adjuster A"))
                .andExpect(jsonPath("$.history[2].actor.fullName").value("Adjuster B"));

        move(adjusterA, "APPROVED", null).andExpect(status().isConflict());
        move(adjusterB, "REJECTED", "Not covered").andExpect(status().isOk());
    }

    @Test
    void customersDontSeeReviewsChangingHands() throws Exception {
        move(adjusterA, "IN_REVIEW", null).andExpect(status().isOk());
        takeOver(adjusterB).andExpect(status().isOk());

        detail(adjusterA).andExpect(jsonPath("$.history", hasSize(3)));
        detail(customer)
                .andExpect(jsonPath("$.history", hasSize(2)))
                .andExpect(jsonPath("$.history[*].toStatus", contains("SUBMITTED", "IN_REVIEW")));
    }

    @Test
    void onlyAClaimInReviewCanBeTakenOver() throws Exception {
        takeOver(adjusterB).andExpect(status().isConflict());

        move(adjusterA, "IN_REVIEW", null).andExpect(status().isOk());
        takeOver(adjusterA)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("You're already reviewing this claim"));

        move(adjusterA, "APPROVED", null).andExpect(status().isOk());
        takeOver(adjusterB).andExpect(status().isConflict());
    }

    @Test
    void customersCannotTakeOverAReview() throws Exception {
        move(adjusterA, "IN_REVIEW", null).andExpect(status().isOk());

        takeOver(customer).andExpect(status().isForbidden());
    }

    @Test
    void eachAdjusterCanListTheClaimsTheyReview() throws Exception {
        move(adjusterA, "IN_REVIEW", null).andExpect(status().isOk());

        mvc.perform(get("/api/claims?mine=true").header("Authorization", "Bearer " + adjusterA))
                .andExpect(jsonPath("$.items[*].id", contains(claimId)))
                .andExpect(jsonPath("$.items[0].reviewer.fullName").value("Adjuster A"));
        mvc.perform(get("/api/claims?mine=true").header("Authorization", "Bearer " + adjusterB))
                .andExpect(jsonPath("$.items", empty()));
    }
}
