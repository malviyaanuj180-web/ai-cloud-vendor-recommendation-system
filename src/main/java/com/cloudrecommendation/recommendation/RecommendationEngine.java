package com.cloudrecommendation.recommendation;

import com.cloudrecommendation.catalog.Options;
import com.cloudrecommendation.catalog.ProviderCatalog;
import com.cloudrecommendation.catalog.ProviderProfile;
import com.cloudrecommendation.recommendation.RecommendationResponse.Capabilities;
import com.cloudrecommendation.recommendation.RecommendationResponse.CostBreakdown;
import com.cloudrecommendation.recommendation.RecommendationResponse.ProjectionPoint;
import com.cloudrecommendation.recommendation.RecommendationResponse.ProviderRecommendation;
import com.cloudrecommendation.recommendation.RecommendationResponse.ScorePart;
import com.cloudrecommendation.recommendation.RecommendationResponse.Summary;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.cloudrecommendation.recommendation.PricingCalculator.round;

/**
 * Explainable multi-criteria recommendation engine.
 *
 * <p>Each provider gets a score out of 100 made of five weighted dimensions:
 * budget compatibility, workload fit, scalability, reliability and priority fit.
 * Weights default to a preset derived from the user's priority and can be tuned
 * freely ("what-if" analysis). Providers without a region in the requested
 * geography receive a fixed penalty.</p>
 */
@Service
public class RecommendationEngine {

    static final int REGION_PENALTY = 15;
    static final double DEFAULT_GROWTH_PERCENT = 5.0;

    private final ProviderCatalog catalog;
    private final PricingCalculator pricing;

    public RecommendationEngine(ProviderCatalog catalog, PricingCalculator pricing) {
        this.catalog = catalog;
        this.pricing = pricing;
    }

    /** Validate enumerations and fill in defaults. */
    public RecommendationRequest normalise(RecommendationRequest r) {
        String priority = Options.canonical(r.priority(), Options.PRIORITIES, "Priority", null);
        Weights weights = (r.weights() == null ? Weights.presetFor(priority) : r.weights())
                .normalised(priority);
        return new RecommendationRequest(
                Options.canonical(r.workload(), Options.WORKLOADS, "Workload", null),
                r.budget(), r.cpu(), r.ram(), r.storage(),
                Options.canonical(r.traffic(), Options.TRAFFIC, "Traffic", null),
                priority,
                Options.canonical(r.region(), Options.REGIONS, "Region", "Global"),
                Options.canonical(r.commitment(), Options.COMMITMENTS, "Commitment", "On-demand"),
                r.growthRatePercent() == null ? DEFAULT_GROWTH_PERCENT : r.growthRatePercent(),
                weights);
    }

    private record Candidate(ProviderProfile provider, CostBreakdown cost, double monthly) {
    }

    public RecommendationResponse recommend(RecommendationRequest raw) {
        RecommendationRequest in = normalise(raw);
        Weights w = in.weights();
        String workloadKey = Options.workloadKey(in.workload());
        int egressGb = catalog.egressGbFor(in.traffic());

        List<Candidate> candidates = catalog.providers().stream()
                .map(p -> {
                    CostBreakdown cost = pricing.monthlyCost(
                            p, workloadKey, in.cpu(), in.ram(), in.storage(), egressGb, in.commitment());
                    return new Candidate(p, cost, round(cost.total()));
                })
                .toList();

        double minCost = candidates.stream().mapToDouble(Candidate::monthly).min().orElse(0);
        double maxCost = candidates.stream().mapToDouble(Candidate::monthly).max().orElse(0);

        List<ProviderRecommendation> unranked = new ArrayList<>();
        for (Candidate c : candidates) {
            unranked.add(score(c, in, w, workloadKey, minCost, maxCost));
        }

        unranked.sort(Comparator.comparingInt(ProviderRecommendation::score).reversed()
                .thenComparingDouble(ProviderRecommendation::monthlyCost));

        List<ProviderRecommendation> ranked = new ArrayList<>();
        for (int i = 0; i < unranked.size(); i++) {
            ranked.add(withRank(unranked.get(i), i + 1));
        }

        return new RecommendationResponse(
                UUID.randomUUID().toString(),
                Instant.now(),
                "USD",
                catalog.version(),
                catalog.disclaimer(),
                in,
                w,
                summarise(ranked, in),
                ranked);
    }

