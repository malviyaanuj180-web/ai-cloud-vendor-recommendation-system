package com.cloudrecommendation.controller;

import com.cloudrecommendation.history.HistoryService;
import com.cloudrecommendation.recommendation.CostEstimateService;
import com.cloudrecommendation.recommendation.CostEstimateService.CostEstimateRequest;
import com.cloudrecommendation.recommendation.CostEstimateService.CostEstimateResponse;
import com.cloudrecommendation.recommendation.RecommendationEngine;
import com.cloudrecommendation.recommendation.RecommendationRequest;
import com.cloudrecommendation.recommendation.RecommendationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
@Tag(name = "Recommendations", description = "Multi-criteria cloud provider ranking and cost estimation")
public class RecommendationController {

    private final RecommendationEngine engine;
    private final CostEstimateService costEstimateService;
    private final HistoryService historyService;

    public RecommendationController(
            RecommendationEngine engine,
            CostEstimateService costEstimateService,
            HistoryService historyService) {
        this.engine = engine;
        this.costEstimateService = costEstimateService;
        this.historyService = historyService;
    }

    @PostMapping("/api/recommendations")
    @Operation(summary = "Score and rank all 8 cloud providers for the given workload requirements")
    public RecommendationResponse recommend(
            @Valid @RequestBody RecommendationRequest request,
            @AuthenticationPrincipal UserDetails principal) {
        RecommendationResponse response = engine.recommend(request);
        historyService.record(
                Optional.ofNullable(principal).map(UserDetails::getUsername),
                response,
                "form");
        return response;
    }

    @PostMapping("/api/cost-estimate")
    @Operation(summary = "Estimate monthly and annual cloud cost for a single provider")
    public CostEstimateResponse estimateCost(@Valid @RequestBody CostEstimateRequest request) {
        return costEstimateService.estimate(request);
    }
}
