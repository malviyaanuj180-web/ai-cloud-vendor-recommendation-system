package com.cloudrecommendation.recommendation;

import jakarta.validation.constraints.PositiveOrZero;

/**
 * Relative importance of each scoring dimension. Any non-negative numbers are accepted
 * and normalised so they sum to 100.
 */
public record Weights(
        @PositiveOrZero Double budget,
        @PositiveOrZero Double workload,
        @PositiveOrZero Double scalability,
        @PositiveOrZero Double reliability,
        @PositiveOrZero Double priority) {

    public static Weights presetFor(String priority) {
        return switch (priority) {
            case "Lowest Cost" -> new Weights(25d, 25d, 10d, 10d, 30d);
            case "Performance" -> new Weights(20d, 40d, 10d, 10d, 20d);
            case "Scalability" -> new Weights(20d, 25d, 25d, 10d, 20d);
            case "Reliability" -> new Weights(20d, 25d, 10d, 25d, 20d);
            default -> new Weights(30d, 30d, 15d, 15d, 10d);
        };
    }

    private static double v(Double d) {
        return d == null ? 0 : Math.max(0, d);
    }

    /** Scale to a total of 100 (rounded to one decimal). Falls back to the preset when all zero. */
    public Weights normalised(String priorityFallback) {
        double total = v(budget) + v(workload) + v(scalability) + v(reliability) + v(priority);
        if (total <= 0) {
            return presetFor(priorityFallback);
        }
        return new Weights(
                round(v(budget) * 100 / total),
                round(v(workload) * 100 / total),
                round(v(scalability) * 100 / total),
                round(v(reliability) * 100 / total),
                round(v(priority) * 100 / total));
    }

    private static double round(double d) {
        return Math.round(d * 10.0) / 10.0;
    }
}
