package com.cloudrecommendation.ai;

import com.cloudrecommendation.recommendation.RecommendationRequest;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic natural-language parser used when no Gemini API key is configured
 * (or as a fallback if the Gemini API call fails).
 */
@Component
public class RuleBasedPromptParser {

    public record ParsedPrompt(RecommendationRequest requirements, List<String> assumptions) {
    }

    private static final Pattern BUDGET_USD = Pattern.compile("(?:\\$|usd\\s*)(\\d+(?:[.,]\\d+)?)(k)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern BUDGET_INR = Pattern.compile("(?:₹|rs\\.?|inr)\\s*(\\d+(?:[.,]\\d+)?)(k)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern BUDGET_WORD = Pattern.compile("budget[^\\d]{0,15}(\\d+(?:[.,]\\d+)?)(k)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern USERS = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*(k|m|million|thousand)?\\s*(?:monthly\\s+|daily\\s+|active\\s+)?users", Pattern.CASE_INSENSITIVE);
    private static final Pattern CPU = Pattern.compile("(\\d+)\\s*(?:v?cpus?|cores?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern RAM = Pattern.compile("(\\d+)\\s*gb\\s*(?:of\\s+)?(?:ram|memory)", Pattern.CASE_INSENSITIVE);
    private static final Pattern STORAGE = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(tb|gb)\\s*(?:of\\s+)?(?:storage|disk|data|files|media|uploads)?", Pattern.CASE_INSENSITIVE);

    public ParsedPrompt parse(String prompt) {
        String lower = prompt.toLowerCase(Locale.ROOT);
        List<String> assumptions = new ArrayList<>();

        String workload = detectWorkload(lower, assumptions);
        String region = detectRegion(lower, assumptions);
        String priority = detectPriority(lower, assumptions);
        String commitment = detectCommitment(lower);
        String traffic = detectTraffic(lower, assumptions);
        double budget = detectBudget(lower, traffic, workload, assumptions);
        int cpu = detectCpu(lower, traffic, workload, assumptions);
        int ram = detectRam(lower, cpu, workload, assumptions);
        int storage = detectStorage(lower, workload, assumptions);

        RecommendationRequest req = new RecommendationRequest(
                workload, budget, cpu, ram, storage, traffic, priority, region, commitment, 5.0, null);
        return new ParsedPrompt(req, assumptions);
    }

    private String detectWorkload(String lower, List<String> assumptions) {
        if (containsAny(lower, "machine learning", " ml ", "ai ", "llm", "deep learning", "gpu", "pytorch", "tensorflow", "model training", "inference", "computer vision")) {
            assumptions.add("Detected AI/ML keywords -> Machine Learning workload");
            return "Machine Learning";
        }
        if (containsAny(lower, "analytics", "warehouse", "etl", "bigquery", "data pipeline", "spark", "bi dashboard", "reporting")) {
            assumptions.add("Detected analytics/data pipeline keywords -> Data Analytics workload");
            return "Data Analytics";
        }
        if (containsAny(lower, "database", "postgres", "mysql", "mongodb", "sql", "oltp", "redis") && !containsAny(lower, "app", "website", "store", "delivery")) {
            assumptions.add("Detected database-centric requirements -> Database workload");
            return "Database";
        }
        if (containsAny(lower, "backup", "archive", "object storage", "file storage", "video storage", "cold storage")) {
            assumptions.add("Detected storage/backup focus -> Storage & Backup workload");
            return "Storage & Backup";
        }
        if (containsAny(lower, "dev", "staging", "testing", "sandbox", "ci/cd", "prototype", "side project", "college project")) {
            assumptions.add("Detected dev/testing context -> Development & Testing workload");
            return "Development & Testing";
        }
        if (containsAny(lower, "mobile", "ios", "android", "flutter", "react native")) {
            assumptions.add("Detected mobile app keywords -> Mobile Application workload");
            return "Mobile Application";
        }
        assumptions.add("Defaulted to Web Application workload based on description");
        return "Web Application";
    }

    private String detectRegion(String lower, List<String> assumptions) {
        if (containsAny(lower, "india", "mumbai", "hyderabad", "bengaluru", "bangalore", "delhi", "chennai", "inr", "₹")) {
            assumptions.add("Target geography set to India");
            return "India";
        }
        if (containsAny(lower, "europe", "eu ", "gdpr", "germany", "uk ", "london", "frankfurt", "paris")) {
            assumptions.add("Target geography set to Europe");
            return "Europe";
        }
        if (containsAny(lower, "us ", "usa", "united states", "north america", "canada")) {
            assumptions.add("Target geography set to North America");
            return "North America";
        }
        if (containsAny(lower, "asia", "singapore", "japan", "tokyo", "australia", "sydney", "china")) {
            assumptions.add("Target geography set to Asia Pacific");
            return "Asia Pacific";
        }
        return "Global";
    }

    private String detectPriority(String lower, List<String> assumptions) {
        if (containsAny(lower, "cheap", "cheapest", "low cost", "lowest cost", "tight budget", "startup", "student", "free tier", "save money", "cost-effective")) {
            assumptions.add("Prioritised Lowest Cost based on budget sensitivity");
            return "Lowest Cost";
        }
        if (containsAny(lower, "fast", "low latency", "high performance", "real-time", "realtime", "gpu", "speed")) {
            assumptions.add("Prioritised Performance based on latency/compute cues");
            return "Performance";
        }
        if (containsAny(lower, "scale", "scalable", "viral", "spike", "millions", "auto-scale", "autoscale", "burst")) {
            assumptions.add("Prioritised Scalability based on growth/spike cues");
            return "Scalability";
        }
        if (containsAny(lower, "reliable", "uptime", "99.99", "mission critical", "healthcare", "fintech", "banking", "compliance", "hipaa", "pci")) {
            assumptions.add("Prioritised Reliability for high-availability requirements");
            return "Reliability";
        }
        return "Balanced";
    }

    private String detectCommitment(String lower) {
        if (containsAny(lower, "3-year", "3 year", "three year")) {
            return "3-year";
        }
        if (containsAny(lower, "1-year", "1 year", "one year", "annual", "reserved")) {
            return "1-year";
        }
        return "On-demand";
    }

    private String detectTraffic(String lower, List<String> assumptions) {
        Matcher m = USERS.matcher(lower);
        if (m.find()) {
            double count = Double.parseDouble(m.group(1).replace(",", ""));
            String unit = m.group(2) == null ? "" : m.group(2).toLowerCase(Locale.ROOT);
            if (unit.startsWith("m")) {
                count *= 1_000_000;
            } else if (unit.equals("k") || unit.startsWith("thousand")) {
                count *= 1_000;
            }
            if (count >= 250_000) {
                assumptions.add("Estimated Very High traffic from ~" + (long) count + " users");
                return "Very High";
            }
            if (count >= 25_000) {
                assumptions.add("Estimated High traffic from ~" + (long) count + " users");
                return "High";
            }
            if (count >= 2_000) {
                assumptions.add("Estimated Medium traffic from ~" + (long) count + " users");
                return "Medium";
            }
            assumptions.add("Estimated Low traffic from ~" + (long) count + " users");
            return "Low";
        }
        if (containsAny(lower, "global", "millions", "very high traffic", "streaming", "video")) {
            return "Very High";
        }
        if (containsAny(lower, "high traffic", "heavy", "busy", "e-commerce", "ecommerce", "food delivery")) {
            return "High";
        }
        if (containsAny(lower, "internal", "small", "hobby", "personal", "prototype", "mvp")) {
            return "Low";
        }
        return "Medium";
    }

    private double detectBudget(String lower, String traffic, String workload, List<String> assumptions) {
        Matcher usd = BUDGET_USD.matcher(lower);
        if (usd.find()) {
            double val = parseMagnitude(usd.group(1), usd.group(2));
            return Math.max(10, Math.min(100_000, Math.round(val)));
        }
        Matcher inr = BUDGET_INR.matcher(lower);
        if (inr.find()) {
            double valInr = parseMagnitude(inr.group(1), inr.group(2));
            double valUsd = Math.max(10, Math.round(valInr / 84.0));
            assumptions.add("Converted INR " + (long) valInr + " budget to ~$" + (long) valUsd + " USD");
            return valUsd;
        }
        Matcher word = BUDGET_WORD.matcher(lower);
        if (word.find()) {
            double val = parseMagnitude(word.group(1), word.group(2));
            return Math.max(10, Math.min(100_000, Math.round(val)));
        }
        double inferred = switch (traffic) {
            case "Very High" -> 1200;
            case "High" -> 450;
            case "Medium" -> 200;
            default -> 80;
        };
        if ("Machine Learning".equals(workload)) {
            inferred = Math.max(inferred, 500);
        }
        assumptions.add("No explicit budget found -> assumed $" + (long) inferred + "/month");
        return inferred;
    }

    private int detectCpu(String lower, String traffic, String workload, List<String> assumptions) {
        Matcher m = CPU.matcher(lower);
        if (m.find()) {
            return clamp(Integer.parseInt(m.group(1)), 1, 256);
        }
        int inferred = switch (traffic) {
            case "Very High" -> 16;
            case "High" -> 8;
            case "Medium" -> 4;
            default -> 2;
        };
        if ("Machine Learning".equals(workload) || "Data Analytics".equals(workload)) {
            inferred = Math.max(inferred, 8);
        }
        assumptions.add("Sized compute to " + inferred + " vCPU for " + traffic.toLowerCase(Locale.ROOT) + " traffic");
        return inferred;
    }

    private int detectRam(String lower, int cpu, String workload, List<String> assumptions) {
        Matcher m = RAM.matcher(lower);
        if (m.find()) {
            return clamp(Integer.parseInt(m.group(1)), 1, 4096);
        }
        int mult = ("Machine Learning".equals(workload) || "Database".equals(workload) || "Data Analytics".equals(workload)) ? 4 : 2;
        int inferred = clamp(cpu * mult, 2, 512);
        assumptions.add("Sized memory to " + inferred + " GB RAM (" + mult + " GB per vCPU)");
        return inferred;
    }

    private int detectStorage(String lower, String workload, List<String> assumptions) {
        Matcher m = STORAGE.matcher(lower);
        if (m.find()) {
            double val = Double.parseDouble(m.group(1));
            if ("tb".equalsIgnoreCase(m.group(2))) {
                val *= 1024;
            }
            return clamp((int) Math.round(val), 10, 100_000);
        }
        int inferred = switch (workload) {
            case "Storage & Backup" -> 2000;
            case "Data Analytics", "Machine Learning" -> 500;
            case "Database" -> 250;
            default -> containsAny(lower, "image", "photo", "video", "upload", "media") ? 300 : 100;
        };
        assumptions.add("Estimated " + inferred + " GB storage");
        return inferred;
    }

    private static double parseMagnitude(String num, String k) {
        double v = Double.parseDouble(num.replace(",", ""));
        return k != null ? v * 1000 : v;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static boolean containsAny(String text, String... needles) {
        for (String n : needles) {
            if (text.contains(n)) {
                return true;
            }
        }
        return false;
    }
}
