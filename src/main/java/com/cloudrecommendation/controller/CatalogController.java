package com.cloudrecommendation.controller;

import com.cloudrecommendation.catalog.CloudProviderPricingEntity;
import com.cloudrecommendation.catalog.CurrencyService;
import com.cloudrecommendation.catalog.CurrencyService.CurrenciesResponse;
import com.cloudrecommendation.catalog.LivePricingSyncService;
import com.cloudrecommendation.catalog.LivePricingSyncService.SyncResult;
import com.cloudrecommendation.catalog.Options;
import com.cloudrecommendation.catalog.ProviderCatalog;
import com.cloudrecommendation.catalog.ProviderProfile;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "Catalog", description = "Provider reference catalogue, live pricing sync, live exchange rates and supported options")
public class CatalogController {

    public record ProvidersResponse(
            String catalogVersion,
            String lastReviewed,
            String disclaimer,
            List<ProviderProfile> providers) {
    }

    public record OptionsResponse(
            List<String> workloads,
            List<String> traffic,
            List<String> priorities,
            List<String> regions,
            List<String> commitments) {
    }

    private final ProviderCatalog catalog;
    private final CurrencyService currencyService;
    private final LivePricingSyncService livePricingSyncService;

    public CatalogController(
            ProviderCatalog catalog,
            CurrencyService currencyService,
            LivePricingSyncService livePricingSyncService) {
        this.catalog = catalog;
        this.currencyService = currencyService;
        this.livePricingSyncService = livePricingSyncService;
    }

    @GetMapping("/api/providers")
    @Operation(summary = "List all supported cloud providers with reference rates, ratings and regions")
    public ProvidersResponse providers() {
        return new ProvidersResponse(
                catalog.version(), catalog.lastReviewed(), catalog.disclaimer(), catalog.providers());
    }

    @GetMapping("/api/providers/pricing-table")
    @Operation(summary = "Read persisted cloud_providers pricing rows directly from the database")
    public List<CloudProviderPricingEntity> pricingTable() {
        return livePricingSyncService.listAll();
    }

    @PostMapping("/api/providers/sync")
    @Operation(summary = "Sync live real-time Azure VM retail pricing from prices.azure.com into the database")
    public SyncResult syncLivePricing() {
        return livePricingSyncService.syncLiveAzurePricing();
    }

    @GetMapping("/api/meta/options")
    @Operation(summary = "List valid workloads, traffic levels, priorities, regions and commitments")
    public OptionsResponse options() {
        return new OptionsResponse(
                Options.WORKLOADS, Options.TRAFFIC, Options.PRIORITIES, Options.REGIONS, Options.COMMITMENTS);
    }

    @GetMapping("/api/meta/currencies")
    @Operation(summary = "List supported display currencies with live USD exchange rates")
    public CurrenciesResponse currencies() {
        return currencyService.getCurrencies();
    }
}
