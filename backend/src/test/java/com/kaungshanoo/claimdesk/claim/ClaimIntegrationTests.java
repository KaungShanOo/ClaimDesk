package com.kaungshanoo.claimdesk.claim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kaungshanoo.claimdesk.ApiTestSupport;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

class ClaimIntegrationTests extends ApiTestSupport {

    static final String DESCRIPTION = "Hail storm cracked the windscreen while the car was parked outside.";

    static String claimJson(String type, LocalDate incidentDate, String amount, String description) {
        return """
                {"type": "%s", "incidentDate": "%s", "amountClaimed": %s, "description": "%s"}
                """.formatted(type, incidentDate, amount, description);
    }

    ResultActions createClaim(String token, String json) throws Exception {
        return postJson("/api/claims", json, token);
    }

    String createdId(String token) throws Exception {
        String body = createClaim(token, claimJson("AUTO", LocalDate.now().minusDays(2), "750.00", DESCRIPTION))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    ResultActions getAs(String token, String path) throws Exception {
        return mvc.perform(get(path).header("Authorization", "Bearer " + token));
    }

    @Test
    void customerSubmitsAClaimThatStartsAsSubmitted() throws Exception {
        String token = newCustomerToken();

        createClaim(token, claimJson("AUTO", LocalDate.now().minusDays(2), "750.00", DESCRIPTION))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("/api/claims/[0-9a-f-]{36}")))
                .andExpect(jsonPath("$.reference", matchesPattern("CLM-\\d{6}")))
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.amountClaimed").value(750.00))
                .andExpect(jsonPath("$.customer.fullName").value("Test User"));
    }

    @Test
    void invalidClaimsListEachProblem() throws Exception {
        String token = newCustomerToken();

        createClaim(token, claimJson("AUTO", LocalDate.now().plusDays(1), "-5", "too short"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.incidentDate").value("must be today or earlier"))
                .andExpect(jsonPath("$.errors.amountClaimed").value("must be greater than 0"))
                .andExpect(jsonPath("$.errors.description").exists());
    }

    @Test
    void anUnknownClaimTypeIsABadRequest() throws Exception {
        createClaim(newCustomerToken(), claimJson("BOAT", LocalDate.now(), "100", DESCRIPTION))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adjustersCannotFileClaims() throws Exception {
        createClaim(adjusterToken(), claimJson("AUTO", LocalDate.now(), "100", DESCRIPTION))
                .andExpect(status().isForbidden());
    }

    @Test
    void customersOnlySeeTheirOwnClaims() throws Exception {
        String alice = newCustomerToken();
        String bob = newCustomerToken();
        String aliceClaim = createdId(alice);
        createdId(bob);

        getAs(alice, "/api/claims")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value(aliceClaim));
    }

    @Test
    void anotherCustomersClaimLooksLikeItDoesNotExist() throws Exception {
        String aliceClaim = createdId(newCustomerToken());

        getAs(newCustomerToken(), "/api/claims/" + aliceClaim)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Claim not found"));
    }

    @Test
    void customersCannotSearchOtherCustomersClaims() throws Exception {
        String alice = newCustomerToken();
        createdId(alice);

        // The search filter is adjuster-only; for a customer it's ignored rather than widening the results
        getAs(alice, "/api/claims?search=demo").andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void adjustersSeeEveryClaimAndCanOpenAny() throws Exception {
        String claimId = createdId(newCustomerToken());

        getAs(adjusterToken(), "/api/claims?size=50")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", hasItem(claimId)));
        getAs(adjusterToken(), "/api/claims/" + claimId).andExpect(status().isOk());
    }

    @Test
    void adjustersFilterByStatusAndType() throws Exception {
        // The demo customer's seeded claims include every status
        getAs(adjusterToken(), "/api/claims?status=APPROVED")
                .andExpect(jsonPath("$.totalItems", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.items[*].status", everyItem(is("APPROVED"))));
        getAs(adjusterToken(), "/api/claims?type=TRAVEL&status=IN_REVIEW")
                .andExpect(jsonPath("$.items[*].type", everyItem(is("TRAVEL"))))
                .andExpect(jsonPath("$.items[*].status", everyItem(is("IN_REVIEW"))));
    }

    @Test
    void adjustersSearchByCustomerOrReference() throws Exception {
        getAs(adjusterToken(), "/api/claims?search=DEMO customer")
                .andExpect(jsonPath("$.totalItems").value(5))
                .andExpect(jsonPath("$.items[*].customer.fullName", everyItem(is("Demo Customer"))));

        String body = getAs(adjusterToken(), "/api/claims?search=demo customer")
                .andReturn().getResponse().getContentAsString();
        String reference = JsonPath.read(body, "$.items[0].reference");
        getAs(adjusterToken(), "/api/claims?search=" + reference.toLowerCase())
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void searchTreatsPercentSignsAsText() throws Exception {
        getAs(adjusterToken(), "/api/claims?search=%25").andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void pageSizeIsCapped() throws Exception {
        getAs(adjusterToken(), "/api/claims?size=1000")
                .andExpect(jsonPath("$.size").value(ClaimService.MAX_PAGE_SIZE))
                .andExpect(jsonPath("$.items", hasSize(org.hamcrest.Matchers.lessThanOrEqualTo(50))));
    }

    @Test
    void adjustersSortByAColumnEitherWay() throws Exception {
        List<Double> ascending = JsonPath.read(
                getAs(adjusterToken(), "/api/claims?search=demo customer&sort=AMOUNT&direction=ASC")
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString(),
                "$.items[*].amountClaimed");
        List<Double> descending = JsonPath.read(
                getAs(adjusterToken(), "/api/claims?search=demo customer&sort=AMOUNT&direction=DESC")
                        .andReturn().getResponse().getContentAsString(),
                "$.items[*].amountClaimed");

        assertThat(ascending).hasSize(5).isSortedAccordingTo(Comparator.naturalOrder());
        assertThat(descending).hasSize(5).isSortedAccordingTo(Comparator.reverseOrder());
    }

    @Test
    void claimsWithoutAReviewerComeLastWhenSortedByReviewer() throws Exception {
        for (String direction : List.of("ASC", "DESC")) {
            List<Object> reviewers = JsonPath.read(
                    getAs(adjusterToken(), "/api/claims?search=demo customer&sort=REVIEWER&direction=" + direction)
                            .andExpect(status().isOk())
                            .andReturn().getResponse().getContentAsString(),
                    "$.items[*].reviewer");
            // The seeded claims include new ones nobody reviews yet, and reviewed ones
            int firstUnassigned = reviewers.indexOf(null);
            assertThat(firstUnassigned).isPositive();
            assertThat(reviewers.subList(firstUnassigned, reviewers.size())).containsOnlyNulls();
        }
    }

    @Test
    void badFilterValuesAreBadRequests() throws Exception {
        getAs(adjusterToken(), "/api/claims?sort=description").andExpect(status().isBadRequest());
        getAs(adjusterToken(), "/api/claims?direction=UP").andExpect(status().isBadRequest());
        getAs(adjusterToken(), "/api/claims?status=OPEN").andExpect(status().isBadRequest());
        getAs(adjusterToken(), "/api/claims/not-a-uuid").andExpect(status().isBadRequest());
    }
}
