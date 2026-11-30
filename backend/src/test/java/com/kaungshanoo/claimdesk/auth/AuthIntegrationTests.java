package com.kaungshanoo.claimdesk.auth;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kaungshanoo.claimdesk.ApiTestSupport;
import org.junit.jupiter.api.Test;

class AuthIntegrationTests extends ApiTestSupport {

    @Test
    void signUpReturnsATokenThatWorksForMe() throws Exception {
        String email = uniqueEmail();
        String response = register(email, "s3cret-pass", "")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value(not(emptyString())))
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(response, "$.token");

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void signUpIgnoresAnAttemptToChooseTheAdjusterRole() throws Exception {
        register(uniqueEmail(), "s3cret-pass", ", \"role\": \"ADJUSTER\"")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"));
    }

    @Test
    void signUpWithATakenEmailIsAConflict() throws Exception {
        String email = uniqueEmail();
        register(email, "s3cret-pass", "").andExpect(status().isCreated());

        register(email.toUpperCase(), "s3cret-pass", "")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An account with this email already exists"));
    }

    @Test
    void signUpWithInvalidFieldsListsEachProblem() throws Exception {
        register("not-an-email", "short", "")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void loginWorksWithTheRightPasswordAndFailsVaguelyOtherwise() throws Exception {
        String email = uniqueEmail();
        register(email, "s3cret-pass", "").andExpect(status().isCreated());

        login(email, "s3cret-pass").andExpect(status().isOk()).andExpect(jsonPath("$.token").exists());
        login(email, "wrong-pass")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
        login(uniqueEmail(), "s3cret-pass")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
    }

    @Test
    void meNeedsAValidToken() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void demoAdjusterCanLogIn() throws Exception {
        login(DEMO_ADJUSTER, DEMO_PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADJUSTER"));
    }
}
