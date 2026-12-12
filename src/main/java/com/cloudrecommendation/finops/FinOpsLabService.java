package com.cloudrecommendation.finops;

import com.cloudrecommendation.catalog.Options;
import com.cloudrecommendation.catalog.ProviderCatalog;
import com.cloudrecommendation.catalog.ProviderProfile;
import com.cloudrecommendation.finops.FinOpsDtos.*;
import com.cloudrecommendation.recommendation.PricingCalculator;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Deterministic FinOps Lab algorithms:
 * 1. Multi-Cloud Split-Stack Optimizer (best-of-breed Compute + Database + Storage/Egress)
 * 2. Cloud Bill-Shock & Traffic-Spike Stress Simulator (exposes hidden egress & autoscale traps)
 */
@Service
public class FinOpsLabService {

    private static final Set<String> HYPERSCALERS = Set.of("aws", "azure", "gcp");

    private final ProviderCatalog catalog;

    public FinOpsLabService(ProviderCatalog catalog) {
        this.catalog = catalog;
    }

    /* =========================================================================
       1. MULTI-CLOUD SPLIT-STACK OPTIMIZER
       ========================================================================= */

    public SplitStackResponse optimizeSplitStack(SplitStackRequest req) {
        String workload = req.effectiveWorkload();
        String workloadKey = Options.workloadKey(workload);
        int cpu = req.effectiveCpu();
        int ram = req.effectiveRam();
        int storageGb = req.effectiveStorageGb();
        int databaseGb = req.effectiveDatabaseGb();
        int egressGb = req.effectiveEgressGb();
        String region = req.effectiveRegion();
        String commitment = req.effectiveCommitment();

        List<ProviderProfile> candidates = catalog.providers().stream()
                .filter(p -> p.regionsIn(region) > 0)
                .toList();
        if (candidates.isEmpty()) {
            candidates = catalog.providers();
        }

        // Compute single-vendor all-in-one baseline for every candidate
        List<SingleVendorSummary> singleVendors = candidates.stream()
                .map(p -> singleVendorCost(p, workloadKey, cpu, ram, storageGb, databaseGb, egressGb, commitment))
                .sorted(Comparator.comparingDouble(SingleVendorSummary::monthlyCost))
                .toList();

        SingleVendorSummary bestSingle = singleVendors.get(0);
        SingleVendorSummary hyperscalerBaseline = singleVendors.stream()
                .filter(s -> HYPERSCALERS.contains(s.providerId()))
                .findFirst()
                .orElse(bestSingle);

        // Layer 1: Compute & App tier (balance cost and workload fit)
        ProviderProfile bestCompute = candidates.stream()
                .min(Comparator.comparingDouble(p -> {
                    double cost = computeLayerCost(p, workloadKey, cpu, ram, commitment);
                    // Light quality weighting so ML / high-tier workloads don't pick weak ratings
                    double ratingBonus = 1.0 - (p.rating(workloadKey) - 3) * 0.04;
                    return cost * ratingBonus;
                }))
                .orElseThrow();
        double computeCost = computeLayerCost(bestCompute, workloadKey, cpu, ram, commitment);

        // Layer 2: Managed Database tier (cost + database reliability)
        ProviderProfile bestDatabase = candidates.stream()
                .min(Comparator.comparingDouble(p -> {
                    double cost = databaseLayerCost(p, databaseGb);
                    double ratingBonus = 1.0 - (p.rating("database") - 3) * 0.05;
                    return cost * ratingBonus;
                }))
                .orElseThrow();
        double dbCost = databaseLayerCost(bestDatabase, databaseGb);

        // Layer 3: Object Storage + Egress CDN tier (where free egress allowance shines)
        ProviderProfile bestStorageEgress = candidates.stream()
                .min(Comparator.comparingDouble(p -> storageEgressLayerCost(p, storageGb, egressGb)))
                .orElseThrow();
        double storageEgressCost = storageEgressLayerCost(bestStorageEgress, storageGb, egressGb);

        // Honest cross-cloud interconnect / sync overhead if layers span multiple clouds
        Set<String> usedProviderIds = new LinkedHashSet<>();
        usedProviderIds.add(bestCompute.id());
        if (databaseGb > 0) {
            usedProviderIds.add(bestDatabase.id());
        }
        usedProviderIds.add(bestStorageEgress.id());

        double crossCloudOverhead = 0.0;
        if (usedProviderIds.size() > 1) {
            // Assume ~8% of monthly egress is cross-cloud API/DB replication traffic @ $0.05/GB + $6 peering/monitoring
            double interCloudGb = Math.max(20.0, egressGb * 0.08);
            crossCloudOverhead = PricingCalculator.round(interCloudGb * 0.04 + (usedProviderIds.size() - 1) * 5.0);
        }

        double hybridMonthly = PricingCalculator.round(computeCost + dbCost + storageEgressCost + crossCloudOverhead);
        double hybridAnnual = PricingCalculator.round(hybridMonthly * 12.0);

        double monthlySavingsSingle = PricingCalculator.round(bestSingle.monthlyCost() - hybridMonthly);
        double annualSavingsSingle = PricingCalculator.round(monthlySavingsSingle * 12.0);
        double savingsPctSingle = bestSingle.monthlyCost() > 0
                ? PricingCalculator.round((monthlySavingsSingle / bestSingle.monthlyCost()) * 100.0)
                : 0.0;

        double annualSavingsHyper = PricingCalculator.round((hyperscalerBaseline.monthlyCost() - hybridMonthly) * 12.0);
        double savingsPctHyper = hyperscalerBaseline.monthlyCost() > 0
                ? PricingCalculator.round(((hyperscalerBaseline.monthlyCost() - hybridMonthly) / hyperscalerBaseline.monthlyCost()) * 100.0)
                : 0.0;

        List<StackLayerChoice> layers = new ArrayList<>();
        layers.add(new StackLayerChoice(
                "Compute & Application",
                bestCompute.service("ml".equals(workloadKey) ? "ml" : "compute"),
                bestCompute.id(),
                bestCompute.name(),
                bestCompute.shortName(),
                bestCompute.color(),
                computeCost,
                String.format("%d vCPU / %d GB RAM (%s) — %d/5 %s fit",
                        cpu, ram, commitment, bestCompute.rating(workloadKey), workload)
        ));
        if (databaseGb > 0) {
            layers.add(new StackLayerChoice(
                    "Managed Database",
                    bestDatabase.service("database"),
                    bestDatabase.id(),
                    bestDatabase.name(),
                    bestDatabase.shortName(),
                    bestDatabase.color(),
                    dbCost,
                    String.format("%d GB managed DB @ $%.3f/GB — %d/5 DB rating",
                            databaseGb, bestDatabase.rates().managedDbGbMonth(), bestDatabase.rating("database"))
            ));
        }
        layers.add(new StackLayerChoice(
                "Storage & Egress Delivery",
                bestStorageEgress.service("object_storage"),
                bestStorageEgress.id(),
                bestStorageEgress.name(),
                bestStorageEgress.shortName(),
                bestStorageEgress.color(),
                storageEgressCost,
                String.format("%d GB storage + %d GB egress (%.0f GB free egress included)",
                        storageGb, egressGb, bestStorageEgress.rates().freeEgressGb())
        ));

        String headline;
        if (monthlySavingsSingle > 1.0) {
            headline = String.format(
                    "Splitting across %d clouds saves $%.2f/yr (%.1f%%) vs cheapest single vendor (%s) and $%.2f/yr (%.1f%%) vs %s.",
                    usedProviderIds.size(), annualSavingsSingle, savingsPctSingle,
                    bestSingle.shortName(), annualSavingsHyper, savingsPctHyper, hyperscalerBaseline.shortName());
        } else {
            headline = String.format(
                    "For this traffic profile, %s is already near-optimal as a single vendor, while the split-stack still saves $%.2f/yr (%.1f%%) vs %s.",
                    bestSingle.providerName(), Math.max(0, annualSavingsHyper), Math.max(0, savingsPctHyper), hyperscalerBaseline.shortName());
        }

        List<String> tradeoffs = List.of(
                String.format("Includes $%.2f/mo estimated cross-cloud network sync & multi-cloud observability overhead.", crossCloudOverhead),
                "Keep compute and database in geographically adjacent regions (e.g. Mumbai / Frankfurt / US-East) to keep query latency under 8 ms.",
                "Use Terraform state + OpenID Connect (OIDC) federation so one CI/CD pipeline deploys all selected providers cleanly."
        );

        String terraform = buildMultiCloudTerraform(layers, cpu, ram, storageGb, databaseGb, region);

        return new SplitStackResponse(
                workload,
                region,
                commitment,
                hybridMonthly,
                hybridAnnual,
                crossCloudOverhead,
                usedProviderIds.size(),
                bestSingle,
                hyperscalerBaseline,
                monthlySavingsSingle,
                annualSavingsSingle,
                savingsPctSingle,
                annualSavingsHyper,
                savingsPctHyper,
                headline,
                layers,
                singleVendors,
                tradeoffs,
                terraform
        );
    }

