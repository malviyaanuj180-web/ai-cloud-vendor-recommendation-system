package com.cloudrecommendation.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Populates the cloud_providers table from verified published catalog rates on startup,
 * and supports live real-time pricing sync from Microsoft's official Azure Retail Prices API
 * (https://prices.azure.com/api/retail/prices — free, public, no API key required).
 */
@Service
public class LivePricingSyncService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LivePricingSyncService.class);

    private static final String AZURE_RETAIL_URL =
            "https://prices.azure.com/api/retail/prices?%24filter=serviceName%20eq%20'Virtual%20Machines'%20and%20armSkuName%20eq%20'Standard_D2s_v5'%20and%20priceType%20eq%20'Consumption'%20and%20armRegionName%20eq%20'eastus'";

    public record SyncResult(
            boolean liveApiSucceeded,
            String liveProviderSynced,
            String liveSku,
            Double liveHourlyVmPriceUsd,
            String message,
            Instant syncedAt,
            List<CloudProviderPricingEntity> providers
    ) {
    }

    private final ProviderCatalog catalog;
    private final CloudProviderPricingRepository repo;
    private final ObjectMapper mapper;
    private final HttpClient httpClient;

    public LivePricingSyncService(
            ProviderCatalog catalog,
            CloudProviderPricingRepository repo,
            ObjectMapper mapper) {
        this.catalog = catalog;
        this.repo = repo;
        this.mapper = mapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(6))
                .build();
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        ensureSeeded();
        // Refresh live Azure Retail VM pricing asynchronously on startup so boot never blocks
        CompletableFuture.runAsync(() -> {
            try {
                SyncResult res = syncLiveAzurePricing();
                log.info("Startup live pricing sync: {}", res.message());
            } catch (Exception ex) {
                log.debug("Background Azure live sync skipped: {}", ex.getMessage());
            }
        });
    }

    @Transactional
    public void ensureSeeded() {
        for (ProviderProfile p : catalog.providers()) {
            if (repo.existsById(p.id())) {
                continue;
            }
            CloudProviderPricingEntity entity = new CloudProviderPricingEntity();
            entity.setId(p.id());
            entity.setName(p.name());
            entity.setShortName(p.shortName());
            entity.setVcpuHour(p.rates().vcpuHour());
            entity.setGbRamHour(p.rates().gbRamHour());
            entity.setStorageGbMonth(p.rates().storageGbMonth());
            entity.setObjectStorageGbMonth(p.rates().objectStorageGbMonth());
            entity.setManagedDbGbMonth(p.rates().managedDbGbMonth());
            entity.setEgressGb(p.rates().egressGb());
            entity.setFreeEgressGb(p.rates().freeEgressGb());
            entity.setPricingSource("VERIFIED_CATALOG");
            entity.setLiveSku(p.service("compute"));
            entity.setLastSyncedAt(Instant.now());
            repo.save(entity);
        }
    }

    @Transactional(readOnly = true)
    public List<CloudProviderPricingEntity> listAll() {
        return repo.findAll();
    }

    /**
     * Calls Microsoft Azure's official Retail Prices API to fetch the live hourly Linux VM
     * rate for Standard_D2s_v5 (2 vCPU, 8 GB RAM, East US) and updates the azure row in DB.
     */
    @Transactional
    public SyncResult syncLiveAzurePricing() {
        ensureSeeded();
        Instant now = Instant.now();

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(AZURE_RETAIL_URL))
                    .timeout(Duration.ofSeconds(8))
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                JsonNode root = mapper.readTree(response.body());
                JsonNode items = root.path("Items");
                Double linuxHourly = null;
                if (items.isArray()) {
                    for (JsonNode item : items) {
                        String productName = item.path("productName").asText("");
                        String meterName = item.path("meterName").asText("");
                        // Pick standard Linux Consumption meter (exclude Windows / Spot / Low Priority)
                        if (!productName.contains("Windows")
                                && !meterName.contains("Spot")
                                && !meterName.contains("Low Priority")) {
                            double price = item.path("retailPrice").asDouble(0.0);
                            if (price > 0.01) {
                                linuxHourly = price;
                                break;
                            }
                        }
                    }
                }

                if (linuxHourly != null) {
                    // Standard_D2s_v5 = 2 vCPU, 8 GB RAM -> split ~65% compute / ~35% memory
                    double vcpuHour = Math.round((linuxHourly * 0.65 / 2.0) * 10000.0) / 10000.0;
                    double ramHour = Math.round((linuxHourly * 0.35 / 8.0) * 10000.0) / 10000.0;

                    CloudProviderPricingEntity azure = repo.findById("azure").orElse(null);
                    if (azure != null) {
                        azure.setVcpuHour(vcpuHour);
                        azure.setGbRamHour(ramHour);
                        azure.setPricingSource("LIVE_AZURE_RETAIL_API");
                        azure.setLiveSku("Standard_D2s_v5 (East US)");
                        azure.setLastSyncedAt(now);
                        repo.save(azure);
                    }
                    catalog.updateLiveComputeRates("azure", vcpuHour, ramHour);

                    return new SyncResult(
                            true,
                            "Microsoft Azure",
                            "Standard_D2s_v5 (2 vCPU, 8 GB RAM, East US)",
                            Math.round(linuxHourly * 10000.0) / 10000.0,
                            String.format("Synced live Azure rate ($%.4f/hr) from prices.azure.com and updated cloud_providers table.", linuxHourly),
                            now,
                            repo.findAll()
                    );
                }
            }
        } catch (Exception ex) {
            log.warn("Live Azure Retail Prices sync unavailable ({}); keeping verified database catalog.", ex.getMessage());
        }

        return new SyncResult(
                false,
                null,
                null,
                null,
                "Live Azure API unreachable right now — using verified cloud_providers database catalog.",
                now,
                repo.findAll()
        );
    }
}
