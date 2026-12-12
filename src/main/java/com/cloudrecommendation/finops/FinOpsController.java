package com.cloudrecommendation.finops;

import com.cloudrecommendation.finops.FinOpsDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/finops")
@Tag(name = "FinOps Lab", description = "Multi-Cloud Split-Stack Optimizer and Cloud Bill-Shock Stress Simulator")
public class FinOpsController {

    private final FinOpsLabService finOpsLabService;

    public FinOpsController(FinOpsLabService finOpsLabService) {
        this.finOpsLabService = finOpsLabService;
    }

    @PostMapping("/split-stack")
    @Operation(summary = "Compute the optimal multi-cloud hybrid stack (Compute + DB + Storage/Egress) vs single-vendor baselines")
    public SplitStackResponse splitStack(@Valid @RequestBody SplitStackRequest request) {
        return finOpsLabService.optimizeSplitStack(request);
    }

    @PostMapping("/bill-shock")
    @Operation(summary = "Stress-test all 8 cloud providers under viral traffic spikes and egress storms")
    public BillShockResponse billShock(@Valid @RequestBody BillShockRequest request) {
        return finOpsLabService.simulateBillShock(request);
    }
}
