package com.kaungshanoo.claimdesk.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kaungshanoo.claimdesk.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class SecurityIntegrationTests extends ApiTestSupport {

    @Test
    void pingIsPublic() throws Exception {
        mvc.perform(get("/api/ping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
    }

    @Test
    void otherEndpointsNeedAToken() throws Exception {
        mvc.perform(get("/api/claims"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", startsWith("Bearer")))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Log in to continue."));
    }

    @Test
    void aBadTokenGetsAProblemSayingToLogInAgain() throws Exception {
        mvc.perform(get("/api/claims").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", startsWith("Bearer error=\"invalid_token\"")))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Your session has expired or isn't valid. Log in again."));
    }

    @Test
    void theWrongRoleGetsAProblem() throws Exception {
        postJson("/api/claims", """
                {"type": "AUTO", "incidentDate": "2026-01-01",
                 "description": "Rear-ended at a red light, bumper damaged", "amountClaimed": 100}
                """, adjusterToken())
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Your account can't do this."));
    }
}
