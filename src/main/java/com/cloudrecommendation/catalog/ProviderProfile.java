package com.cloudrecommendation.catalog;

import java.util.List;
import java.util.Map;

/**
 * One cloud provider's reference data, loaded from {@code catalog/providers.json}.
 */
public record ProviderProfile(
        String id,
        String name,
        String shortName,
        String color,
        String website,
        String description,
        String freeTier,
        double baseMonthly,
        Rates rates,
        Map<String, Double> discounts,
        Map<String, Integer> ratings,
        int regionsTotal,
        Map<String, Integer> regions,
        Map<String, String> services,
        List<String> pros,
        List<String> cons) {

    public record Rates(
            double vcpuHour,
            double gbRamHour,
            double storageGbMonth,
            double objectStorageGbMonth,
            double managedDbGbMonth,
            double egressGb,
            double freeEgressGb,
            double acceleratorMultiplier) {
    }

    public int rating(String key) {
        return ratings.getOrDefault(key, 3);
    }

    public String service(String key) {
        return services.getOrDefault(key, name);
    }

    public double discount(String commitment) {
        if (commitment == null) {
            return 0;
        }
        return discounts.getOrDefault(commitment, 0.0);
    }

    /** Regions in the requested geography; "Global" means the provider's total footprint. */
    public int regionsIn(String area) {
        if (area == null || area.equalsIgnoreCase("Global")) {
            return regionsTotal;
        }
        return regions.getOrDefault(area, 0);
    }
}
