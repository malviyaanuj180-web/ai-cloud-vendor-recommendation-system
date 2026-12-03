package com.cloudrecommendation.ai;

import com.cloudrecommendation.catalog.ProviderCatalog;
import com.cloudrecommendation.export.MarkdownReportService;
import com.cloudrecommendation.export.TerraformExportService;
import com.cloudrecommendation.recommendation.PricingCalculator;
import com.cloudrecommendation.recommendation.RecommendationEngine;
import com.cloudrecommendation.recommendation.RecommendationRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AiAndExportTest {

    private final ProviderCatalog catalog = new ProviderCatalog();
    private final RecommendationEngine engine = new RecommendationEngine(catalog, new PricingCalculator());

    @Test
    void ruleBasedArchitectExtractsRequirementsAndBuildsBlueprint() {
        var gemini = new GeminiClient("", "gemini-2.5-flash", 5, new ObjectMapper());
        var service = new AiArchitectService(
                gemini, new RuleBasedPromptParser(), engine, catalog, new ArchitectureBlueprintBuilder());

        var res = service.architect("Food delivery mobile app for 50,000 users in India with image uploads, budget $350/month");

        assertEquals("rules", res.source());
        assertEquals("Mobile Application", res.requirements().workload());
        assertEquals("India", res.requirements().region());
        assertEquals("High", res.requirements().traffic());
        assertEquals(350.0, res.requirements().budget());
        assertFalse(res.assumptions().isEmpty());
        assertFalse(res.architecture().components().isEmpty());
        assertTrue(res.architecture().mermaid().startsWith("flowchart LR"));
        assertFalse(res.narrative().isBlank());
    }

    @Test
    void terraformExportSupportsAllEightProviders() {
        var tf = new TerraformExportService(catalog, engine);
        var req = new RecommendationRequest(
                "Web Application", 300, 4, 8, 100, "Medium", "Balanced", "India", "On-demand", 5.0, null);

        for (var p : catalog.providers()) {
            var generated = tf.generate(p.id(), req);
            assertEquals("cloudwise-" + p.id() + "-main.tf", generated.filename());
            assertTrue(generated.content().contains("terraform {"), p.id());
            assertTrue(generated.content().contains("provider \""), p.id());
        }
    }

    @Test
    void markdownReportIncludesRankedTableAndDisclaimer() {
        var md = new MarkdownReportService(engine);
        String report = md.generate(new RecommendationRequest(
                "Data Analytics", 700, 8, 32, 500, "High", "Performance", "Europe", "1-year", 5.0, null));

        assertTrue(report.contains("# CloudWise Cloud Vendor Recommendation Report"));
        assertTrue(report.contains("## Ranked Providers"));
        assertTrue(report.contains("*Disclaimer:*"));
    }
}
