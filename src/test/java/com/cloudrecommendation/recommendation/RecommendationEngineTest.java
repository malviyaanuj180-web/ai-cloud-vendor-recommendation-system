package com.cloudrecommendation.recommendation;

import com.cloudrecommendation.catalog.Options;
import com.cloudrecommendation.catalog.ProviderCatalog;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RecommendationEngineTest {

    private final ProviderCatalog catalog = new ProviderCatalog();
    private final RecommendationEngine engine = new RecommendationEngine(catalog, new PricingCalculator());

    @Test
    void providersHaveGenuinelyDifferentCostsAndRankings() {
        var req = new RecommendationRequest(
                "Web Application", 400, 4, 8, 100, "Medium", "Balanced", "India", "On-demand", 5.0, null);
        var res = engine.recommend(req);

        assertEquals(8, res.results().size());
        Set<Double> distinctCosts = new HashSet<>();
        res.results().forEach(r -> distinctCosts.add(r.monthlyCost()));
        assertTrue(distinctCosts.size() >= 6, "Expected distinct per-provider monthly costs");
        assertEquals("BEST_MATCH", res.results().get(0).recommendationStatus());
        assertEquals(1, res.results().get(0).rank());
        assertEquals(12, res.results().get(0).costProjection().size());
    }

    @Test
    void regionPenaltyAppliesWhenProviderHasNoRegionInArea() {
        var india = engine.recommend(new RecommendationRequest(
                "Web Application", 500, 4, 8, 100, "Medium", "Balanced", "India", "On-demand", 5.0, null));
        var alibaba = india.results().stream().filter(r -> r.id().equals("alibaba")).findFirst().orElseThrow();
        assertFalse(alibaba.regionAvailable());
        assertEquals(0, alibaba.regionsInArea());
    }

    @Test
    void commitmentReducesMonthlyCostForHyperscalers() {
        var onDemand = engine.recommend(new RecommendationRequest(
                "Machine Learning", 1000, 8, 32, 500, "High", "Performance", "Global", "On-demand", 0.0, null));
        var threeYear = engine.recommend(new RecommendationRequest(
                "Machine Learning", 1000, 8, 32, 500, "High", "Performance", "Global", "3-year", 0.0, null));

        double awsOnDemand = onDemand.results().stream().filter(r -> r.id().equals("aws")).findFirst().orElseThrow().monthlyCost();
        double awsThreeYear = threeYear.results().stream().filter(r -> r.id().equals("aws")).findFirst().orElseThrow().monthlyCost();
        assertTrue(awsThreeYear < awsOnDemand * 0.75, "3-year commitment should significantly cut AWS cost");
    }

    @Test
    void customWeightsAreNormalisedToHundred() {
        var res = engine.recommend(new RecommendationRequest(
                "Database", 600, 4, 16, 300, "Medium", "Balanced", "Europe", "1-year", 5.0,
                new Weights(10.0, 10.0, 0.0, 0.0, 0.0)));
        assertEquals(50.0, res.weights().budget());
        assertEquals(50.0, res.weights().workload());
    }

    @Test
    void supportsEveryWorkloadType() {
        for (String workload : Options.WORKLOADS) {
            var res = engine.recommend(new RecommendationRequest(
                    workload, 800, 4, 16, 200, "Medium", "Balanced", "Global", "On-demand", 5.0, null));
            assertEquals(8, res.results().size(), workload);
        }
    }
}
