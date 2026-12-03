package com.cloudrecommendation.recommendation;

import com.cloudrecommendation.catalog.Options;
import com.cloudrecommendation.catalog.ProviderCatalog;
import com.cloudrecommendation.catalog.ProviderProfile;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.stereotype.Service;

import static com.cloudrecommendation.recommendation.PricingCalculator.round;

/**
 * Detailed single-provider cost calculator (used by the "Cost Calculator" page).
 */
@Service
public class CostEstimateService {

    public record CostEstimateRequest(
            @NotBlank(message = "Provider is required") String provider,
            @Min(1) @Max(256) int cpu,
            @Min(1) @Max(4096) int ram,
            @Min(value = 1, message = "At least one instance is required") @Max(1000) Integer instances,
            @DecimalMin(value = "1", message = "Hours per day must be between 1 and 24")
            @DecimalMax(value = "24", message = "Hours per day must be between 1 and 24") Double hoursPerDay,
            @Min(0) @Max(1000000) int storage,
            @Min(0) @Max(1000000) Integer databaseStorage,
            @Min(0) @Max(10000000) Integer outboundGb,
            String commitment) {
    }

    public record Breakdown(
            double compute,
            double memory,
            double storage,
            double database,
            double outboundTraffic,
            double discount) {
    }

    public record CostEstimateResponse(
            String provider,
            String providerName,
            double monthlyCost,
            double annualCost,
            String currency,
            String commitment,
            Breakdown breakdown,
            boolean demo,
            String disclaimer) {
    }

    private final ProviderCatalog catalog;

    public CostEstimateService(ProviderCatalog catalog) {
        this.catalog = catalog;
    }

    public CostEstimateResponse estimate(CostEstimateRequest req) {
        ProviderProfile p = catalog.require(req.provider());
        ProviderProfile.Rates r = p.rates();
        String commitment = Options.canonical(req.commitment(), Options.COMMITMENTS, "Commitment", "On-demand");
        int instances = req.instances() == null ? 1 : req.instances();
        double hours = (req.hoursPerDay() == null ? 24 : req.hoursPerDay()) * 30.4;

        double compute = req.cpu() * r.vcpuHour() * hours * instances;
        double memory = req.ram() * r.gbRamHour() * hours * instances;
        double storage = req.storage() * r.storageGbMonth();
        double database = (req.databaseStorage() == null ? 0 : req.databaseStorage()) * r.managedDbGbMonth();
        double egress = Math.max(0, (req.outboundGb() == null ? 0 : req.outboundGb()) - r.freeEgressGb())
                * r.egressGb();
        double discount = -(compute + memory) * p.discount(commitment);
        double total = compute + memory + storage + database + egress + discount;

        return new CostEstimateResponse(
                p.id(), p.name(), round(total), round(total * 12), "USD", commitment,
                new Breakdown(round(compute), round(memory), round(storage), round(database),
                        round(egress), round(discount)),
                true, catalog.disclaimer());
    }
}
