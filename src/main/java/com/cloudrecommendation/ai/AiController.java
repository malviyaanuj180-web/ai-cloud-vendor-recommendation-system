package com.cloudrecommendation.ai;

import com.cloudrecommendation.ai.AiDtos.ArchitectRequest;
import com.cloudrecommendation.ai.AiDtos.ArchitectResponse;
import com.cloudrecommendation.ai.AiDtos.StatusResponse;
import com.cloudrecommendation.history.HistoryService;
import com.cloudrecommendation.userdata.UserDataService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/api/ai")
@Tag(name = "AI Cloud Architect", description = "Natural-language cloud sizing, recommendations and architecture blueprints")
public class AiController {

    private final AiArchitectService aiService;
    private final HistoryService historyService;
    private final UserDataService userDataService;
    private final int maxRequestsPerMinute;
    private final Map<String, Deque<Long>> rateBuckets = new ConcurrentHashMap<>();

    public AiController(
            AiArchitectService aiService,
            HistoryService historyService,
            UserDataService userDataService,
            @Value("${app.ai.rate-limit-per-minute:20}") int maxRequestsPerMinute) {
        this.aiService = aiService;
        this.historyService = historyService;
        this.userDataService = userDataService;
        this.maxRequestsPerMinute = maxRequestsPerMinute;
    }

    @GetMapping("/status")
    @Operation(summary = "Check whether Gemini AI is enabled or rule-based mode is active")
    public StatusResponse status() {
        return aiService.status();
    }

    @PostMapping("/architect")
    @Operation(summary = "Turn a plain-English workload description into a recommendation and architecture blueprint")
    public ArchitectResponse architect(
            @Valid @RequestBody ArchitectRequest request,
            @AuthenticationPrincipal UserDetails principal,
            HttpServletRequest httpRequest) {
        enforceRateLimit(clientKey(principal, httpRequest));
        ArchitectResponse response = aiService.architect(request.prompt());
        Optional<String> emailOpt = Optional.ofNullable(principal).map(UserDetails::getUsername);
        historyService.record(emailOpt, response.recommendation(), "ai");
        userDataService.recordAiChatTurn(emailOpt, request.prompt(), response);
        return response;
    }

    private String clientKey(UserDetails principal, HttpServletRequest request) {
        if (principal != null) {
            return "user:" + principal.getUsername();
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        return "ip:" + (forwarded != null && !forwarded.isBlank()
                ? forwarded.split(",")[0].trim()
                : request.getRemoteAddr());
    }

    private void enforceRateLimit(String key) {
        if (maxRequestsPerMinute <= 0) {
            return;
        }
        long now = Instant.now().toEpochMilli();
        long windowStart = now - 60_000L;
        Deque<Long> timestamps = rateBuckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() < windowStart) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequestsPerMinute) {
                throw new ResponseStatusException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Too many AI architect requests. Please wait a minute and try again.");
            }
            timestamps.addLast(now);
        }
    }
}
