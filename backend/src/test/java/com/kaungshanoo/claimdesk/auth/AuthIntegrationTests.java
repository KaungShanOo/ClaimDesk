package com.kaungshanoo.claimdesk.auth;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kaungshanoo.claimdesk.TestcontainersConfiguration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Full HTTP flow against a real PostgreSQL in Docker (Testcontainers). */
@SpringBootTest(properties = {"app.demo.enabled=true", "app.demo.password=demo-test-password"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthIntegrationTests {

    @Autowired
    MockMvc mvc;

    static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    ResultActions register(String email, String password, String extraJson) throws Exception {
        String body = """
                {"email": "%s", "password": "%s", "fullName": "Test User"%s}
                """.formatted(email, password, extraJson);
        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    ResultActions login(String email, String password) throws Exception {
        String body = """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password);
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body));
    }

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
        login("adjuster@demo.claimdesk.dev", "demo-test-password")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADJUSTER"));
    }
}
