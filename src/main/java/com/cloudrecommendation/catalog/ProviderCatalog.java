package com.cloudrecommendation.catalog;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads the versioned provider catalogue once at startup and exposes lookups.
 * Supports thread-safe live rate overrides pushed by {@link LivePricingSyncService}.
 */
@Component
public class ProviderCatalog {

    public record CatalogData(
            String catalogVersion,
            String lastReviewed,
            String disclaimer,
            Map<String, Integer> egressGbByTraffic,
            List<ProviderProfile> providers) {
    }

    private final CatalogData data;
    private final Map<String, ProviderProfile> liveOverrides = new ConcurrentHashMap<>();

    public ProviderCatalog() {
        this("catalog/providers.json");
    }

    public ProviderCatalog(String classpathLocation) {
        ObjectMapper mapper = new ObjectMapper()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        try (InputStream in = new ClassPathResource(classpathLocation).getInputStream()) {
            this.data = mapper.readValue(in, CatalogData.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to load provider catalogue " + classpathLocation, e);
        }
        if (data.providers() == null || data.providers().isEmpty()) {
            throw new IllegalStateException("Provider catalogue is empty");
        }
    }

    public List<ProviderProfile> providers() {
        if (liveOverrides.isEmpty()) {
            return data.providers();
        }
        return data.providers().stream()
                .map(p -> liveOverrides.getOrDefault(p.id(), p))
                .toList();
    }

    /**
     * Applies live-synced compute and RAM hourly rates (e.g., from Microsoft Azure Retail Prices API)
     * so all subsequent recommendations, cost estimates, and FinOps simulations use real-time rates.
     */
    public void updateLiveComputeRates(String providerId, double vcpuHour, double gbRamHour) {
        if (providerId == null || vcpuHour <= 0 || gbRamHour <= 0) {
            return;
        }
        data.providers().stream()
                .filter(p -> p.id().equalsIgnoreCase(providerId))
                .findFirst()
                .ifPresent(base -> {
                    ProviderProfile.Rates r = base.rates();
                    ProviderProfile.Rates updatedRates = new ProviderProfile.Rates(
                            vcpuHour,
                            gbRamHour,
                            r.storageGbMonth(),
                            r.objectStorageGbMonth(),
                            r.managedDbGbMonth(),
                            r.egressGb(),
                            r.freeEgressGb(),
                            r.acceleratorMultiplier());
                    liveOverrides.put(base.id(), new ProviderProfile(
                            base.id(), base.name(), base.shortName(), base.color(),
                            base.website(), base.description(), base.freeTier(), base.baseMonthly(),
                            updatedRates, base.discounts(), base.ratings(), base.regionsTotal(),
                            base.regions(), base.services(), base.pros(), base.cons()));
                });
    }

    public String version() {
        return data.catalogVersion();
    }

    public String lastReviewed() {
        return data.lastReviewed();
    }

    public String disclaimer() {
        return data.disclaimer();
    }

    public int egressGbFor(String traffic) {
        Integer gb = data.egressGbByTraffic().get(traffic);
        if (gb == null) {
            throw new IllegalArgumentException("Traffic must be one of " + data.egressGbByTraffic().keySet());
        }
        return gb;
    }

    /** Find a provider by id ("aws") or display / short name ("AWS", "Microsoft Azure", "GCP"). */
    public Optional<ProviderProfile> find(String idOrName) {
        if (idOrName == null) {
            return Optional.empty();
        }
        String key = idOrName.trim().toLowerCase(Locale.ROOT);
        return providers().stream()
                .filter(p -> p.id().equals(key)
                        || p.name().toLowerCase(Locale.ROOT).equals(key)
                        || p.shortName().toLowerCase(Locale.ROOT).equals(key)
                        || (key.contains("google") && p.id().equals("gcp"))
                        || (key.contains("azure") && p.id().equals("azure"))
                        || (key.contains("oracle") && p.id().equals("oci"))
                        || ((key.contains("linode") || key.contains("akamai")) && p.id().equals("linode"))
                        || (key.contains("amazon") && p.id().equals("aws")))
                .findFirst();
    }

    public ProviderProfile require(String idOrName) {
        return find(idOrName).orElseThrow(() ->
                new IllegalArgumentException("Unknown cloud provider: " + idOrName));
    }
}
