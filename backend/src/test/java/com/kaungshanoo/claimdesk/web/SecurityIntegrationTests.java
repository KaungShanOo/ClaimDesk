package com.kaungshanoo.claimdesk.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kaungshanoo.claimdesk.ApiTestSupport;
import org.junit.jupiter.api.Test;

class SecurityIntegrationTests extends ApiTestSupport {

    @Test
    void pingIsPublic() throws Exception {
        mvc.perform(get("/api/ping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
    }

    @Test
    void otherEndpointsNeedAToken() throws Exception {
        mvc.perform(get("/api/claims")).andExpect(status().isUnauthorized());
    }
}
