package com.cloudrecommendation.userdata;

import com.cloudrecommendation.ai.AiDtos.ArchitectResponse;
import com.cloudrecommendation.entity.User;
import com.cloudrecommendation.recommendation.CostEstimateService.CostEstimateRequest;
import com.cloudrecommendation.recommendation.CostEstimateService.CostEstimateResponse;
import com.cloudrecommendation.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class UserDataService {

    public record SaveRecommendationRequest(
            String providerId,
            String providerName,
            String service,
            String workload,
            double monthlyCostUsd,
            int score,
            double budget,
            int cpu,
            int ram,
            int storage,
            String traffic,
            String priority,
            String region,
            String commitment
    ) {
    }

    public record SavedRecommendationDto(
            Long id,
            String providerId,
            String providerName,
            String service,
            String workload,
            double monthlyCostUsd,
            int score,
            double budget,
            int cpu,
            int ram,
            int storage,
            String traffic,
            String priority,
            String region,
            String commitment,
            Instant createdAt
    ) {
        static SavedRecommendationDto of(SavedRecommendation s) {
            return new SavedRecommendationDto(
                    s.getId(), s.getProviderId(), s.getProviderName(), s.getService(),
                    s.getWorkload(), s.getMonthlyCostUsd(), s.getScore(), s.getBudget(),
                    s.getCpu(), s.getRam(), s.getStorage(), s.getTraffic(), s.getPriority(),
                    s.getRegion(), s.getCommitment(), s.getCreatedAt()
            );
        }
    }

    public record AiChatMessageDto(
            Long id,
            String role,
            String content,
            String recommendedProvider,
            Double estimatedMonthlyCostUsd,
            Integer topScore,
            Object result,
            Instant createdAt
    ) {
    }

    public record CostEstimateHistoryDto(
            Long id,
            String providerId,
            String providerName,
            int cpu,
            int ram,
            int instances,
            int storageGb,
            int databaseGb,
            int outboundGb,
            String commitment,
            double monthlyCostUsd,
            double annualCostUsd,
            Instant createdAt
    ) {
        static CostEstimateHistoryDto of(CostEstimateRecord r) {
            return new CostEstimateHistoryDto(
                    r.getId(), r.getProviderId(), r.getProviderName(), r.getCpu(), r.getRam(),
                    r.getInstances(), r.getStorageGb(), r.getDatabaseGb(), r.getOutboundGb(),
                    r.getCommitment(), r.getMonthlyCostUsd(), r.getAnnualCostUsd(), r.getCreatedAt()
            );
        }
    }

    private final UserRepository users;
    private final SavedRecommendationRepository savedRepo;
    private final AiChatMessageRepository chatRepo;
    private final CostEstimateRecordRepository costRepo;
    private final ObjectMapper mapper;

    public UserDataService(
            UserRepository users,
            SavedRecommendationRepository savedRepo,
            AiChatMessageRepository chatRepo,
            CostEstimateRecordRepository costRepo,
            ObjectMapper mapper) {
        this.users = users;
        this.savedRepo = savedRepo;
        this.chatRepo = chatRepo;
        this.costRepo = costRepo;
        this.mapper = mapper;
    }

    /* ---------------- Saved Recommendations ---------------- */

    @Transactional(readOnly = true)
    public List<SavedRecommendationDto> listSaved(String email) {
        return savedRepo.findByUserIdOrderByCreatedAtDesc(requireUser(email).getId())
                .stream().map(SavedRecommendationDto::of).toList();
    }

    @Transactional
    public SavedRecommendationDto saveRecommendation(String email, SaveRecommendationRequest req) {
        User user = requireUser(email);
        SavedRecommendation entity = new SavedRecommendation();
        entity.setUser(user);
        entity.setProviderId(nonBlank(req.providerId(), "aws"));
        entity.setProviderName(nonBlank(req.providerName(), "AWS"));
        entity.setService(nonBlank(req.service(), "Compute"));
        entity.setWorkload(nonBlank(req.workload(), "Web Application"));
        entity.setMonthlyCostUsd(req.monthlyCostUsd());
        entity.setScore(req.score());
        entity.setBudget(req.budget());
        entity.setCpu(req.cpu());
        entity.setRam(req.ram());
        entity.setStorage(req.storage());
        entity.setTraffic(nonBlank(req.traffic(), "Medium"));
        entity.setPriority(nonBlank(req.priority(), "Balanced"));
        entity.setRegion(nonBlank(req.region(), "Global"));
        entity.setCommitment(nonBlank(req.commitment(), "On-demand"));
        return SavedRecommendationDto.of(savedRepo.save(entity));
    }

    @Transactional
    public void deleteSaved(String email, Long id) {
        SavedRecommendation item = savedRepo.findByIdAndUserId(id, requireUser(email).getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Saved recommendation not found"));
        savedRepo.delete(item);
    }

    /* ---------------- AI Chat Messages ---------------- */

    @Transactional
    public void recordAiChatTurn(Optional<String> emailOpt, String userPrompt, ArchitectResponse response) {
        if (emailOpt.isEmpty() || response == null) return;
        Optional<User> userOpt = users.findByEmail(emailOpt.get());
        if (userOpt.isEmpty()) return;
        User user = userOpt.get();

        AiChatMessage userMsg = new AiChatMessage();
        userMsg.setUser(user);
        userMsg.setRole("user");
        userMsg.setContent(userPrompt);
        chatRepo.save(userMsg);

        AiChatMessage botMsg = new AiChatMessage();
        botMsg.setUser(user);
        botMsg.setRole("assistant");
        botMsg.setContent(response.narrative() != null ? response.narrative() : "Architecture recommendation generated.");
        if (response.recommendation() != null && !response.recommendation().results().isEmpty()) {
            var top = response.recommendation().results().get(0);
            botMsg.setRecommendedProvider(top.provider());
            botMsg.setEstimatedMonthlyCostUsd(top.monthlyCost());
            botMsg.setTopScore(top.score());
        }
        try {
            botMsg.setPayloadJson(mapper.writeValueAsString(response));
        } catch (Exception ignored) {
            botMsg.setPayloadJson(null);
        }
        chatRepo.save(botMsg);
    }

    @Transactional(readOnly = true)
    public List<AiChatMessageDto> listAiChat(String email) {
        return chatRepo.findByUserIdOrderByCreatedAtAscIdAsc(requireUser(email).getId())
                .stream()
                .map(m -> {
                    Object parsed = null;
                    if (m.getPayloadJson() != null && !m.getPayloadJson().isBlank()) {
                        try {
                            parsed = mapper.readValue(m.getPayloadJson(), Object.class);
                        } catch (Exception ignored) {
                            parsed = null;
                        }
                    }
                    return new AiChatMessageDto(
                            m.getId(), m.getRole(), m.getContent(),
                            m.getRecommendedProvider(), m.getEstimatedMonthlyCostUsd(),
                            m.getTopScore(), parsed, m.getCreatedAt()
                    );
                })
                .toList();
    }

    @Transactional
    public void clearAiChat(String email) {
        chatRepo.deleteAllForUser(requireUser(email).getId());
    }

    /* ---------------- Cost Estimates ---------------- */

    @Transactional
    public void recordCostEstimate(Optional<String> emailOpt, CostEstimateRequest req, CostEstimateResponse res) {
        if (emailOpt.isEmpty() || res == null) return;
        Optional<User> userOpt = users.findByEmail(emailOpt.get());
        if (userOpt.isEmpty()) return;

        CostEstimateRecord rec = new CostEstimateRecord();
        rec.setUser(userOpt.get());
        rec.setProviderId(res.provider());
        rec.setProviderName(res.providerName());
        rec.setCpu(req.cpu());
        rec.setRam(req.ram());
        rec.setInstances(req.instances());
        rec.setStorageGb(req.storage());
        rec.setDatabaseGb(req.databaseStorage());
        rec.setOutboundGb(req.outboundGb());
        rec.setCommitment(res.commitment());
        rec.setMonthlyCostUsd(res.monthlyCost());
        rec.setAnnualCostUsd(res.annualCost());
        costRepo.save(rec);
    }

    @Transactional(readOnly = true)
    public List<CostEstimateHistoryDto> listCostEstimates(String email) {
        return costRepo.findTop30ByUserIdOrderByCreatedAtDesc(requireUser(email).getId())
                .stream().map(CostEstimateHistoryDto::of).toList();
    }

    private User requireUser(String email) {
        return users.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
    }

    private static String nonBlank(String val, String fallback) {
        return (val == null || val.isBlank()) ? fallback : val.trim();
    }
}