    /* =========================================================================
       2. CLOUD BILL-SHOCK & TRAFFIC-SPIKE STRESS SIMULATOR
       ========================================================================= */

    public BillShockResponse simulateBillShock(BillShockRequest req) {
        String workload = req.effectiveWorkload();
        String workloadKey = Options.workloadKey(workload);
        int cpu = req.effectiveCpu();
        int ram = req.effectiveRam();
        int storageGb = req.effectiveStorageGb();
        int baseEgress = req.effectiveBaselineEgressGb();
        String commitment = req.effectiveCommitment();
        String scenario = req.effectiveScenario();

        ScenarioSpec spec = resolveScenario(scenario, req);
        ShockMultipliers mult = spec.multipliers();

        List<ProviderShockResult> results = catalog.providers().stream()
                .map(p -> evaluateProviderShock(p, workloadKey, cpu, ram, storageGb, baseEgress, commitment, mult))
                .sorted(Comparator.comparingDouble(ProviderShockResult::shockMonthlyCost))
                .toList();

        ProviderShockResult mostResilient = results.stream()
                .min(Comparator.comparingDouble(ProviderShockResult::billMultiplier)
                        .thenComparingDouble(ProviderShockResult::shockMonthlyCost))
                .orElseThrow();

        ProviderShockResult highestShock = results.stream()
                .max(Comparator.comparingDouble(ProviderShockResult::billIncreaseUsd))
                .orElseThrow();

        double maxSpread = PricingCalculator.round(highestShock.shockMonthlyCost() - results.get(0).shockMonthlyCost());

        // Build 6-point shock curve (1x to 10x) for 4 contrasting providers
        List<ProviderProfile> curveProviders = pickCurveProviders(mostResilient.providerId(), highestShock.providerId());
        double[] steps = {1.0, 2.0, 4.0, 6.0, 8.0, 10.0};
        List<ShockCurvePoint> curve = new ArrayList<>();
        for (double s : steps) {
            // Scale compute sub-linearly (auto-scaling efficiency) and egress linearly with traffic multiplier
            double scaledCompute = 1.0 + (s - 1.0) * ((mult.compute() - 1.0) / Math.max(1.0, mult.egress() - 1.0));
            double scaledStorage = 1.0 + (s - 1.0) * ((mult.storage() - 1.0) / Math.max(1.0, mult.egress() - 1.0));
            ShockMultipliers stepMult = new ShockMultipliers(
                    Math.max(1.0, scaledCompute),
                    s,
                    Math.max(1.0, scaledStorage)
            );
            Map<String, Double> pointCosts = new LinkedHashMap<>();
            for (ProviderProfile p : curveProviders) {
                ProviderShockResult r = evaluateProviderShock(
                        p, workloadKey, cpu, ram, storageGb, baseEgress, commitment, stepMult);
                pointCosts.put(p.shortName(), r.shockMonthlyCost());
            }
            curve.add(new ShockCurvePoint(String.format("%.0fx", s), s, pointCosts));
        }

        String headline = String.format(
                "Under %s, %s stays most resilient (Grade %s, %.2fx bill) while %s jumps by +$%.2f/mo (%.2fx).",
                spec.label(), mostResilient.shortName(), mostResilient.resilienceGrade(),
                mostResilient.billMultiplier(), highestShock.shortName(),
                highestShock.billIncreaseUsd(), highestShock.billMultiplier());

        String egressWarning = String.format(
                "Egress Trap Alert: On %s, outbound data transfer alone accounts for %.1f%% ($%.2f) of the shock bill — " +
                        "whereas %s includes %.0f GB free egress.",
                highestShock.providerName(), highestShock.egressShareOfShockPercent(),
                highestShock.egressShockCost(), mostResilient.providerName(), mostResilient.freeEgressGb());

        return new BillShockResponse(
                spec.id(),
                spec.label(),
                spec.description(),
                mult,
                headline,
                egressWarning,
                mostResilient,
                highestShock,
                maxSpread,
                results,
                curve
        );
    }

