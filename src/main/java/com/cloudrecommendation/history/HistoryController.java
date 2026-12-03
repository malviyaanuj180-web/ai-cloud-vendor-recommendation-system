package com.cloudrecommendation.history;

import com.cloudrecommendation.history.HistoryService.HistoryItem;
import com.cloudrecommendation.history.HistoryService.HistoryStats;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/history")
@Tag(name = "History", description = "Per-user recommendation history and analytics")
@SecurityRequirement(name = "bearerAuth")
public class HistoryController {

    private final HistoryService history;

    public HistoryController(HistoryService history) {
        this.history = history;
    }

    @GetMapping
    @Operation(summary = "List the signed-in user's recommendation runs (newest first)")
    public List<HistoryItem> list(@AuthenticationPrincipal UserDetails principal) {
        return history.list(principal.getUsername());
    }

    @GetMapping("/stats")
    @Operation(summary = "Aggregate statistics across the signed-in user's recommendation runs")
    public HistoryStats stats(@AuthenticationPrincipal UserDetails principal) {
        return history.stats(principal.getUsername());
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete one of the signed-in user's history items")
    public ResponseEntity<Void> delete(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails principal) {
        history.delete(principal.getUsername(), id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    @Operation(summary = "Clear all history items for the signed-in user")
    public ResponseEntity<Void> clear(@AuthenticationPrincipal UserDetails principal) {
        history.clear(principal.getUsername());
        return ResponseEntity.noContent().build();
    }
}
