package com.kaungshanoo.claimdesk.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kaungshanoo.claimdesk.ApiTestSupport;
import com.kaungshanoo.claimdesk.storage.FileStorage;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class DemoResetIntegrationTests extends ApiTestSupport {

    @Autowired
    DemoReset reset;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    FileStorage storage;

    @Test
    void resetRemovesVisitorDataAndRestoresTheSampleClaims() throws Exception {
        // A visitor signs up, files a claim and uploads a document
        String email = uniqueEmail();
        String token = tokenFrom(register(email, "s3cret-pass", "").andExpect(status().isCreated()));
        String claimId = JsonPath.read(postJson("/api/claims", """
                {"type": "HEALTH", "incidentDate": "%s", "amountClaimed": 120,
                 "description": "Clinic visit and medicine for a bad flu last week."}
                """.formatted(LocalDate.now().minusDays(2)), token)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        byte[] pdf = "%PDF-1.4 receipt".getBytes(StandardCharsets.US_ASCII);
        String ticket = postJson("/api/claims/" + claimId + "/attachments", """
                {"fileName": "receipt.pdf", "contentType": "application/pdf", "sizeBytes": %d}
                """.formatted(pdf.length), token).andReturn().getResponse().getContentAsString();
        var put = HttpRequest.newBuilder(URI.create(JsonPath.read(ticket, "$.url")))
                .PUT(HttpRequest.BodyPublishers.ofByteArray(pdf));
        JsonPath.<Map<String, String>>read(ticket, "$.headers").forEach(put::header);
        HttpClient.newHttpClient().send(put.build(), HttpResponse.BodyHandlers.discarding());
        postJson("/api/claims/" + claimId + "/attachments/" + JsonPath.read(ticket, "$.attachmentId") + "/complete",
                "", token).andExpect(status().isOk());
        String fileKey = jdbc.queryForObject(
                "SELECT storage_key FROM attachments WHERE claim_id = ?::uuid", String.class, claimId);

        reset.reset();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Long.class, email)).isZero();
        assertThat(jdbc.queryForList("SELECT reference FROM claims ORDER BY reference", String.class))
                .containsExactly("CLM-000001", "CLM-000002", "CLM-000003", "CLM-000004", "CLM-000005");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM attachments", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications", Long.class)).isZero();
        assertThat(storage.sizeOf(fileKey)).isEmpty();
        // The demo accounts still work
        login(DEMO_ADJUSTER, DEMO_PASSWORD).andExpect(status().isOk());
        login("adjuster2@demo.claimdesk.dev", DEMO_PASSWORD).andExpect(status().isOk());
        // One claim in review belongs to the second adjuster, so the first can try taking it over
        assertThat(jdbc.queryForMap("SELECT c.status, u.email FROM claims c JOIN users u ON u.id = c.reviewer_id "
                        + "WHERE c.reference = 'CLM-000003'"))
                .containsEntry("status", "IN_REVIEW")
                .containsEntry("email", "adjuster2@demo.claimdesk.dev");
    }
}
