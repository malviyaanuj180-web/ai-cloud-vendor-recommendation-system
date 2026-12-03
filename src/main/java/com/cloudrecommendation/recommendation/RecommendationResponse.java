package com.cloudrecommendation.recommendation;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Full, explainable recommendation result.
 */
public record RecommendationResponse(
        String requestId,
        Instant generatedAt,
        String currency,
        String catalogVersion,
        String disclaimer,
        RecommendationRequest input,
        Weights weights,
        Summary summary,
        List<ProviderRecommendation> results) {

    public record Summary(
            String bestMatch,
            String cheapest,
            String highestRated,
            int withinBudgetCount,
            String headline) {
    }

    public record ScorePart(double points, double maximum, double percentage) {
    }

    public record CostBreakdown(
            double compute,
            double memory,
            double storage,
            double egress,
            double platform,
            double discount) {

        public double total() {
            return compute + memory + storage + egress + platform + discount;
        }
    }

    public record ProjectionPoint(int month, double cost) {
    }

    public record Capabilities(
            int workload,
            int scalability,
            int reliability,
            int costEfficiency,
            int ecosystem) {
    }

    public record ProviderRecommendation(
            int rank,
            String id,
            String provider,
            String shortName,
            String color,
            String service,
            List<String> primaryServices,
            String workload,
            String priority,
            int score,
            int scoreOutOf,
            Map<String, ScorePart> scoreBreakdown,
            double monthlyCost,
            double annualCost,
            String currency,
            CostBreakdown costBreakdown,
            List<ProjectionPoint> costProjection,
            boolean withinBudget,
            double budgetUtilizationPercent,
            double budgetRemainingOrOverage,
            double savingsVsHighestEstimate,
            Capabilities capabilities,
            List<String> strengths,
            List<String> tradeoffs,
            String reason,
            String description,
            String tradeoff,
            String recommendationStatus,
            boolean regionAvailable,
            int regionsInArea,
            String freeTier,
            String website,
            boolean demo) {
    }
}
