package com.kaungshanoo.claimdesk;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kaungshanoo.claimdesk.docs.OpenApiConfig;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Base for HTTP-level tests against a real PostgreSQL in Docker (Testcontainers). Every subclass shares one
 * Spring context and one database, so tests use unique emails instead of cleaning up.
 */
@SpringBootTest(
        properties = {
            "app.demo.enabled=true",
            "app.demo.password=" + ApiTestSupport.DEMO_PASSWORD,
            // Emails go to GreenMail (in-memory SMTP); tests trigger sending themselves
            "spring.mail.host=localhost",
            "spring.mail.port=3025",
            "app.notifications.scheduler-enabled=false",
            // Photo previews: tests stand in for the thumbnail Lambda by putting a preview in storage themselves
            "app.storage.thumbnails-enabled=true",
            // Every test signs in as the same demo adjuster in one shared context, so a limit would fail tests at
            // random; RateLimiterTest and RateLimitFilterTest cover it instead
            "app.rate-limit.requests-per-minute=0",
            "app.rate-limit.exports-per-minute=0",
            // API docs (OpenApiSpecTests): stable key order so the committed spec diffs cleanly, and only the
            // error responses each endpoint declares instead of every exception handler on every endpoint
            "springdoc.writer-with-order-by-keys=true",
            "springdoc.override-with-generic-response=false",
            "springdoc.default-produces-media-type=application/json"
        })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, OpenApiConfig.class})
public abstract class ApiTestSupport {

    protected static final String DEMO_PASSWORD = "demo-test-password";
    protected static final String DEMO_ADJUSTER = "adjuster@demo.claimdesk.dev";

    @Autowired
    protected MockMvc mvc;

    protected static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    protected ResultActions postJson(String path, String json, String token) throws Exception {
        var request = post(path).contentType(MediaType.APPLICATION_JSON).content(json);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mvc.perform(request);
    }

    protected ResultActions register(String email, String password, String extraJson) throws Exception {
        return postJson("/api/auth/register", """
                {"email": "%s", "password": "%s", "fullName": "Test User"%s}
                """.formatted(email, password, extraJson), null);
    }

    protected ResultActions login(String email, String password) throws Exception {
        return postJson("/api/auth/login", """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password), null);
    }

    /** Signs up a fresh customer and returns their access token. */
    protected String newCustomerToken() throws Exception {
        return tokenFrom(register(uniqueEmail(), "s3cret-pass", "").andExpect(status().isCreated()));
    }

    protected String adjusterToken() throws Exception {
        return tokenFrom(login(DEMO_ADJUSTER, DEMO_PASSWORD).andExpect(status().isOk()));
    }

    protected static String tokenFrom(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.token");
    }
}
