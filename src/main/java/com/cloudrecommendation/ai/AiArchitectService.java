package com.cloudrecommendation.ai;

import com.cloudrecommendation.ai.AiDtos.ArchitectResponse;
import com.cloudrecommendation.ai.AiDtos.ArchitectureBlueprint;
import com.cloudrecommendation.ai.AiDtos.StatusResponse;
import com.cloudrecommendation.catalog.ProviderCatalog;
import com.cloudrecommendation.catalog.ProviderProfile;
import com.cloudrecommendation.recommendation.RecommendationEngine;
import com.cloudrecommendation.recommendation.RecommendationRequest;
import com.cloudrecommendation.recommendation.RecommendationResponse;
import com.cloudrecommendation.recommendation.RecommendationResponse.ProviderRecommendation;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Orchestrates the AI Cloud Architect: parses a plain-English description via Gemini
 * (or the rule-based fallback), runs the deterministic recommendation engine, and builds
 * a tailored architecture blueprint and narrative.
 */
@Service
public class AiArchitectService {

    private final GeminiClient gemini;
    private final RuleBasedPromptParser ruleParser;
    private final RecommendationEngine engine;
    private final ProviderCatalog catalog;
    private final ArchitectureBlueprintBuilder blueprints;

    public AiArchitectService(
            GeminiClient gemini,
            RuleBasedPromptParser ruleParser,
            RecommendationEngine engine,
            ProviderCatalog catalog,
            ArchitectureBlueprintBuilder blueprints) {
        this.gemini = gemini;
        this.ruleParser = ruleParser;
        this.engine = engine;
        this.catalog = catalog;
        this.blueprints = blueprints;
    }

    public StatusResponse status() {
        return new StatusResponse(gemini.isEnabled(), gemini.model());
    }

    public ArchitectResponse architect(String prompt) {
        Optional<GeminiClient.GeminiExtraction> ai = gemini.extractRequirements(prompt);

        String source;
        RecommendationRequest rawReq;
        List<String> assumptions;
        String aiNarrative;

        if (ai.isPresent()) {
            source = "gemini";
            rawReq = ai.get().requirements();
            assumptions = ai.get().assumptions();
            aiNarrative = ai.get().narrative();
        } else {
            source = "rules";
            var parsed = ruleParser.parse(prompt);
            rawReq = parsed.requirements();
            assumptions = parsed.assumptions();
            aiNarrative = "";
        }

        RecommendationResponse recommendation = engine.recommend(rawReq);
        ProviderRecommendation top = recommendation.results().get(0);
        ProviderProfile profile = catalog.require(top.id());
        ArchitectureBlueprint blueprint = blueprints.build(profile, recommendation.input().workload());

        String narrative = (aiNarrative != null && !aiNarrative.isBlank())
                ? aiNarrative + "\n\n" + recommendationSummaryParagraph(recommendation, top)
                : buildRuleNarrative(recommendation, top);

        return new ArchitectResponse(source, recommendation.input(), assumptions, recommendation, blueprint, narrative);
    }

    private String recommendationSummaryParagraph(RecommendationResponse rec, ProviderRecommendation top) {
        return "**Top Match — " + top.provider() + "** (" + top.score() + "/100, ~$"
                + String.format("%.0f", top.monthlyCost()) + "/month): " + top.reason();
    }

    private String buildRuleNarrative(RecommendationResponse rec, ProviderRecommendation top) {
        var in = rec.input();
        ProviderRecommendation runnerUp = rec.results().size() > 1 ? rec.results().get(1) : null;

        StringBuilder sb = new StringBuilder();
        sb.append("Based on your description, we sized this as a **").append(in.workload())
                .append("** workload running on **").append(in.cpu()).append(" vCPU / ")
                .append(in.ram()).append(" GB RAM / ").append(in.storage()).append(" GB storage** with **")
                .append(in.traffic()).append("** traffic in **").append(in.region())
                .append("**, targeting a monthly budget of **$").append(String.format("%.0f", in.budget())).append("**.\n\n");

        sb.append("**").append(top.provider()).append("** ranks #1 with a score of **")
                .append(top.score()).append("/100** at an estimated **$")
                .append(String.format("%.2f", top.monthlyCost())).append("/month** using ")
                .append(top.service()).append(". ");
        if (top.withinBudget()) {
            sb.append("It stays within your budget with $")
                    .append(String.format("%.0f", top.budgetRemainingOrOverage())).append("/month of headroom.");
        } else {
            sb.append("It is above your target budget by $")
                    .append(String.format("%.0f", Math.abs(top.budgetRemainingOrOverage())))
                    .append("/month — switching to a 1-year commitment or trimming compute can close the gap.");
        }

        if (runnerUp != null) {
            sb.append("\n\n**Strong alternative:** **").append(runnerUp.provider())
                    .append("** (score ").append(runnerUp.score()).append("/100, ~$")
                    .append(String.format("%.0f", runnerUp.monthlyCost())).append("/month). ");
        }
        sb.append("Key next steps:\n")
                .append("- Review the layered architecture below and download the starter Terraform template.\n")
                .append("- Use **Fine-tune in Recommender** to adjust weights, commitment or growth rate.");
        return sb.toString();
    }
}
