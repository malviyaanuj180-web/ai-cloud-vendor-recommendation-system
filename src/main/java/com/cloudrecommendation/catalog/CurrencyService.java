package com.cloudrecommendation.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Provides exchange rates relative to USD for multi-currency display and reporting.
 * Fetches live daily rates from open.er-api.com (cached for 6 hours) and falls back
 * cleanly to curated reference rates when offline or in tests.
 */
@Service
public class CurrencyService {

    private static final Logger log = LoggerFactory.getLogger(CurrencyService.class);
    private static final Duration CACHE_TTL = Duration.ofHours(6);

    public record CurrencyInfo(String code, String name, String symbol, double rateFromUsd) {
    }

    public record CurrenciesResponse(
            String base,
            String source,
            Instant updatedAt,
            List<CurrencyInfo> currencies) {
    }

    private record Meta(String code, String name, String symbol, double fallbackRate) {
    }

    private static final List<Meta> SUPPORTED = List.of(
            new Meta("USD", "US Dollar", "$", 1.0),
            new Meta("INR", "Indian Rupee", "₹", 84.50),
            new Meta("EUR", "Euro", "€", 0.92),
            new Meta("GBP", "British Pound", "£", 0.79),
            new Meta("AUD", "Australian Dollar", "A$", 1.54),
            new Meta("CAD", "Canadian Dollar", "C$", 1.39),
            new Meta("SGD", "Singapore Dollar", "S$", 1.34),
            new Meta("JPY", "Japanese Yen", "¥", 153.0)
    );

    private final RestClient restClient;
    private final ObjectMapper mapper;
    private volatile CurrenciesResponse cached;

    public CurrencyService(ObjectMapper mapper) {
        this.mapper = mapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(4));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder()
                .baseUrl("https://open.er-api.com")
                .requestFactory(factory)
                .build();
    }

    public CurrenciesResponse getCurrencies() {
        CurrenciesResponse current = cached;
        if (current != null && Duration.between(current.updatedAt(), Instant.now()).compareTo(CACHE_TTL) < 0) {
            return current;
        }
        synchronized (this) {
            current = cached;
            if (current != null && Duration.between(current.updatedAt(), Instant.now()).compareTo(CACHE_TTL) < 0) {
                return current;
            }
            cached = fetchLiveOrFallback();
            return cached;
        }
    }

    public CurrencyInfo resolve(String code) {
        String upper = (code == null || code.isBlank()) ? "USD" : code.trim().toUpperCase(Locale.ROOT);
        return getCurrencies().currencies().stream()
                .filter(c -> c.code().equals(upper))
                .findFirst()
                .orElseGet(() -> getCurrencies().currencies().get(0));
    }

    private CurrenciesResponse fetchLiveOrFallback() {
        try {
            String raw = restClient.get()
                    .uri("/v6/latest/USD")
                    .retrieve()
                    .body(String.class);
            JsonNode ratesNode = mapper.readTree(raw).path("rates");
            if (ratesNode.isObject() && ratesNode.has("INR") && ratesNode.has("EUR")) {
                Map<String, Double> live = new LinkedHashMap<>();
                for (Meta m : SUPPORTED) {
                    double rate = ratesNode.path(m.code()).asDouble(m.fallbackRate());
                    live.put(m.code(), Math.round(rate * 10000.0) / 10000.0);
                }
                List<CurrencyInfo> list = SUPPORTED.stream()
                        .map(m -> new CurrencyInfo(m.code(), m.name(), m.symbol(), live.get(m.code())))
                        .toList();
                return new CurrenciesResponse("USD", "live", Instant.now(), list);
            }
        } catch (Exception ex) {
            log.debug("Live FX fetch unavailable, using reference rates: {}", ex.getMessage());
        }
        List<CurrencyInfo> fallback = SUPPORTED.stream()
                .map(m -> new CurrencyInfo(m.code(), m.name(), m.symbol(), m.fallbackRate()))
                .toList();
        return new CurrenciesResponse("USD", "reference", Instant.now(), fallback);
    }
}
