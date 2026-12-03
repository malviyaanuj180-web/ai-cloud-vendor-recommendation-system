package com.cloudrecommendation.ai;

import com.cloudrecommendation.ai.AiDtos.ArchitectureBlueprint;
import com.cloudrecommendation.ai.AiDtos.ComponentLayer;
import com.cloudrecommendation.catalog.Options;
import com.cloudrecommendation.catalog.ProviderProfile;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Produces a concrete, provider-specific reference architecture and a Mermaid flowchart
 * for the winning recommendation.
 */
@Component
public class ArchitectureBlueprintBuilder {

    public ArchitectureBlueprint build(ProviderProfile p, String workload) {
        String key = Options.workloadKey(workload);
        List<ComponentLayer> layers = new ArrayList<>();

        switch (key) {
            case "ml" -> {
                layers.add(new ComponentLayer("Ingestion & Edge", p.service("cdn"), "Serve inference APIs and static assets with low latency"));
                layers.add(new ComponentLayer("ML Platform", p.service("ml"), "Train, evaluate and host ML models with managed endpoints"));
                layers.add(new ComponentLayer("Compute", p.service("compute"), "Run preprocessing workers and API orchestration"));
                layers.add(new ComponentLayer("Data Lake", p.service("object_storage"), "Store training datasets, feature artifacts and model checkpoints"));
                layers.add(new ComponentLayer("Observability", p.service("monitoring"), "Track GPU/CPU utilisation, latency and drift alerts"));
            }
            case "analytics" -> {
                layers.add(new ComponentLayer("Data Lake", p.service("object_storage"), "Land raw event streams and batch exports durably"));
                layers.add(new ComponentLayer("Analytics Engine", p.service("analytics"), "Run SQL/BI queries and scheduled aggregations at scale"));
                layers.add(new ComponentLayer("ETL Compute", p.service("compute"), "Execute data transformations and connector jobs"));
                layers.add(new ComponentLayer("Operational DB", p.service("database"), "Serve curated summaries to dashboards and APIs"));
                layers.add(new ComponentLayer("Observability", p.service("monitoring"), "Monitor pipeline freshness, query cost and job failures"));
            }
            case "database" -> {
                layers.add(new ComponentLayer("Application Tier", p.service("compute"), "Host API and connection-pooling services in private subnets"));
                layers.add(new ComponentLayer("Primary Database", p.service("database"), "Managed HA database with automated backups and read replicas"));
                layers.add(new ComponentLayer("Backups & Snapshots", p.service("object_storage"), "Store point-in-time recovery archives off-instance"));
                layers.add(new ComponentLayer("Observability", p.service("monitoring"), "Track IOPS, slow queries, replication lag and storage growth"));
            }
            case "storage" -> {
                layers.add(new ComponentLayer("Edge Delivery", p.service("cdn"), "Cache frequently accessed files close to end users"));
                layers.add(new ComponentLayer("Object Storage", p.service("object_storage"), "Durable versioned buckets with lifecycle archival rules"));
                layers.add(new ComponentLayer("Automation", p.service("serverless"), "Run thumbnailing, virus scanning or backup verification on upload"));
                layers.add(new ComponentLayer("Observability", p.service("monitoring"), "Audit access logs, egress volume and replication health"));
            }
            case "mobile" -> {
                layers.add(new ComponentLayer("Edge & Media CDN", p.service("cdn"), "Accelerate API responses and user-uploaded media"));
                layers.add(new ComponentLayer("API Backend", p.service("serverless"), "Auto-scaling backend endpoints for iOS/Android clients"));
                layers.add(new ComponentLayer("Database", p.service("database"), "Managed relational/document store for user profiles and state"));
                layers.add(new ComponentLayer("Media Storage", p.service("object_storage"), "Store user uploads, avatars and attachments"));
                layers.add(new ComponentLayer("Observability", p.service("monitoring"), "Track API latency, error rates and push-notification workers"));
            }
            case "devtest" -> {
                layers.add(new ComponentLayer("Compute & Sandboxes", p.service("compute"), "Ephemeral environments for feature branches and QA"));
                layers.add(new ComponentLayer("Containers", p.service("kubernetes"), "Run preview deployments and integration test suites"));
                layers.add(new ComponentLayer("Test Database", p.service("database"), "Isolated staging database seeded from fixtures"));
                layers.add(new ComponentLayer("Observability", p.service("monitoring"), "Collect logs and metrics during load and regression runs"));
            }
            default -> {
                layers.add(new ComponentLayer("Edge & CDN", p.service("cdn"), "Terminate TLS, cache static assets and absorb traffic spikes"));
                layers.add(new ComponentLayer("Application Compute", p.service("compute"), "Run stateless web/API containers behind a load balancer"));
                layers.add(new ComponentLayer("Managed Database", p.service("database"), "Transactional data store with automated daily snapshots"));
                layers.add(new ComponentLayer("Object Storage", p.service("object_storage"), "Persist uploads, exports and static bundles"));
                layers.add(new ComponentLayer("Observability", p.service("monitoring"), "Centralised logs, uptime checks and cost anomaly alerts"));
            }
        }

        String mermaid = toMermaid(p.name(), layers);
        return new ArchitectureBlueprint(p.id(), p.name(), layers, mermaid);
    }

    private String toMermaid(String providerName, List<ComponentLayer> layers) {
        StringBuilder sb = new StringBuilder();
        sb.append("flowchart LR\n");
        sb.append("  Users[\"Users / Clients\"]\n");
        sb.append("  subgraph \"").append(escape(providerName)).append("\"\n");
        for (int i = 0; i < layers.size(); i++) {
            ComponentLayer l = layers.get(i);
            sb.append("    L").append(i).append("[\"").append(escape(l.layer()))
                    .append(": ").append(escape(l.service())).append("\"]\n");
        }
        sb.append("  end\n");
        if (!layers.isEmpty()) {
            sb.append("  Users --> L0\n");
            for (int i = 0; i < layers.size() - 1; i++) {
                sb.append("  L").append(i).append(" --> L").append(i + 1).append("\n");
            }
        }
        return sb.toString();
    }

    private static String escape(String text) {
        return text.replace("\"", "'");
    }
}
