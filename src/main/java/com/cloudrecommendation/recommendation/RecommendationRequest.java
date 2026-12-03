package com.cloudrecommendation.recommendation;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * Workload requirements submitted by the user (or extracted by the AI architect).
 */
public record RecommendationRequest(
        @Schema(example = "Machine Learning")
        @NotBlank(message = "Workload is required") String workload,

        @Schema(example = "500")
        @DecimalMin(value = "1.0", message = "Budget must be at least 1 USD")
        @DecimalMax(value = "10000000", message = "Budget is unrealistically large") double budget,

        @Schema(example = "4")
        @Min(value = 1, message = "CPU must be at least 1 vCPU")
        @Max(value = 256, message = "CPU must be at most 256 vCPUs") int cpu,

        @Schema(example = "16")
        @Min(value = 1, message = "RAM must be at least 1 GB")
        @Max(value = 4096, message = "RAM must be at most 4096 GB") int ram,

        @Schema(example = "250")
        @Min(value = 1, message = "Storage must be at least 1 GB")
        @Max(value = 1000000, message = "Storage must be at most 1,000,000 GB") int storage,

        @Schema(example = "High")
        @NotBlank(message = "Traffic is required") String traffic,

        @Schema(example = "Performance")
        @NotBlank(message = "Priority is required") String priority,

        @Schema(example = "India", description = "Global, India, North America, Europe or Asia Pacific")
        String region,

        @Schema(example = "On-demand", description = "On-demand, 1-year or 3-year")
        String commitment,

        @Schema(example = "5", description = "Expected month-over-month growth used for the 12-month projection")
        @DecimalMin(value = "0", message = "Growth rate cannot be negative")
        @DecimalMax(value = "100", message = "Growth rate must be at most 100%") Double growthRatePercent,

        @Valid Weights weights) {

    public RecommendationRequest withWeights(Weights newWeights) {
        return new RecommendationRequest(workload, budget, cpu, ram, storage, traffic, priority,
                region, commitment, growthRatePercent, newWeights);
    }
}
