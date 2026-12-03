package com.cloudrecommendation.history;

import com.cloudrecommendation.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * One recommendation run saved for a signed-in user.
 */
@Entity
@Table(name = "recommendation_runs", indexes = @Index(name = "idx_runs_user_created", columnList = "user_id, created_at"))
public class RecommendationRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(length = 40, nullable = false)
    private String workload;

    private double budget;
    private int cpu;
    private int ram;
    private int storage;

    @Column(length = 20)
    private String traffic;

    @Column(length = 20)
    private String priority;

    @Column(length = 30)
    private String region;

    @Column(length = 20)
    private String commitment;

    @Column(length = 60)
    private String recommendedProvider;

    @Column(length = 20)
    private String recommendedProviderId;

    private double estimatedMonthlyCostUsd;
    private int topScore;

    @Column(length = 10)
    private String source;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public Instant getCreatedAt() { return createdAt; }
    public String getWorkload() { return workload; }
    public void setWorkload(String workload) { this.workload = workload; }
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
    public String getRecommendedProvider() { return recommendedProvider; }
    public void setRecommendedProvider(String v) { this.recommendedProvider = v; }
    public String getRecommendedProviderId() { return recommendedProviderId; }
    public void setRecommendedProviderId(String v) { this.recommendedProviderId = v; }
    public double getEstimatedMonthlyCostUsd() { return estimatedMonthlyCostUsd; }
    public void setEstimatedMonthlyCostUsd(double v) { this.estimatedMonthlyCostUsd = v; }
    public int getTopScore() { return topScore; }
    public void setTopScore(int topScore) { this.topScore = topScore; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
}
