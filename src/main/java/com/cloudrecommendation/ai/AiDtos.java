package com.cloudrecommendation.ai;

import com.cloudrecommendation.recommendation.RecommendationRequest;
import com.cloudrecommendation.recommendation.RecommendationResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class AiDtos {

    private AiDtos() {
    }

    public record StatusResponse(boolean geminiEnabled, String model) {
    }

    public record ArchitectRequest(
            @NotBlank(message = "Please describe your project or workload")
            @Size(min = 10, max = 2000, message = "Description must be between 10 and 2000 characters")
            String prompt) {
    }

    public record ComponentLayer(String layer, String service, String purpose) {
    }

    public record ArchitectureBlueprint(
            String providerId,
            String provider,
            List<ComponentLayer> components,
            String mermaid) {
    }

    public record ArchitectResponse(
            String source,
            RecommendationRequest requirements,
            List<String> assumptions,
            RecommendationResponse recommendation,
            ArchitectureBlueprint architecture,
            String narrative) {
    }
}
