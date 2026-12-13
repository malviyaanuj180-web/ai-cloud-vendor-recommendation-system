package com.cloudrecommendation.userdata;

import com.cloudrecommendation.userdata.UserDataService.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@Tag(name = "User Data", description = "Database-backed saved recommendations, AI chat history, and cost estimate records")
@SecurityRequirement(name = "bearerAuth")
public class UserDataController {

    private final UserDataService userDataService;

    public UserDataController(UserDataService userDataService) {
        this.userDataService = userDataService;
    }

    /* ---------------- Saved Recommendations ---------------- */

    @GetMapping("/api/saved")
    @Operation(summary = "List the authenticated user's saved recommendations from the database")
    public List<SavedRecommendationDto> listSaved(@AuthenticationPrincipal UserDetails principal) {
        return userDataService.listSaved(requireEmail(principal));
    }

    @PostMapping("/api/saved")
    @Operation(summary = "Save a cloud recommendation bookmark into the database")
    public ResponseEntity<SavedRecommendationDto> save(
            @AuthenticationPrincipal UserDetails principal,
            @RequestBody SaveRecommendationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(userDataService.saveRecommendation(requireEmail(principal), request));
    }

    @DeleteMapping("/api/saved/{id}")
    @Operation(summary = "Delete a saved recommendation from the database")
    public ResponseEntity<Void> deleteSaved(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable Long id) {
        userDataService.deleteSaved(requireEmail(principal), id);
        return ResponseEntity.noContent().build();
    }

    /* ---------------- AI Chat History ---------------- */

    @GetMapping("/api/ai/chat")
    @Operation(summary = "List the authenticated user's persisted AI Architect chat messages")
    public List<AiChatMessageDto> listChat(@AuthenticationPrincipal UserDetails principal) {
        return userDataService.listAiChat(requireEmail(principal));
    }

    @DeleteMapping("/api/ai/chat")
    @Operation(summary = "Clear the authenticated user's AI Architect chat history")
    public ResponseEntity<Void> clearChat(@AuthenticationPrincipal UserDetails principal) {
        userDataService.clearAiChat(requireEmail(principal));
        return ResponseEntity.noContent().build();
    }

    /* ---------------- Cost Estimates History ---------------- */

    @GetMapping("/api/cost-estimate/history")
    @Operation(summary = "List the authenticated user's saved cost estimator calculations")
    public List<CostEstimateHistoryDto> listCostEstimates(@AuthenticationPrincipal UserDetails principal) {
        return userDataService.listCostEstimates(requireEmail(principal));
    }

    private static String requireEmail(UserDetails principal) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return principal.getUsername();
    }
}
