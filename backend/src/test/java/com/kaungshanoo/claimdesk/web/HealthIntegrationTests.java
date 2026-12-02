package com.kaungshanoo.claimdesk.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kaungshanoo.claimdesk.ApiTestSupport;
import org.junit.jupiter.api.Test;

class HealthIntegrationTests extends ApiTestSupport {

    /**
     * The tests' SMTP server (GreenMail) only runs inside the notification tests, so here nothing listens on the mail
     * port, like on hosts that block SMTP. Email goes through the outbox and retries, so a mail outage mustn't make
     * the host think the API is down and keep restarting it.
     */
    @Test
    void healthIsUpWhenTheMailServerIsUnreachable() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
