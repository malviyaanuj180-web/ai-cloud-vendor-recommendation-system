package com.cloudrecommendation.catalog;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Allowed input values and how they map onto catalogue keys.
 */
public final class Options {

    public static final List<String> WORKLOADS = List.of(
            "Web Application", "Mobile Application", "Machine Learning",
            "Data Analytics", "Database", "Development & Testing", "Storage & Backup");
    public static final List<String> TRAFFIC = List.of("Low", "Medium", "High", "Very High");
    public static final List<String> PRIORITIES = List.of(
            "Balanced", "Lowest Cost", "Performance", "Scalability", "Reliability");
    public static final List<String> REGIONS = List.of(
            "Global", "India", "North America", "Europe", "Asia Pacific");
    public static final List<String> COMMITMENTS = List.of("On-demand", "1-year", "3-year");

    private static final Map<String, String> WORKLOAD_KEYS = Map.of(
            "web application", "web",
            "mobile application", "mobile",
            "machine learning", "ml",
            "data analytics", "analytics",
            "database", "database",
            "development & testing", "devtest",
            "storage & backup", "storage");

    private Options() {
    }

    /** Case-insensitive match against an allowed list, returning the canonical spelling. */
    public static String canonical(String value, List<String> allowed, String field, String fallback) {
        if (value == null || value.isBlank()) {
            if (fallback != null) {
                return fallback;
            }
            throw new IllegalArgumentException(field + " is required");
        }
        String trimmed = value.trim();
        return allowed.stream()
                .filter(a -> a.equalsIgnoreCase(trimmed))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        field + " must be one of " + String.join(", ", allowed)));
    }

    public static String workloadKey(String workload) {
        String key = WORKLOAD_KEYS.get(workload.toLowerCase(Locale.ROOT));
        if (key == null) {
            throw new IllegalArgumentException("Unsupported workload type: " + workload);
        }
        return key;
    }
}
