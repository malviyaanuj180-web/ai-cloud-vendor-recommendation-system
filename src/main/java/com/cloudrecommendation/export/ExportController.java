package com.cloudrecommendation.export;

import com.cloudrecommendation.recommendation.RecommendationRequest;
import com.cloudrecommendation.recommendation.Weights;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/export")
@Tag(name = "Exports", description = "Downloadable Terraform templates and Markdown reports")
public class ExportController {

    public record TerraformExportRequest(
            @NotBlank(message = "Provider is required") String provider,
            @NotBlank(message = "Workload is required") String workload,
            @DecimalMin("1.0") @DecimalMax("10000000") double budget,
            @Min(1) @Max(256) int cpu,
            @Min(1) @Max(4096) int ram,
            @Min(1) @Max(1000000) int storage,
            @NotBlank String traffic,
            @NotBlank String priority,
            String region,
            String commitment,
            Double growthRatePercent,
            @Valid Weights weights) {

        RecommendationRequest toRecommendationRequest() {
            return new RecommendationRequest(workload, budget, cpu, ram, storage, traffic, priority,
                    region, commitment, growthRatePercent, weights);
        }
    }

    private final TerraformExportService terraform;
    private final MarkdownReportService reports;

    public ExportController(TerraformExportService terraform, MarkdownReportService reports) {
        this.terraform = terraform;
        this.reports = reports;
    }

    @PostMapping("/terraform")
    @Operation(summary = "Generate a starter Terraform main.tf for a chosen cloud provider")
    public ResponseEntity<String> exportTerraform(@Valid @RequestBody TerraformExportRequest request) {
        var generated = terraform.generate(request.provider(), request.toRecommendationRequest());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + generated.filename() + "\"")
                .contentType(MediaType.TEXT_PLAIN)
                .body(generated.content());
    }

    @PostMapping("/report")
    @Operation(summary = "Generate a Markdown recommendation report")
    public ResponseEntity<String> exportReport(@Valid @RequestBody RecommendationRequest request) {
        String markdown = reports.generate(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"cloudwise-report.md\"")
                .contentType(MediaType.parseMediaType("text/markdown; charset=UTF-8"))
                .body(markdown);
    }
}
