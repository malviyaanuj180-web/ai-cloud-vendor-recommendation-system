package com.cloudrecommendation.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Persists all 8 cloud providers' pricing rates in MySQL/H2 (cloud_providers table),
 * updated via Microsoft Azure's live Retail Prices API and verified published catalog rates.
 */
@Entity
@Table(name = "cloud_providers")
public class CloudProviderPricingEntity {

    @Id
    @Column(length = 32)
    private String id;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false, length = 32)
    private String shortName;

    @Column(nullable = false)
    private double vcpuHour;

    @Column(nullable = false)
    private double gbRamHour;

    @Column(nullable = false)
    private double storageGbMonth;

    @Column(nullable = false)
    private double objectStorageGbMonth;

    @Column(nullable = false)
    private double managedDbGbMonth;

    @Column(nullable = false)
    private double egressGb;

    @Column(nullable = false)
    private double freeEgressGb;

    @Column(nullable = false, length = 40)
    private String pricingSource;

    @Column(length = 80)
    private String liveSku;

    @Column(nullable = false)
    private Instant lastSyncedAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getShortName() { return shortName; }
    public void setShortName(String shortName) { this.shortName = shortName; }

    public double getVcpuHour() { return vcpuHour; }
    public void setVcpuHour(double vcpuHour) { this.vcpuHour = vcpuHour; }

    public double getGbRamHour() { return gbRamHour; }
    public void setGbRamHour(double gbRamHour) { this.gbRamHour = gbRamHour; }

    public double getStorageGbMonth() { return storageGbMonth; }
    public void setStorageGbMonth(double storageGbMonth) { this.storageGbMonth = storageGbMonth; }

    public double getObjectStorageGbMonth() { return objectStorageGbMonth; }
    public void setObjectStorageGbMonth(double objectStorageGbMonth) { this.objectStorageGbMonth = objectStorageGbMonth; }

    public double getManagedDbGbMonth() { return managedDbGbMonth; }
    public void setManagedDbGbMonth(double managedDbGbMonth) { this.managedDbGbMonth = managedDbGbMonth; }

    public double getEgressGb() { return egressGb; }
    public void setEgressGb(double egressGb) { this.egressGb = egressGb; }

    public double getFreeEgressGb() { return freeEgressGb; }
    public void setFreeEgressGb(double freeEgressGb) { this.freeEgressGb = freeEgressGb; }

    public String getPricingSource() { return pricingSource; }
    public void setPricingSource(String pricingSource) { this.pricingSource = pricingSource; }

    public String getLiveSku() { return liveSku; }
    public void setLiveSku(String liveSku) { this.liveSku = liveSku; }

    public Instant getLastSyncedAt() { return lastSyncedAt; }
    public void setLastSyncedAt(Instant lastSyncedAt) { this.lastSyncedAt = lastSyncedAt; }
}
