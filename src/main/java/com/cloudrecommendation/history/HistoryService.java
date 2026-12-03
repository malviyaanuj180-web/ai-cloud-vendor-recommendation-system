package com.cloudrecommendation.history;

import com.cloudrecommendation.entity.User;
import com.cloudrecommendation.recommendation.RecommendationResponse;
import com.cloudrecommendation.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

@Service
public class HistoryService {

    public record HistoryItem(
            Long id,
            Instant createdAt,
            String workload,
            double budget,
            int cpu,
            int ram,
            int storage,
            String traffic,
            String priority,
            String region,
            String commitment,
            String recommendedProvider,
            String recommendedProviderId,
            double estimatedMonthlyCostUsd,
            int topScore,
            String source) {

        static HistoryItem of(RecommendationRun r) {
            return new HistoryItem(r.getId(), r.getCreatedAt(), r.getWorkload(), r.getBudget(), r.getCpu(),
                    r.getRam(), r.getStorage(), r.getTraffic(), r.getPriority(), r.getRegion(),
                    r.getCommitment(), r.getRecommendedProvider(), r.getRecommendedProviderId(),
                    r.getEstimatedMonthlyCostUsd(), r.getTopScore(), r.getSource());
        }
    }

    public record MonthlyRuns(String month, long runs) {
    }

    public record HistoryStats(
            int totalRuns,
            double avgBudget,
            double avgBestCost,
            String favouriteProvider,
            Map<String, Long> providerCounts,
            List<MonthlyRuns> monthlyRuns) {
    }

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy-MM").withZone(ZoneOffset.UTC);

    private final RecommendationRunRepository runs;
    private final UserRepository users;

    public HistoryService(RecommendationRunRepository runs, UserRepository users) {
        this.runs = runs;
        this.users = users;
    }

    /** Persist a run for the signed-in user; anonymous calls are not stored. */
    @Transactional
    public void record(Optional<String> email, RecommendationResponse response, String source) {
        if (email.isEmpty() || response.results().isEmpty()) {
            return;
        }
        Optional<User> user = users.findByEmail(email.get());
        if (user.isEmpty()) {
            return;
        }
        var in = response.input();
        var best = response.results().get(0);
        RecommendationRun run = new RecommendationRun();
        run.setUser(user.get());
        run.setWorkload(in.workload());
        run.setBudget(in.budget());
        run.setCpu(in.cpu());
        run.setRam(in.ram());
        run.setStorage(in.storage());
        run.setTraffic(in.traffic());
        run.setPriority(in.priority());
        run.setRegion(in.region());
        run.setCommitment(in.commitment());
        run.setRecommendedProvider(best.provider());
        run.setRecommendedProviderId(best.id());
        run.setEstimatedMonthlyCostUsd(best.monthlyCost());
        run.setTopScore(best.score());
        run.setSource(source);
        runs.save(run);
    }

    @Transactional(readOnly = true)
    public List<HistoryItem> list(String email) {
        return runs.findByUserIdOrderByCreatedAtDesc(userId(email)).stream().map(HistoryItem::of).toList();
    }

    @Transactional
    public void delete(String email, Long id) {
        RecommendationRun run = runs.findByIdAndUserId(id, userId(email))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "History item not found"));
        runs.delete(run);
    }

    @Transactional
    public void clear(String email) {
        runs.deleteAllForUser(userId(email));
    }

    @Transactional(readOnly = true)
    public HistoryStats stats(String email) {
        List<RecommendationRun> all = runs.findByUserIdOrderByCreatedAtDesc(userId(email));
        Map<String, Long> counts = new LinkedHashMap<>();
        Map<String, Long> months = new TreeMap<>();
        double budgetSum = 0;
        double costSum = 0;
        for (RecommendationRun r : all) {
            counts.merge(r.getRecommendedProvider(), 1L, Long::sum);
            months.merge(MONTH.format(r.getCreatedAt()), 1L, Long::sum);
            budgetSum += r.getBudget();
            costSum += r.getEstimatedMonthlyCostUsd();
        }
        String favourite = counts.entrySet().stream()
                .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        int n = all.size();
        return new HistoryStats(
                n,
                n == 0 ? 0 : Math.round(budgetSum / n * 100) / 100.0,
                n == 0 ? 0 : Math.round(costSum / n * 100) / 100.0,
                favourite,
                counts,
                months.entrySet().stream().map(e -> new MonthlyRuns(e.getKey(), e.getValue())).toList());
    }

    private Long userId(String email) {
        return users.findByEmail(email)
                .map(User::getId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
    }
}
