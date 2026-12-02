package com.cloudrecommendation.service;

import com.cloudrecommendation.dto.CloudRecommendationRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RecommendationService {

    /*
     * Illustrative USD demo rates and capability ratings.
     * These are not official provider prices or measured benchmarks.
     * Keep this disclaimer visible in API responses and in the frontend.
     */
    private final List<Map<String, Object>> providers = List.of(
            provider("aws", "AWS", 24, 5, 5, 5, 5, 5, 5),
            provider("azure", "Microsoft Azure", 27, 5, 4, 5, 5, 5, 5),
            provider("gcp", "Google Cloud", 22, 5, 5, 5, 5, 5, 4),
            provider("oci", "Oracle Cloud", 20, 4, 4, 5, 4, 4, 5),
            provider("ibm", "IBM Cloud", 25, 4, 4, 5, 4, 5, 5),
            provider("digitalocean", "DigitalOcean", 12, 4, 3, 3, 3, 3, 4),
            provider("linode", "Akamai Cloud", 13, 4, 3, 3, 3, 3, 4),
            provider("alibaba", "Alibaba Cloud", 18, 4, 4, 4, 4, 4, 4)
    );

    private record Candidate(
            Map<String, Object> provider,
            double monthlyCost,
            int workloadRating,
            int scalabilityRating,
            int reliabilityRating
    ) {}

    private Map<String, Object> provider(
            String id,
            String name,
            double base,
            int web,
            int ml,
            int database,
            int analytics,
            int scalability,
            int reliability
    ) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("id", id);
        p.put("name", name);
        p.put("base", base);
        p.put("web", web);
        p.put("ml", ml);
        p.put("database", database);
        p.put("analytics", analytics);
        p.put("scalability", scalability);
        p.put("reliability", reliability);
        return Map.copyOf(p);
    }

    /**
     * Main explainable recommendation engine.
     *
     * Score weights:
     * - Budget compatibility: 30 points
     * - Workload fit: 30 points
     * - Scalability: 15 points
     * - Reliability: 15 points
     * - User priority fit: 10 points
     *
     * Total possible score: 100.
     */
    public List<Map<String, Object>> recommend(CloudRecommendationRequest request) {
        String workload = request.workload().trim();
        String traffic = request.traffic().trim().toLowerCase();
        String priority = request.priority().trim().toLowerCase();

        int trafficGb = switch (traffic) {
            case "low" -> 100;
            case "medium" -> 500;
            case "high" -> 2000;
            case "very high" -> 10000;
            default -> throw new IllegalArgumentException(
                    "Traffic must be Low, Medium, High, or Very High");
        };

        String workloadKey = workloadKey(workload);
        List<Candidate> candidates = new ArrayList<>();

        for (Map<String, Object> p : providers) {
            double cpuCost = request.cpu() * 0.03 * 730;
            double ramCost = request.ram() * 0.004 * 730;
            double storageCost = request.storage() * 0.02;
            double trafficCost = trafficGb * 0.05;

            // Illustrative formula only; not a live provider pricing API.
            double monthlyCost = round(
                    ((Number) p.get("base")).doubleValue()
                            + cpuCost + ramCost + storageCost + trafficCost
            );

            candidates.add(new Candidate(
                    p,
                    monthlyCost,
                    (int) p.get(workloadKey),
                    (int) p.get("scalability"),
                    (int) p.get("reliability")
            ));
        }

        double minimumCost = candidates.stream()
                .mapToDouble(Candidate::monthlyCost)
                .min()
                .orElse(0);
        double maximumCost = candidates.stream()
                .mapToDouble(Candidate::monthlyCost)
                .max()
                .orElse(0);

        List<Map<String, Object>> results = new ArrayList<>();

        for (Candidate candidate : candidates) {
            double cost = candidate.monthlyCost();
            int workloadRating = candidate.workloadRating();
            int scalabilityRating = candidate.scalabilityRating();
            int reliabilityRating = candidate.reliabilityRating();

            int budgetPoints = budgetPoints(cost, request.budget());
            int workloadPoints = workloadRating * 6;
            int scalabilityPoints = scalabilityRating * 3;
            int reliabilityPoints = reliabilityRating * 3;
            int priorityPoints = priorityPoints(
                    priority, cost, minimumCost,
                    workloadRating, scalabilityRating, reliabilityRating
            );

            int score = Math.min(100,
                    budgetPoints + workloadPoints + scalabilityPoints
                            + reliabilityPoints + priorityPoints);

            boolean withinBudget = cost <= request.budget();
            double budgetUtilization = round((cost / request.budget()) * 100.0);
            double savingsVsMostExpensive = round(Math.max(0, maximumCost - cost));
            double budgetGap = round(request.budget() - cost);

            List<String> strengths = strengths(
                    workloadRating, scalabilityRating, reliabilityRating,
                    cost, request.budget()
            );
            List<String> tradeoffs = tradeoffs(
                    workloadRating, scalabilityRating, reliabilityRating,
                    cost, request.budget()
            );

            Map<String, Object> breakdown = new LinkedHashMap<>();
            breakdown.put("budget_compatibility", scorePart(budgetPoints, 30));
            breakdown.put("workload_fit", scorePart(workloadPoints, 30));
            breakdown.put("scalability", scorePart(scalabilityPoints, 15));
            breakdown.put("reliability", scorePart(reliabilityPoints, 15));
            breakdown.put("priority_fit", scorePart(priorityPoints, 10));

            String reason = reasonFor(
                    workload, priority, withinBudget,
                    workloadRating, scalabilityRating, reliabilityRating
            );

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("id", candidate.provider().get("id"));
            result.put("provider", candidate.provider().get("name"));
            result.put("service", serviceFor(workload));
            result.put("workload", workload);
            result.put("priority", priority);
            result.put("score", score);
            result.put("score_out_of", 100);
            result.put("score_breakdown", breakdown);
            result.put("monthly_cost", cost);
            result.put("annual_cost", round(cost * 12));
            result.put("currency", "USD");
            result.put("demo", true);
            result.put("price_disclaimer",
                    "Illustrative estimate based on demo rates; not an official quote or live provider price.");
            result.put("reason", reason);
            result.put("description", reason);
            result.put("strengths", strengths);
            result.put("tradeoffs", tradeoffs);
            result.put("within_budget", withinBudget);
            result.put("budget_utilization_percent", budgetUtilization);
            result.put("budget_remaining_or_overage", budgetGap);
            result.put("savings_vs_highest_estimate", savingsVsMostExpensive);
            result.put("estimatedMonthlyCostUSD", cost);
            result.put("capabilities", Map.of(
                    "workload", workloadRating,
                    "scalability", scalabilityRating,
                    "reliability", reliabilityRating
            ));

            // Preserve the existing frontend/controller response contract.
            results.add(result);
        }

        results.sort(Comparator
                .<Map<String, Object>>comparingInt(r -> (int) r.get("score"))
                .reversed()
                .thenComparingDouble(r -> ((Number) r.get("monthly_cost")).doubleValue()));

        for (int i = 0; i < results.size(); i++) {
            Map<String, Object> result = results.get(i);
            result.put("rank", i + 1);
            result.put("recommendation_status",
                    i == 0 ? "BEST_MATCH" : (i < 3 ? "STRONG_ALTERNATIVE" : "ALTERNATIVE"));
        }

        return results;
    }

    private int budgetPoints(double cost, double budget) {
        if (cost <= budget) {
            return 30;
        }
        double overBudgetRatio = (cost - budget) / Math.max(1, budget);
        return Math.max(0, 30 - (int) Math.ceil(overBudgetRatio * 30));
    }

    private int priorityPoints(
            String priority,
            double cost,
            double minimumCost,
            int workload,
            int scalability,
            int reliability
    ) {
        return switch (priority) {
            case "lowest cost" -> minimumCost <= 0
                    ? 0 : (int) Math.round(10.0 * minimumCost / cost);
            case "performance" -> workload * 2;
            case "scalability" -> scalability * 2;
            case "reliability" -> reliability * 2;
            case "balanced" -> (int) Math.round(
                    ((workload + scalability + reliability) / 15.0) * 10.0);
            default -> throw new IllegalArgumentException(
                    "Priority must be Balanced, Lowest Cost, Performance, Scalability, or Reliability");
        };
    }

    private Map<String, Object> scorePart(int points, int maximum) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("points", points);
        part.put("maximum", maximum);
        part.put("percentage", round((points * 100.0) / maximum));
        return part;
    }

    private List<String> strengths(
            int workload,
            int scalability,
            int reliability,
            double cost,
            double budget
    ) {
        List<String> items = new ArrayList<>();
        if (workload >= 5) {
            items.add("Strong demo capability fit for the selected workload.");
        } else if (workload == 4) {
            items.add("Good demo capability fit for the selected workload.");
        }
        if (scalability >= 5) {
            items.add("Highest demo scalability rating in the provider profile.");
        }
        if (reliability >= 5) {
            items.add("Highest demo reliability rating in the provider profile.");
        }
        if (cost <= budget) {
            items.add("Estimated monthly cost is within the entered budget.");
        }
        if (items.isEmpty()) {
            items.add("Provides an alternative profile for comparison.");
        }
        return items;
    }

    private List<String> tradeoffs(
            int workload,
            int scalability,
            int reliability,
            double cost,
            double budget
    ) {
        List<String> items = new ArrayList<>();
        if (cost > budget) {
            items.add("Estimated monthly cost exceeds the entered budget by $"
                    + round(cost - budget) + ".");
        }
        if (workload <= 3) {
            items.add("Workload-fit demo rating is relatively limited.");
        }
        if (scalability <= 3) {
            items.add("Scalability demo rating is lower than some alternatives.");
        }
        if (reliability <= 3) {
            items.add("Reliability demo rating is lower than some alternatives.");
        }
        if (items.isEmpty()) {
            items.add("Validate regional availability, service limits and actual pricing before deployment.");
        }
        return items;
    }

    private String workloadKey(String workload) {
        return switch (workload.toLowerCase()) {
            case "web application", "mobile application", "development & testing" -> "web";
            case "machine learning" -> "ml";
            case "database" -> "database";
            case "data analytics" -> "analytics";
            case "storage & backup" -> "reliability";
            default -> throw new IllegalArgumentException("Unsupported workload type: " + workload);
        };
    }

    private String serviceFor(String workload) {
        return switch (workload.toLowerCase()) {
            case "machine learning" -> "AI / machine learning infrastructure";
            case "data analytics" -> "Data analytics and processing";
            case "database" -> "Managed database infrastructure";
            case "storage & backup" -> "Cloud object storage and backup";
            case "mobile application" -> "Application hosting and API infrastructure";
            case "development & testing" -> "Development and test environments";
            default -> "Cloud compute and application hosting";
        };
    }

    private String reasonFor(
            String workload,
            String priority,
            boolean withinBudget,
            int workloadRating,
            int scalability,
            int reliability
    ) {
        return "Recommended for " + workload
                + " with a demo workload-fit rating of " + workloadRating + "/5. "
                + (withinBudget
                    ? "The illustrative estimate fits the entered monthly budget. "
                    : "The illustrative estimate is above the entered monthly budget. ")
                + "The selected priority is " + priority
                + "; demo scalability rating is " + scalability
                + "/5 and demo reliability rating is " + reliability + "/5.";
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    // Legacy INR API retained for existing clients.
    public List<Map<String, Object>> recommend(
            double budget,
            int storage,
            String performance,
            String scalability
    ) {
        List<Map<String, Object>> legacy = new ArrayList<>();
        int requiredPerformance = rating(performance);
        int requiredScalability = rating(scalability);

        for (Map<String, Object> p : providers) {
            double legacyBaseCost = switch (String.valueOf(p.get("id"))) {
                case "aws" -> 1500;
                case "azure" -> 1600;
                case "gcp" -> 1400;
                case "oci" -> 1350;
                case "ibm" -> 1550;
                case "digitalocean" -> 700;
                case "linode" -> 750;
                case "alibaba" -> 1200;
                default -> 1500;
            };

            double cost = legacyBaseCost + storage * 2.0 + performanceSurcharge(performance);
            boolean withinBudget = cost <= budget;
            int performanceRating = (int) p.get("web");
            int scalabilityRating = (int) p.get("scalability");
            int score = (withinBudget ? 40 : 0)
                    + Math.max(0, 25 - Math.abs(performanceRating - requiredPerformance) * 10)
                    + Math.max(0, 25 - Math.abs(scalabilityRating - requiredScalability) * 10)
                    + Math.max(0, 10 - (int) (cost / 1000));

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", p.get("id"));
            item.put("provider", p.get("name"));
            item.put("estimatedMonthlyCostINR", cost);
            item.put("score", score);
            item.put("withinBudget", withinBudget);
            item.put("performanceRatingDemo", performanceRating);
            item.put("scalabilityRatingDemo", scalabilityRating);
            item.put("reasons", List.of("Legacy illustrative INR estimate"));
            legacy.add(item);
        }

        legacy.sort(Comparator
                .<Map<String, Object>>comparingInt(r -> (int) r.get("score"))
                .reversed()
                .thenComparingDouble(r -> ((Number) r.get("estimatedMonthlyCostINR")).doubleValue()));
        return legacy;
    }

    private int rating(String level) {
        return switch (level.toLowerCase()) {
            case "low" -> 1;
            case "medium" -> 3;
            case "high" -> 5;
            default -> throw new IllegalArgumentException("Level must be low, medium, or high");
        };
    }

    private double performanceSurcharge(String performance) {
        return switch (performance.toLowerCase()) {
            case "low" -> 0;
            case "medium" -> 500;
            case "high" -> 1000;
            default -> throw new IllegalArgumentException("Performance must be low, medium, or high");
        };
    }
}
