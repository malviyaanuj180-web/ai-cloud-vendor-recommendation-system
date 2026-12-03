package com.cloudrecommendation.export;

import com.cloudrecommendation.recommendation.RecommendationEngine;
import com.cloudrecommendation.recommendation.RecommendationRequest;
import com.cloudrecommendation.recommendation.RecommendationResponse;
import com.cloudrecommendation.recommendation.RecommendationResponse.ProviderRecommendation;
import org.springframework.stereotype.Service;

/**
 * Renders a portable Markdown executive report from a recommendation run.
 */
@Service
public class MarkdownReportService {

    private final RecommendationEngine engine;

    public MarkdownReportService(RecommendationEngine engine) {
        this.engine = engine;
    }

    public String generate(RecommendationRequest request) {
        RecommendationResponse res = engine.recommend(request);
        var in = res.input();
        var w = res.weights();

        StringBuilder sb = new StringBuilder();
        sb.append("# CloudWise Cloud Vendor Recommendation Report\n\n");
        sb.append("- **Generated:** ").append(res.generatedAt()).append("\n");
        sb.append("- **Catalog version:** ").append(res.catalogVersion()).append("\n");
        sb.append("- **Request ID:** `").append(res.requestId()).append("`\n\n");

        sb.append("## Executive Summary\n\n");
        sb.append("> ").append(res.summary().headline()).append("\n\n");

        sb.append("## Workload Requirements\n\n");
        sb.append("| Parameter | Value |\n|---|---|\n");
        sb.append("| Workload | ").append(in.workload()).append(" |\n");
        sb.append("| Monthly Budget | $").append(String.format("%.2f", in.budget())).append(" USD |\n");
        sb.append("| Compute | ").append(in.cpu()).append(" vCPU / ").append(in.ram()).append(" GB RAM |\n");
        sb.append("| Storage | ").append(in.storage()).append(" GB |\n");
        sb.append("| Traffic | ").append(in.traffic()).append(" |\n");
        sb.append("| Priority | ").append(in.priority()).append(" |\n");
        sb.append("| Region | ").append(in.region()).append(" |\n");
        sb.append("| Commitment | ").append(in.commitment()).append(" |\n");
        sb.append("| Scoring Weights | Budget ").append(w.budget()).append("%, Workload ").append(w.workload())
                .append("%, Scalability ").append(w.scalability()).append("%, Reliability ").append(w.reliability())
                .append("%, Priority ").append(w.priority()).append("% |\n\n");

        sb.append("## Ranked Providers\n\n");
        sb.append("| Rank | Provider | Recommended Service | Score | Est. Monthly (USD) | Est. Annual (USD) | Within Budget |\n");
        sb.append("|---:|---|---|---:|---:|---:|---|\n");
        for (ProviderRecommendation r : res.results()) {
            sb.append("| #").append(r.rank())
                    .append(" | **").append(r.provider()).append("**")
                    .append(" | ").append(r.service())
                    .append(" | ").append(r.score()).append("/100")
                    .append(" | $").append(String.format("%.2f", r.monthlyCost()))
                    .append(" | $").append(String.format("%.2f", r.annualCost()))
                    .append(" | ").append(r.withinBudget() ? "Yes" : "No")
                    .append(" |\n");
        }

        sb.append("\n## Top 3 Deep Dive\n\n");
        res.results().stream().limit(3).forEach(r -> {
            sb.append("### #").append(r.rank()).append(" ").append(r.provider())
                    .append(" — ").append(r.score()).append("/100 ($")
                    .append(String.format("%.2f", r.monthlyCost())).append("/mo)\n\n");
            sb.append(r.reason()).append("\n\n");
            sb.append("- **Cost breakdown:** Compute $").append(r.costBreakdown().compute())
                    .append(", Memory $").append(r.costBreakdown().memory())
                    .append(", Storage $").append(r.costBreakdown().storage())
                    .append(", Egress $").append(r.costBreakdown().egress())
                    .append(", Platform $").append(r.costBreakdown().platform());
            if (r.costBreakdown().discount() < 0) {
                sb.append(", Commitment discount $").append(r.costBreakdown().discount());
            }
            sb.append("\n");
            sb.append("- **Strengths:** ").append(String.join("; ", r.strengths())).append("\n");
            sb.append("- **Trade-offs:** ").append(String.join("; ", r.tradeoffs())).append("\n");
            sb.append("- **Free tier:** ").append(r.freeTier()).append("\n\n");
        });

        sb.append("---\n\n");
        sb.append("*Disclaimer:* ").append(res.disclaimer()).append("\n");
        return sb.toString();
    }
}
