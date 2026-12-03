package com.cloudrecommendation.recommendation;

import com.cloudrecommendation.catalog.ProviderProfile;
import com.cloudrecommendation.recommendation.RecommendationResponse.CostBreakdown;
import org.springframework.stereotype.Component;

/**
 * Converts resource requirements into an illustrative monthly cost for one provider.
 * The formula is intentionally transparent so the frontend can show every component.
 */
@Component
public class PricingCalculator {

    public static final double HOURS_PER_MONTH = 730;

    public CostBreakdown monthlyCost(
            ProviderProfile p,
            String workloadKey,
            int cpu,
            int ram,
            int storageGb,
            int egressGb,
            String commitment) {

        ProviderProfile.Rates r = p.rates();
        // ML workloads need accelerator / compute-optimised instances, priced at a premium.
        double accelerator = "ml".equals(workloadKey) ? r.acceleratorMultiplier() : 1.0;

        double compute = cpu * r.vcpuHour() * HOURS_PER_MONTH * accelerator;
        double memory = ram * r.gbRamHour() * HOURS_PER_MONTH * accelerator;

        double storageRate = switch (workloadKey) {
            case "database" -> r.managedDbGbMonth();
            case "storage" -> r.objectStorageGbMonth();
            default -> r.storageGbMonth();
        };
        double storage = storageGb * storageRate;
        double egress = Math.max(0, egressGb - r.freeEgressGb()) * r.egressGb();
        double discount = -(compute + memory) * p.discount(commitment);

        return new CostBreakdown(
                round(compute), round(memory), round(storage), round(egress),
                round(p.baseMonthly()), round(discount));
    }

    public static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