    /* ---------------- internal math helpers ---------------- */

    private SingleVendorSummary singleVendorCost(
            ProviderProfile p, String workloadKey, int cpu, int ram,
            int storageGb, int databaseGb, int egressGb, String commitment) {
        double compute = computeLayerCost(p, workloadKey, cpu, ram, commitment);
        double db = databaseLayerCost(p, databaseGb);
        double storageEgress = storageEgressLayerCost(p, storageGb, egressGb);
        double total = PricingCalculator.round(compute + db + storageEgress);
        return new SingleVendorSummary(
                p.id(), p.name(), p.shortName(), p.color(),
                total, PricingCalculator.round(total * 12.0),
                compute, db, storageEgress
        );
    }

    private double computeLayerCost(ProviderProfile p, String workloadKey, int cpu, int ram, String commitment) {
        ProviderProfile.Rates r = p.rates();
        double accel = "ml".equals(workloadKey) ? r.acceleratorMultiplier() : 1.0;
        double raw = (cpu * r.vcpuHour() + ram * r.gbRamHour()) * PricingCalculator.HOURS_PER_MONTH * accel;
        double discounted = raw * (1.0 - p.discount(commitment));
        return PricingCalculator.round(discounted + p.baseMonthly());
    }

    private double databaseLayerCost(ProviderProfile p, int databaseGb) {
        if (databaseGb <= 0) {
            return 0.0;
        }
        return PricingCalculator.round(databaseGb * p.rates().managedDbGbMonth());
    }

