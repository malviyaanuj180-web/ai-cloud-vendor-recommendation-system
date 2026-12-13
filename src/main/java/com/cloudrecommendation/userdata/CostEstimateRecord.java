package com.cloudrecommendation.userdata;

import com.cloudrecommendation.entity.User;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * Persists real Cost Estimator calculations performed by authenticated users (cost_estimates table).
 */
@Entity
@Table(name = "cost_estimates", indexes = {
        @Index(name = "idx_cost_user_created", columnList = "user_id, created_at")
})
public class CostEstimateRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 32)
    private String providerId;

    @Column(nullable = false, length = 80)
    private String providerName;

    @Column(nullable = false)
    private int cpu;

    @Column(nullable = false)
    private int ram;

    @Column(nullable = false)
    private int instances;

    @Column(nullable = false)
    private int storageGb;

    @Column(nullable = false)
    private int databaseGb;

    @Column(nullable = false)
    private int outboundGb;

    @Column(nullable = false, length = 32)
    private String commitment;

    @Column(nullable = false)
    private double monthlyCostUsd;

    @Column(nullable = false)
    private double annualCostUsd;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public String getProviderId() { return providerId; }
    public void setProviderId(String providerId) { this.providerId = providerId; }
    public String getProviderName() { return providerName; }
    public void setProviderName(String providerName) { this.providerName = providerName; }
    public int getCpu() { return cpu; }
    public void setCpu(int cpu) { this.cpu = cpu; }
    public int getRam() { return ram; }
    public void setRam(int ram) { this.ram = ram; }
    public int getInstances() { return instances; }
    public void setInstances(int instances) { this.instances = instances; }
    public int getStorageGb() { return storageGb; }
    public void setStorageGb(int storageGb) { this.storageGb = storageGb; }
    public int getDatabaseGb() { return databaseGb; }
    public void setDatabaseGb(int databaseGb) { this.databaseGb = databaseGb; }
    public int getOutboundGb() { return outboundGb; }
    public void setOutboundGb(int outboundGb) { this.outboundGb = outboundGb; }
    public String getCommitment() { return commitment; }
    public void setCommitment(String commitment) { this.commitment = commitment; }
    public double getMonthlyCostUsd() { return monthlyCostUsd; }
    public void setMonthlyCostUsd(double monthlyCostUsd) { this.monthlyCostUsd = monthlyCostUsd; }
    public double getAnnualCostUsd() { return annualCostUsd; }
    public void setAnnualCostUsd(double annualCostUsd) { this.annualCostUsd = annualCostUsd; }
    public Instant getCreatedAt() { return createdAt; }
}
