package com.cloudrecommendation.controller;

import com.cloudrecommendation.ai.GeminiClient;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Health", description = "Service liveness and capability status")
public class HealthController {

    public record HealthResponse(String status, String application, String version, boolean aiEnabled) {
    }

    private final GeminiClient gemini;

    public HealthController(GeminiClient gemini) {
        this.gemini = gemini;
    }

    @GetMapping("/api/health")
    @Operation(summary = "Check API status")
    public HealthResponse health() {
        return new HealthResponse("UP", "CloudWise - AI Cloud Vendor Recommendation System", "2.0.0", gemini.isEnabled());
    }
}