    private ProviderRecommendation score(
            Candidate c, RecommendationRequest in, Weights w,
            String workloadKey, double minCost, double maxCost) {

        ProviderProfile p = c.provider();
        double cost = c.monthly();
        int workloadRating = p.rating(workloadKey);
        int scalability = p.rating("scalability");
        int reliability = p.rating("reliability");
        int ecosystem = p.rating("ecosystem");
        int costEfficiency = maxCost <= minCost ? 5
                : (int) Math.round(5 - 4 * (cost - minCost) / (maxCost - minCost));

        double budgetFraction = cost <= in.budget()
                ? 1.0
                : Math.max(0, 1 - (cost - in.budget()) / in.budget());
        double priorityFraction = switch (in.priority()) {
            case "Lowest Cost" -> cost <= 0 ? 1 : minCost / cost;
            case "Performance" -> workloadRating / 5.0;
            case "Scalability" -> scalability / 5.0;
            case "Reliability" -> reliability / 5.0;
            default -> (workloadRating + scalability + reliability + costEfficiency) / 20.0;
        };

        Map<String, ScorePart> breakdown = new LinkedHashMap<>();
        breakdown.put("budget_compatibility", part(budgetFraction, w.budget()));
        breakdown.put("workload_fit", part(workloadRating / 5.0, w.workload()));
        breakdown.put("scalability", part(scalability / 5.0, w.scalability()));
        breakdown.put("reliability", part(reliability / 5.0, w.reliability()));
        breakdown.put("priority_fit", part(priorityFraction, w.priority()));

        int regionsInArea = p.regionsIn(in.region());
        boolean regionAvailable = regionsInArea > 0;
        double raw = breakdown.values().stream().mapToDouble(ScorePart::points).sum();
        int score = (int) Math.round(Math.max(0, Math.min(100, raw - (regionAvailable ? 0 : REGION_PENALTY))));

        boolean withinBudget = cost <= in.budget();
        List<String> strengths = strengths(p, in, workloadRating, scalability, reliability,
                withinBudget, cost, minCost, regionsInArea);
        List<String> tradeoffs = tradeoffs(p, in, workloadRating, scalability, reliability,
                cost, regionsInArea);

        String service = serviceFor(p, workloadKey);
        String reason = reasonFor(p, in, service, workloadRating, withinBudget, cost);

        return new ProviderRecommendation(
                0, p.id(), p.name(), p.shortName(), p.color(),
                service, primaryServices(p, workloadKey),
                in.workload(), in.priority(),
                score, 100, breakdown,
                cost, round(cost * 12), "USD",
                c.cost(), projection(cost, in.growthRatePercent()),
                withinBudget,
                round(cost / in.budget() * 100),
                round(in.budget() - cost),
                round(Math.max(0, maxCost - cost)),
                new Capabilities(workloadRating, scalability, reliability, costEfficiency, ecosystem),
                strengths, tradeoffs, reason, reason, tradeoffs.get(0),
                null, regionAvailable, regionsInArea, p.freeTier(), p.website(), true);
    }

    private ScorePart part(double fraction, double weight) {
        double points = Math.round(Math.max(0, Math.min(1, fraction)) * weight * 10) / 10.0;
        double pct = weight <= 0 ? 0 : round(points * 100 / weight);
        return new ScorePart(points, weight, pct);
    }

    private List<ProjectionPoint> projection(double monthly, double growthPercent) {
        List<ProjectionPoint> points = new ArrayList<>(12);
        double g = growthPercent / 100.0;
        for (int m = 1; m <= 12; m++) {
            points.add(new ProjectionPoint(m, round(monthly * Math.pow(1 + g, m - 1))));
        }
        return points;
    }

    private ProviderRecommendation withRank(ProviderRecommendation r, int rank) {
        String status = rank == 1 ? "BEST_MATCH" : rank <= 3 ? "STRONG_ALTERNATIVE" : "ALTERNATIVE";
        return new ProviderRecommendation(
                rank, r.id(), r.provider(), r.shortName(), r.color(), r.service(), r.primaryServices(),
                r.workload(), r.priority(), r.score(), r.scoreOutOf(), r.scoreBreakdown(),
                r.monthlyCost(), r.annualCost(), r.currency(), r.costBreakdown(), r.costProjection(),
                r.withinBudget(), r.budgetUtilizationPercent(), r.budgetRemainingOrOverage(),
                r.savingsVsHighestEstimate(), r.capabilities(), r.strengths(), r.tradeoffs(),
                r.reason(), r.description(), r.tradeoff(), status, r.regionAvailable(),
                r.regionsInArea(), r.freeTier(), r.website(), r.demo());
    }

    private Summary summarise(List<ProviderRecommendation> ranked, RecommendationRequest in) {
        ProviderRecommendation best = ranked.get(0);
        ProviderRecommendation cheapest = ranked.stream()
                .min(Comparator.comparingDouble(ProviderRecommendation::monthlyCost)).orElse(best);
        ProviderRecommendation topRated = ranked.stream()
                .max(Comparator.comparingInt((ProviderRecommendation r) ->
                                r.capabilities().workload() + r.capabilities().scalability()
                                        + r.capabilities().reliability())
                        .thenComparingInt(r -> r.capabilities().ecosystem()))
                .orElse(best);
        int within = (int) ranked.stream().filter(ProviderRecommendation::withinBudget).count();

        StringBuilder headline = new StringBuilder()
                .append(best.provider()).append(" is the best match for your ")
                .append(in.workload().toLowerCase()).append(" (score ").append(best.score())
                .append("/100, about $").append(String.format("%.0f", best.monthlyCost())).append("/month).");
        if (!cheapest.id().equals(best.id())) {
            headline.append(" ").append(cheapest.provider()).append(" is the cheapest option at about $")
                    .append(String.format("%.0f", cheapest.monthlyCost())).append("/month.");
        }
        if (within == 0) {
            headline.append(" No provider fits the $").append(String.format("%.0f", in.budget()))
                    .append(" budget; consider reducing resources or a longer commitment.");
        }
        return new Summary(best.id(), cheapest.id(), topRated.id(), within, headline.toString());
    }

