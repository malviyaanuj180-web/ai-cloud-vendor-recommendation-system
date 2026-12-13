package com.cloudrecommendation.userdata;

import com.cloudrecommendation.entity.User;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * Persists real AI Cloud Architect chat turns in MySQL (ai_chat_messages table).
 */
@Entity
@Table(name = "ai_chat_messages", indexes = {
        @Index(name = "idx_aichat_user_created", columnList = "user_id, created_at")
})
public class AiChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 16)
    private String role; // "user" or "assistant"

    @Lob
    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(length = 80)
    private String recommendedProvider;

    private Double estimatedMonthlyCostUsd;

    private Integer topScore;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String payloadJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getRecommendedProvider() { return recommendedProvider; }
    public void setRecommendedProvider(String recommendedProvider) { this.recommendedProvider = recommendedProvider; }
    public Double getEstimatedMonthlyCostUsd() { return estimatedMonthlyCostUsd; }
    public void setEstimatedMonthlyCostUsd(Double estimatedMonthlyCostUsd) { this.estimatedMonthlyCostUsd = estimatedMonthlyCostUsd; }
    public Integer getTopScore() { return topScore; }
    public void setTopScore(Integer topScore) { this.topScore = topScore; }
    public String getPayloadJson() { return payloadJson; }
    public void setPayloadJson(String payloadJson) { this.payloadJson = payloadJson; }
    public Instant getCreatedAt() { return createdAt; }
}
