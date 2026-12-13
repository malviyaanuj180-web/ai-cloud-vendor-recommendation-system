package com.cloudrecommendation.userdata;

import com.cloudrecommendation.entity.User;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * Real user-bookmarked cloud recommendations persisted in MySQL (saved_recommendations table).
 */
@Entity
@Table(name = "saved_recommendations", indexes = {
        @Index(name = "idx_saved_user_created", columnList = "user_id, created_at")
})
public class SavedRecommendation {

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

    @Column(nullable = false, length = 140)
    private String service;

    @Column(nullable = false, length = 64)
    private String workload;

    @Column(nullable = false)
    private double monthlyCostUsd;

    @Column(nullable = false)
    private int score;

    @Column(nullable = false)
    private double budget;

    @Column(nullable = false)
    private int cpu;

    @Column(nullable = false)
    private int ram;

    @Column(nullable = false)
    private int storage;

    @Column(nullable = false, length = 32)
    private String traffic;

    @Column(nullable = false, length = 32)
    private String priority;

    @Column(nullable = false, length = 32)
    private String region;

    @Column(nullable = false, length = 32)
    private String commitment;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public String getProviderId() { return providerId; }
    public void setProviderId(String providerId) { this.providerId = providerId; }
    public String getProviderName() { return providerName; }
    public void setProviderName(String providerName) { this.providerName = providerName; }
    public String getService() { return service; }
    public void setService(String service) { this.service = service; }
    public String getWorkload() { return workload; }
    public void setWorkload(String workload) { this.workload = workload; }
    public double getMonthlyCostUsd() { return monthlyCostUsd; }
    public void setMonthlyCostUsd(double monthlyCostUsd) { this.monthlyCostUsd = monthlyCostUsd; }
    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }
    public double getBudget() { return budget; }
    public void setBudget(double budget) { this.budget = budget; }
    public int getCpu() { return cpu; }
    public void setCpu(int cpu) { this.cpu = cpu; }
    public int getRam() { return ram; }
    public void setRam(int ram) { this.ram = ram; }
    public int getStorage() { return storage; }
    public void setStorage(int storage) { this.storage = storage; }
    public String getTraffic() { return traffic; }
    public void setTraffic(String traffic) { this.traffic = traffic; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }
    public String getCommitment() { return commitment; }
    public void setCommitment(String commitment) { this.commitment = commitment; }
    public Instant getCreatedAt() { return createdAt; }
}