    static String serviceFor(ProviderProfile p, String workloadKey) {
        return switch (workloadKey) {
            case "web" -> p.service("compute") + " + " + p.service("cdn");
            case "mobile" -> p.service("serverless") + " + " + p.service("database");
            case "ml" -> p.service("ml") + " + " + p.service("compute");
            case "analytics" -> p.service("analytics") + " + " + p.service("object_storage");
            case "database" -> p.service("database");
            case "devtest" -> p.service("compute") + " + " + p.service("kubernetes");
            case "storage" -> p.service("object_storage");
            default -> p.service("compute");
        };
    }

    static List<String> primaryServices(ProviderProfile p, String workloadKey) {
        List<String> keys = switch (workloadKey) {
            case "web" -> List.of("compute", "cdn", "database");
            case "mobile" -> List.of("serverless", "database", "object_storage");
            case "ml" -> List.of("ml", "compute", "object_storage");
            case "analytics" -> List.of("analytics", "object_storage", "compute");
            case "database" -> List.of("database", "compute", "monitoring");
            case "devtest" -> List.of("compute", "kubernetes", "monitoring");
            default -> List.of("object_storage", "cdn", "monitoring");
        };
        return keys.stream().map(p::service).toList();
    }

    private List<String> strengths(ProviderProfile p, RecommendationRequest in, int workload,
                                   int scalability, int reliability, boolean withinBudget,
                                   double cost, double minCost, int regionsInArea) {
        List<String> items = new ArrayList<>();
        if (workload >= 5) {
            items.add("Top-rated fit for " + in.workload().toLowerCase() + " workloads.");
        } else if (workload == 4) {
            items.add("Solid fit for " + in.workload().toLowerCase() + " workloads.");
        }
        if (withinBudget) {
            items.add(String.format("Fits your budget with $%.0f/month to spare.", in.budget() - cost));
        }
        if (cost <= minCost * 1.0001) {
            items.add("Lowest estimated monthly cost in this comparison.");
        }
        if (scalability >= 5 && reliability >= 5) {
            items.add("Excellent scalability and reliability track record.");
        }
        if (!"Global".equals(in.region()) && regionsInArea >= 2) {
            items.add(regionsInArea + " regions in " + in.region() + " for low latency and failover.");
        }
        if (p.discount(in.commitment()) > 0) {
            items.add(String.format("%.0f%% saving applied for a %s commitment.",
                    p.discount(in.commitment()) * 100, in.commitment()));
        }
        if (p.pros() != null && !p.pros().isEmpty()) {
            items.add(p.pros().get(0));
        }
        return items;
    }

    private List<String> tradeoffs(ProviderProfile p, RecommendationRequest in, int workload,
                                   int scalability, int reliability, double cost, int regionsInArea) {
        List<String> items = new ArrayList<>();
        if (cost > in.budget()) {
            items.add(String.format("Estimated cost exceeds your budget by $%.0f/month.", cost - in.budget()));
        }
        if (regionsInArea == 0) {
            items.add("No region in " + in.region() + " - expect higher latency and data-residency concerns.");
        } else if (!"Global".equals(in.region()) && regionsInArea == 1) {
            items.add("Only one region in " + in.region() + ", so limited in-country failover.");
        }
        if (workload <= 3) {
            items.add("Weaker managed-service fit for " + in.workload().toLowerCase() + ".");
        }
        if (scalability <= 3) {
            items.add("Less suited to very large or spiky scale.");
        }
        if (reliability <= 3) {
            items.add("Lower reliability rating than the hyperscalers.");
        }
        if ("On-demand".equals(in.commitment()) && p.discount("1-year") >= 0.3) {
            items.add(String.format("On-demand pricing; a 1-year commitment would save about %.0f%% on compute.",
                    p.discount("1-year") * 100));
        }
        if (p.cons() != null && !p.cons().isEmpty()) {
            items.add(p.cons().get(0));
        }
        if (items.isEmpty()) {
            items.add("Validate regional availability, quotas and current pricing before deployment.");
        }
        return items;
    }

    private String reasonFor(ProviderProfile p, RecommendationRequest in, String service,
                             int workloadRating, boolean withinBudget, double cost) {
        return String.format(
                "%s offers %s for %s, rated %d/5 for this workload. The estimated $%.0f/month %s your $%.0f budget, "
                        + "with scalability %d/5 and reliability %d/5.",
                p.name(), service, in.workload().toLowerCase(), workloadRating, cost,
                withinBudget ? "fits within" : "exceeds", in.budget(),
                p.rating("scalability"), p.rating("reliability"));
    }
}
