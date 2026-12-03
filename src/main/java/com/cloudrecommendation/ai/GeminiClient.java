package com.cloudrecommendation.ai;

import com.cloudrecommendation.catalog.Options;
import com.cloudrecommendation.recommendation.RecommendationRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Optional Gemini integration using Spring's {@link RestClient}.
 * If no API key is configured, {@link #isEnabled()} is false and the caller uses the rule-based engine.
 */
@Component
public class GeminiClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);

    public record GeminiExtraction(RecommendationRequest requirements, List<String> assumptions, String narrative) {
    }

    private final String apiKey;
    private final String model;
    private final RestClient restClient;
    private final ObjectMapper mapper;

    public GeminiClient(
            @Value("${app.ai.gemini.api-key:}") String apiKey,
            @Value("${app.ai.gemini.model:gemini-2.5-flash}") String model,
            @Value("${app.ai.gemini.timeout-seconds:20}") int timeoutSeconds,
            ObjectMapper mapper) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        this.mapper = mapper;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(Math.min(10, timeoutSeconds)));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        this.restClient = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com")
                .requestFactory(factory)
                .build();
    }

    public boolean isEnabled() {
        return !apiKey.isBlank();
    }

    public String model() {
        return isEnabled() ? model : null;
    }

    public Optional<GeminiExtraction> extractRequirements(String userPrompt) {
        if (!isEnabled()) {
            return Optional.empty();
        }
        try {
            String instruction = """
                    You are a cloud solutions architect. Convert the user's project description into structured
                    cloud sizing requirements and a concise 2-paragraph architecture advice summary in Markdown.
                    Return ONLY valid JSON matching this exact schema (no markdown fences):
                    {
                      "workload": one of %s,
                      "budget": number (monthly USD, between 10 and 100000),
                      "cpu": integer (1..256),
                      "ram": integer (GB, 1..4096),
                      "storage": integer (GB, 10..100000),
                      "traffic": one of %s,
                      "priority": one of %s,
                      "region": one of %s,
                      "commitment": one of %s,
                      "assumptions": ["short assumption 1", "short assumption 2"],
                      "narrative": "2 concise markdown paragraphs explaining sizing choices and key architectural tips."
                    }
                    User description: %s
                    """.formatted(Options.WORKLOADS, Options.TRAFFIC, Options.PRIORITIES,
                    Options.REGIONS, Options.COMMITMENTS, userPrompt);

            Map<String, Object> body = Map.of(
                    "contents", List.of(Map.of("parts", List.of(Map.of("text", instruction)))),
                    "generationConfig", Map.of("responseMimeType", "application/json", "temperature", 0.2));

            String raw = restClient.post()
                    .uri("/v1beta/models/{model}:generateContent?key={key}", model, apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            JsonNode root = mapper.readTree(raw);
            String text = root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText("");
            if (text.isBlank()) {
                return Optional.empty();
            }
            JsonNode json = mapper.readTree(stripFences(text));

            RecommendationRequest req = new RecommendationRequest(
                    Options.canonical(json.path("workload").asText("Web Application"), Options.WORKLOADS, "Workload", "Web Application"),
                    Math.max(10, Math.min(100_000, json.path("budget").asDouble(200))),
                    Math.max(1, Math.min(256, json.path("cpu").asInt(4))),
                    Math.max(1, Math.min(4096, json.path("ram").asInt(8))),
                    Math.max(10, Math.min(100_000, json.path("storage").asInt(100))),
                    Options.canonical(json.path("traffic").asText("Medium"), Options.TRAFFIC, "Traffic", "Medium"),
                    Options.canonical(json.path("priority").asText("Balanced"), Options.PRIORITIES, "Priority", "Balanced"),
                    Options.canonical(json.path("region").asText("Global"), Options.REGIONS, "Region", "Global"),
                    Options.canonical(json.path("commitment").asText("On-demand"), Options.COMMITMENTS, "Commitment", "On-demand"),
                    5.0, null);

            List<String> assumptions = new ArrayList<>();
            json.path("assumptions").forEach(n -> {
                if (n.isTextual() && !n.asText().isBlank()) {
                    assumptions.add(n.asText());
                }
            });
            String narrative = json.path("narrative").asText("");
            return Optional.of(new GeminiExtraction(req, assumptions, narrative));
        } catch (Exception ex) {
            log.warn("Gemini extraction failed, falling back to rule-based engine: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private static String stripFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNl = trimmed.indexOf('\n');
            int lastFence = trimmed.lastIndexOf("```");
            if (firstNl > 0 && lastFence > firstNl) {
                return trimmed.substring(firstNl + 1, lastFence).trim();
            }
        }
        return trimmed;
    }
}
