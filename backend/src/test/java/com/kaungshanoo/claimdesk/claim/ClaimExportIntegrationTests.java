package com.kaungshanoo.claimdesk.claim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kaungshanoo.claimdesk.ApiTestSupport;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** Adjusters download the claim list as CSV, with the same filters and sort as the list itself. */
class ClaimExportIntegrationTests extends ApiTestSupport {

    String email;
    String customer;
    String adjuster;
    String rejectedReference;
    String openReference;

    @BeforeEach
    void aCustomerWithOneRejectedAndOneOpenClaim() throws Exception {
        // A unique customer, so searching by email finds only this test's claims in the shared database
        email = uniqueEmail();
        customer = tokenFrom(register(email, "s3cret-pass", "").andExpect(status().isCreated()));
        adjuster = adjusterToken();

        String rejectedId = file("=HYPERLINK(\"http://evil.example\", \"Click for details\")", "AUTO", "1450.00");
        rejectedReference = referenceOf(rejectedId);
        postJson("/api/claims/" + rejectedId + "/transitions", "{\"status\": \"IN_REVIEW\"}", adjuster)
                .andExpect(status().isOk());
        postJson("/api/claims/" + rejectedId + "/transitions", """
                {"status": "REJECTED", "note": "Not covered: the \\"red\\" car, sadly"}
                """, adjuster).andExpect(status().isOk());

        openReference = referenceOf(file("Suitcase lost on a connecting flight home.", "TRAVEL", "620.50"));
    }

    String file(String description, String type, String amount) throws Exception {
        String json = """
                {"type": "%s", "incidentDate": "%s", "amountClaimed": %s, "description": "%s"}
                """.formatted(type, LocalDate.now().minusDays(3), amount, description.replace("\"", "\\\""));
        String body = postJson("/api/claims", json, customer)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    String referenceOf(String id) throws Exception {
        String body = mvc.perform(get("/api/claims/" + id).header("Authorization", "Bearer " + customer))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.reference");
    }

    ResultActions export(String token, String query) throws Exception {
        return mvc.perform(get("/api/claims/export?" + query).header("Authorization", "Bearer " + token));
    }

    List<String> lines(ResultActions result) throws Exception {
        String csv = result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFFReference,Status,");
        return csv.lines().toList();
    }

    @Test
    void adjustersDownloadTheFilteredClaimsAsAnAttachment() throws Exception {
        var result = export(adjuster, "search=" + email + "&sort=REFERENCE&direction=ASC")
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
                .andExpect(header().string("X-Total-Count", "2"))
                .andExpect(header().string(
                        "Content-Disposition", "attachment; filename=\"claims-%s.csv\"".formatted(LocalDate.now(ZoneOffset.UTC))));

        var lines = lines(result);
        assertThat(lines).hasSize(3);
        assertThat(lines.get(1))
                .startsWith(rejectedReference + ",Rejected,Auto,")
                .contains(",1450.00,Test User," + email + ",")
                .endsWith(",\"Not covered: the \"\"red\"\" car, sadly\"");
        assertThat(lines.get(2))
                .startsWith(openReference + ",Submitted,Travel,")
                .contains(",620.50,")
                // No reviewer, then the submitted time, then no decision time or note
                .matches(".*connecting flight home\\.,,\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2},,");
    }

    @Test
    void aFormulaACustomerTypedIsExportedAsText() throws Exception {
        var lines = lines(export(adjuster, "search=" + email + "&status=REJECTED").andExpect(status().isOk()));

        assertThat(lines).hasSize(2);
        assertThat(lines.get(1)).contains(",\"'=HYPERLINK(");
        assertThat(lines.get(1)).doesNotContain(",=HYPERLINK(", ",\"=HYPERLINK(");
    }

    @Test
    void followsTheListsSortOrder() throws Exception {
        var lines = lines(export(adjuster, "search=" + email + "&sort=REFERENCE&direction=DESC"));

        assertThat(lines.get(1)).startsWith(openReference + ",");
        assertThat(lines.get(2)).startsWith(rejectedReference + ",");
    }

    @Test
    void noMatchesGivesJustTheHeader() throws Exception {
        var result = export(adjuster, "search=" + email + "&type=HEALTH")
                .andExpect(header().string("X-Total-Count", "0"));

        assertThat(lines(result)).hasSize(1);
    }

    @Test
    void customersCantExport() throws Exception {
        export(customer, "").andExpect(status().isForbidden());
    }

    @Test
    void anUnknownFilterIsABadRequestNotAFile() throws Exception {
        export(adjuster, "status=LOST").andExpect(status().isBadRequest());
    }
}
