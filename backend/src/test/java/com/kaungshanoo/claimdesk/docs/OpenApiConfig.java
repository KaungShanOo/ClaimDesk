package com.kaungshanoo.claimdesk.docs;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import java.util.Map;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * The spec's title, server and auth scheme. springdoc is a test-only dependency (see {@link OpenApiSpecTests}), so
 * this lives in test code too.
 */
@TestConfiguration(proxyBeanMethods = false)
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";

    /** Schema name for error bodies; an endpoint can reference it to declare a problem body for a 403. */
    public static final String PROBLEM = "Problem";

    @Bean
    OpenAPI claimDeskOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("ClaimDesk API")
                        .version("1")
                        .description("""
                                Insurance claims: customers submit claims and documents, adjusters review them.

                                Log in with `POST /api/auth/login` and send the returned token as \
                                `Authorization: Bearer <token>`. Errors use the problem format (RFC 9457); \
                                validation errors list a message per field in `errors`."""))
                // Relative, so the docs page calls the API on whatever host serves it
                .servers(List.of(new Server().url("/")))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                // Signed in by default; public endpoints opt out with an empty @SecurityRequirements
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    /**
     * Errors from the controllers are RFC 9457 problems, so the controllers only declare each error's status and
     * meaning, and this adds the shared body. Signed-in endpoints also get the 401 for a missing or expired token.
     */
    @Bean
    OpenApiCustomizer problemResponses() {
        return openApi -> {
            openApi.getComponents().addSchemas(PROBLEM, problemSchema());
            var problemContent = new Content().addMediaType(
                    "application/problem+json", new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + PROBLEM)));
            openApi.getPaths().values().forEach(path -> path.readOperations().forEach(operation -> {
                boolean signedIn = operation.getSecurity() == null || !operation.getSecurity().isEmpty();
                if (signedIn) {
                    operation.getResponses().putIfAbsent("401", new ApiResponse().description("Missing or expired token"));
                }
                operation.getResponses().forEach((code, response) -> {
                    // springdoc gives every response the success body. Errors from the controllers are problems;
                    // Spring Security's 401 (no token) and 403 (wrong role) aren't problems.
                    boolean declaresProblem = response.getContent() != null
                            && response.getContent().containsKey("application/problem+json");
                    if (code.equals("401") || code.equals("403") && !declaresProblem) {
                        response.setContent(null);
                    } else if (code.startsWith("4")) {
                        response.setContent(problemContent);
                    }
                });
            }));
        };
    }

    private static Schema<?> problemSchema() {
        return new ObjectSchema()
                .description("An error (RFC 9457)")
                .addProperty("type", new StringSchema().example("about:blank"))
                .addProperty("title", new StringSchema().example("Bad Request"))
                .addProperty("status", new IntegerSchema().example(400))
                .addProperty("detail", new StringSchema().example("Some fields are invalid"))
                .addProperty("instance", new StringSchema().example("/api/claims"))
                .addProperty("errors", new ObjectSchema()
                        .description("Validation errors only: a message per invalid field")
                        .additionalProperties(new StringSchema())
                        .example(Map.of("description", "must be between 20 and 2000 characters")));
    }
}
