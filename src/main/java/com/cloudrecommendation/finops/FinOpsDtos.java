package com.cloudrecommendation.finops;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.util.List;
import java.util.Map;

/**
 * Request and response DTOs for CloudWise FinOps Lab:
 * 1) Multi-Cloud Split-Stack Optimizer
 * 2) Cloud Bill-Shock & Traffic-Spike Stress Simulator
 */
public final class FinOpsDtos {

    private FinOpsDtos() {
    }

    /* ---------------- 1. Multi-Cloud Split-Stack Optimizer ---------------- */

    public record SplitStackRequest(
            String workload,
            @Min(1) @Max(512) Integer cpu,
            @Min(1) @Max(2048) Integer ram,
            @Min(1) @Max(100000) Integer storageGb,
            @Min(0) @Max(50000) Integer databaseGb,
            @Min(0) @Max(500000) Integer egressGb,
            String region,
            String commitment
    ) {
        public String effectiveWorkload() {
            return (workload == null || workload.isBlank()) ? "Web Application" : workload.trim();
        }

        public int effectiveCpu() {
            return cpu == null ? 4 : cpu;
        }

        public int effectiveRam() {
            return ram == null ? 16 : ram;
        }

        public int effectiveStorageGb() {
            return storageGb == null ? 250 : storageGb;
        }

        public int effectiveDatabaseGb() {
            return databaseGb == null ? 100 : databaseGb;
        }

        public int effectiveEgressGb() {
            return egressGb == null ? 2000 : egressGb;
        }

        public String effectiveRegion() {
            return (region == null || region.isBlank()) ? "Global" : region.trim();
        }

        public String effectiveCommitment() {
            return (commitment == null || commitment.isBlank()) ? "On-demand" : commitment.trim();
        }
    }

    public record StackLayerChoice(
            String layer,
            String service,
            String providerId,
            String providerName,
            String shortName,
            String color,
            double monthlyCost,
            String reason
    ) {
    }

    public record SingleVendorSummary(
            String providerId,
            String providerName,
            String shortName,
            String color,
            double monthlyCost,
            double annualCost,
            double computeCost,
            double databaseCost,
            double storageEgressCost
    ) {
    }

    public record SplitStackResponse(
            String workload,
            String region,
            String commitment,
            double hybridMonthlyCost,
            double hybridAnnualCost,
            double crossCloudOverhead,
            int distinctProvidersUsed,
            SingleVendorSummary bestSingleVendor,
            SingleVendorSummary hyperscalerBaseline,
            double monthlySavingsVsSingle,
            double annualSavingsVsSingle,
            double savingsPercentVsSingle,
            double annualSavingsVsHyperscaler,
            double savingsPercentVsHyperscaler,
            String headline,
            List<StackLayerChoice> layers,
            List<SingleVendorSummary> singleVendorComparison,
            List<String> tradeoffs,
            String terraformSnippet
    ) {
    }

    /* ---------------- 2. Cloud Bill-Shock Stress Simulator ---------------- */

    public record BillShockRequest(
            String workload,
            @Min(1) @Max(512) Integer cpu,
            @Min(1) @Max(2048) Integer ram,
            @Min(1) @Max(100000) Integer storageGb,
            @Min(10) @Max(200000) Integer baselineEgressGb,
            String commitment,
            String scenario,
            @DecimalMin("1.0") @DecimalMax("50.0") Double computeMultiplier,
            @DecimalMin("1.0") @DecimalMax("50.0") Double egressMultiplier,
            @DecimalMin("1.0") @DecimalMax("20.0") Double storageMultiplier
    ) {
        public String effectiveWorkload() {
            return (workload == null || workload.isBlank()) ? "Web Application" : workload.trim();
        }

        public int effectiveCpu() {
            return cpu == null ? 4 : cpu;
        }

        public int effectiveRam() {
            return ram == null ? 16 : ram;
        }

        public int effectiveStorageGb() {
            return storageGb == null ? 250 : storageGb;
        }

        public int effectiveBaselineEgressGb() {
            return baselineEgressGb == null ? 500 : baselineEgressGb;
        }

        public String effectiveCommitment() {
            return (commitment == null || commitment.isBlank()) ? "On-demand" : commitment.trim();
        }

        public String effectiveScenario() {
            return (scenario == null || scenario.isBlank()) ? "viral_launch" : scenario.trim().toLowerCase();
        }
    }

    public record ShockMultipliers(
            double compute,
            double egress,
            double storage
    ) {
    }

    public record ProviderShockResult(
            String providerId,
            String providerName,
            String shortName,
            String color,
            double baselineMonthlyCost,
            double shockMonthlyCost,
            double billIncreaseUsd,
            double billMultiplier,
            double computeShockCost,
            double storageShockCost,
            double egressShockCost,
            double egressShareOfShockPercent,
            double freeEgressGb,
            String resilienceGrade,
            String riskNote
    ) {
    }

    public record ShockCurvePoint(
            String label,
            double multiplier,
            Map<String, Double> costs
    ) {
    }

    public record BillShockResponse(
            String scenario,
            String scenarioLabel,
            String scenarioDescription,
            ShockMultipliers multipliers,
            String headline,
            String egressTrapWarning,
            ProviderShockResult mostResilientProvider,
            ProviderShockResult highestShockProvider,
            double maxShockSpreadUsd,
            List<ProviderShockResult> providers,
            List<ShockCurvePoint> shockCurve
    ) {
    }
}