    private double storageEgressLayerCost(ProviderProfile p, int storageGb, int egressGb) {
        ProviderProfile.Rates r = p.rates();
        double storage = storageGb * r.objectStorageGbMonth();
        double billableEgress = Math.max(0.0, egressGb - r.freeEgressGb());
        double egress = billableEgress * r.egressGb();
        return PricingCalculator.round(storage + egress);
    }

    private ProviderShockResult evaluateProviderShock(
            ProviderProfile p, String workloadKey, int cpu, int ram,
            int storageGb, int baseEgress, String commitment, ShockMultipliers mult) {
        ProviderProfile.Rates r = p.rates();
        double accel = "ml".equals(workloadKey) ? r.acceleratorMultiplier() : 1.0;

        // Baseline
        double baseCompute = computeLayerCost(p, workloadKey, cpu, ram, commitment);
        double baseStorage = PricingCalculator.round(storageGb * r.storageGbMonth());
        double baseEgressCost = PricingCalculator.round(Math.max(0.0, baseEgress - r.freeEgressGb()) * r.egressGb());
        double baseTotal = PricingCalculator.round(baseCompute + baseStorage + baseEgressCost);

        // Under shock: burst compute above baseline runs on-demand (no reserved discount on sudden spike!)
        double burstCpu = cpu * Math.max(0.0, mult.compute() - 1.0);
        double burstRam = ram * Math.max(0.0, mult.compute() - 1.0);
        double burstCompute = (burstCpu * r.vcpuHour() + burstRam * r.gbRamHour()) * PricingCalculator.HOURS_PER_MONTH * accel;
        double shockCompute = PricingCalculator.round(baseCompute + burstCompute);

        double shockStorage = PricingCalculator.round(storageGb * mult.storage() * r.storageGbMonth());
        double shockEgressGb = baseEgress * mult.egress();
        double shockEgressCost = PricingCalculator.round(Math.max(0.0, shockEgressGb - r.freeEgressGb()) * r.egressGb());

        double shockTotal = PricingCalculator.round(shockCompute + shockStorage + shockEgressCost);
        double increase = PricingCalculator.round(shockTotal - baseTotal);
        double ratio = baseTotal > 0 ? PricingCalculator.round(shockTotal / baseTotal) : 1.0;
        double egressShare = shockTotal > 0 ? PricingCalculator.round((shockEgressCost / shockTotal) * 100.0) : 0.0;

        String grade = gradeFor(ratio);
        String riskNote;
        if (egressShare >= 40.0) {
            riskNote = String.format("High egress exposure (%.0f%% of shock bill from bandwidth).", egressShare);
        } else if (r.freeEgressGb() >= 5000) {
            riskNote = String.format("Protected by %.0f GB free egress buffer.", r.freeEgressGb());
        } else if (ratio <= 2.4) {
            riskNote = "Predictable burst scaling with low bandwidth penalty.";
        } else {
            riskNote = "Moderate autoscale + egress surge under peak load.";
        }

        return new ProviderShockResult(
                p.id(), p.name(), p.shortName(), p.color(),
                baseTotal, shockTotal, increase, ratio,
                shockCompute, shockStorage, shockEgressCost,
                egressShare, r.freeEgressGb(), grade, riskNote
        );
    }

    private String gradeFor(double multiplier) {
        if (multiplier <= 1.8) return "A+";
        if (multiplier <= 2.4) return "A";
        if (multiplier <= 3.2) return "B";
        if (multiplier <= 4.2) return "C";
        if (multiplier <= 5.5) return "D";
        return "F";
    }

