package com.kaungshanoo.claimdesk.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public liveness check the frontend uses to show whether the API is reachable. */
@RestController
@RequestMapping("/api")
@Tag(name = "Status")
public class PingController {

    @Operation(summary = "Check the API is up")
    @SecurityRequirements
    @GetMapping("/ping")
    Map<String, String> ping() {
        return Map.of("status", "ok");
    }
}
