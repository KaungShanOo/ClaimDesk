package com.kaungshanoo.claimdesk.docs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kaungshanoo.claimdesk.ApiTestSupport;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * The API docs are generated from the code, here rather than by the running server, so the deployed app doesn't
 * spend startup time or memory on them. The spec is committed where the frontend serves it (/docs/), and this test
 * fails when the code and the committed spec drift apart. To update the spec:
 *
 * <pre>./mvnw test -Dtest=OpenApiSpecTests -Dopenapi.write=true</pre>
 */
class OpenApiSpecTests extends ApiTestSupport {

    static final Path SPEC = Path.of("../frontend/public/docs/openapi.json");

    private static final ObjectMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    @Test
    void committedSpecMatchesTheCode() throws Exception {
        String body = mvc.perform(get("/v3/api-docs").header("Authorization", "Bearer " + adjusterToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String generated = JSON.writeValueAsString(JSON.readTree(body)) + "\n";

        if (Boolean.getBoolean("openapi.write")) {
            Files.createDirectories(SPEC.getParent());
            Files.writeString(SPEC, generated);
        }

        assertThat(Files.exists(SPEC))
                .as("No spec at %s. Run: ./mvnw test -Dtest=OpenApiSpecTests -Dopenapi.write=true", SPEC)
                .isTrue();
        JsonNode committed = JSON.readTree(Files.readString(SPEC));
        assertThat(committed)
                .as("The API changed but %s didn't. Run: ./mvnw test -Dtest=OpenApiSpecTests -Dopenapi.write=true", SPEC)
                .isEqualTo(JSON.readTree(generated));
    }
}