    private List<ProviderProfile> pickCurveProviders(String resilientId, String highestId) {
        LinkedHashMap<String, ProviderProfile> picked = new LinkedHashMap<>();
        catalog.find(resilientId).ifPresent(p -> picked.put(p.id(), p));
        catalog.find(highestId).ifPresent(p -> picked.put(p.id(), p));
        for (String id : List.of("aws", "gcp", "oci", "digitalocean")) {
            if (picked.size() >= 4) break;
            catalog.find(id).ifPresent(p -> picked.putIfAbsent(p.id(), p));
        }
        return new ArrayList<>(picked.values());
    }

    private record ScenarioSpec(String id, String label, String description, ShockMultipliers multipliers) {
    }

    private ScenarioSpec resolveScenario(String scenario, BillShockRequest req) {
        return switch (scenario) {
            case "egress_storm" -> new ScenarioSpec(
                    "egress_storm",
                    "Egress / Media Storm (15x Bandwidth)",
                    "Simulates a viral media download surge, scraper wave, or uncached CDN miss multiplying outbound transfer 15x.",
                    new ShockMultipliers(1.5, 15.0, 1.2)
            );
            case "black_friday" -> new ScenarioSpec(
                    "black_friday",
                    "Black Friday / Flash Sale (5x Peak)",
                    "Simulates sustained festival sale traffic requiring 4x auto-scaled compute and 6x outbound bandwidth.",
                    new ShockMultipliers(4.0, 6.0, 1.3)
            );
            case "ai_burst" -> new ScenarioSpec(
                    "ai_burst",
                    "AI Inference Burst (5x Compute)",
                    "Simulates sudden LLM / ML batch processing spike multiplying compute 5x, egress 4x, and dataset storage 2x.",
                    new ShockMultipliers(5.0, 4.0, 2.0)
            );
            case "custom" -> new ScenarioSpec(
                    "custom",
                    "Custom Stress Scenario",
                    "User-configured compute, egress, and storage spike multipliers across all 8 cloud providers.",
                    new ShockMultipliers(
                            req.computeMultiplier() != null ? req.computeMultiplier() : 3.0,
                            req.egressMultiplier() != null ? req.egressMultiplier() : 8.0,
                            req.storageMultiplier() != null ? req.storageMultiplier() : 1.5
                    )
            );
            default -> new ScenarioSpec(
                    "viral_launch",
                    "Viral Launch (10x Traffic Spike)",
                    "Simulates a Product Hunt / social media viral launch with 10x outbound bandwidth and 3.5x auto-scaled compute.",
                    new ShockMultipliers(3.5, 10.0, 1.5)
            );
        };
    }

    private String buildMultiCloudTerraform(
            List<StackLayerChoice> layers, int cpu, int ram, int storageGb, int databaseGb, String region) {
        StringBuilder sb = new StringBuilder();
        sb.append("# CloudWise Multi-Cloud Split-Stack Blueprint (Terraform HCL)\n");
        sb.append("# Target Region: ").append(region).append(" | Spec: ")
                .append(cpu).append(" vCPU, ").append(ram).append(" GB RAM, ")
                .append(storageGb).append(" GB Storage, ").append(databaseGb).append(" GB DB\n\n");
        sb.append("terraform {\n  required_version = \">= 1.6.0\"\n}\n\n");

        for (StackLayerChoice layer : layers) {
            sb.append("# ------------------------------------------------------------\n");
            sb.append("# Layer: ").append(layer.layer()).append(" -> ")
                    .append(layer.providerName()).append(" (").append(layer.service()).append(")\n");
            sb.append("# Est. Monthly Cost: $").append(String.format("%.2f", layer.monthlyCost())).append("/mo\n");
            sb.append("# ------------------------------------------------------------\n");
            sb.append("module \"").append(layer.layer().toLowerCase().replaceAll("[^a-z0-9]+", "_"))
                    .append("_").append(layer.providerId()).append("\" {\n");
            sb.append("  source      = \"./modules/").append(layer.providerId()).append("/")
                    .append(layer.layer().toLowerCase().contains("compute") ? "compute"
                            : layer.layer().toLowerCase().contains("database") ? "database" : "object_storage")
                    .append("\"\n");
            sb.append("  provider_id = \"").append(layer.providerId()).append("\"\n");
            sb.append("  service     = \"").append(layer.service()).append("\"\n");
            sb.append("  region_area = \"").append(region).append("\"\n");
            if (layer.layer().toLowerCase().contains("compute")) {
                sb.append("  vcpu        = ").append(cpu).append("\n");
                sb.append("  ram_gb      = ").append(ram).append("\n");
            } else if (layer.layer().toLowerCase().contains("database")) {
                sb.append("  storage_gb  = ").append(databaseGb).append("\n");
            } else {
                sb.append("  storage_gb  = ").append(storageGb).append("\n");
            }
            sb.append("}\n\n");
        }
        return sb.toString();
    }
}
