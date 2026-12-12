# CloudWise v2 API contract (backend = Spring Boot on http://localhost:8080)

All JSON uses **snake_case**. Errors always look like:
`{ "status": 400, "error": "Bad Request", "message": "human text", "errors": { "field": "msg" } | null, "path": "/api/..", "timestamp": "..." }`

Auth header for protected calls: `Authorization: Bearer <token>`.

## Auth
- `POST /api/auth/register` `{name, email, password(min 8)}` → 201 `{token, token_type:"Bearer", id, name, email}`; 409 duplicate email; 400 validation
- `POST /api/auth/login` `{email, password}` → 200 same shape; 401 `{message:"Invalid email or password"}`
- `GET /api/auth/me` (auth) → `{id, name, email, created_at}`
- `DELETE /api/auth/me` (auth) `{password}` → 204 permanently deletes the user and their recommendation history; 400 `{message:"Incorrect password"}`

## Catalog
- `GET /api/providers` → `{ catalog_version, last_reviewed, disclaimer, providers: [Provider] }`
  Provider = `{ id, name, short_name, color, website, description, free_tier, regions_total, regions: {"India":n,"North America":n,"Europe":n,"Asia Pacific":n}, services: {compute, kubernetes, serverless, database, object_storage, cdn, ml, analytics, monitoring}, ratings: {web, mobile, ml, analytics, database, devtest, storage, scalability, reliability, ecosystem}, rates: {vcpu_hour, gb_ram_hour, storage_gb_month, egress_gb, free_egress_gb, managed_db_gb_month}, discounts: {"1-year": pct, "3-year": pct} }`
  Provider ids: aws, azure, gcp, oci, ibm, digitalocean, linode, alibaba
- `GET /api/meta/options` → `{ workloads:[..], traffic:[..], priorities:[..], regions:[..], commitments:[..] }`

Option values:
- workload: `Web Application`, `Mobile Application`, `Machine Learning`, `Data Analytics`, `Database`, `Development & Testing`, `Storage & Backup`
- traffic: `Low`, `Medium`, `High`, `Very High`
- priority: `Balanced`, `Lowest Cost`, `Performance`, `Scalability`, `Reliability`
- region: `Global`, `India`, `North America`, `Europe`, `Asia Pacific` (default Global)
- commitment: `On-demand`, `1-year`, `3-year` (default On-demand)

## Recommendations
`POST /api/recommendations` (public; if a valid Bearer token is sent, the run is saved to that user's history)

Request:
```json
{ "workload":"Machine Learning", "budget":500, "cpu":4, "ram":16, "storage":250,
  "traffic":"High", "priority":"Performance",
  "region":"India", "commitment":"1-year", "growth_rate_percent":5,
  "weights": { "budget":30, "workload":30, "scalability":15, "reliability":15, "priority":10 } }
```
region/commitment/growth_rate_percent/weights are optional. Weights are any non-negative numbers; server normalises to sum 100.

Response:
```json
{
  "request_id":"uuid", "generated_at":"ISO", "currency":"USD", "catalog_version":"2026.12",
  "disclaimer":"...", "input":{...normalised request...},
  "weights":{"budget":30,"workload":30,"scalability":15,"reliability":15,"priority":10},
  "summary":{"best_match":"gcp","cheapest":"digitalocean","highest_rated":"aws","within_budget_count":5,
             "headline":"Google Cloud is the best match ..."},
  "results":[{
    "rank":1, "id":"gcp", "provider":"Google Cloud", "short_name":"GCP", "color":"#4285F4",
    "service":"Vertex AI + Compute Engine (A2/G2)", "primary_services":["Vertex AI","Compute Engine","Cloud Storage"],
    "workload":"Machine Learning", "priority":"Performance",
    "score":87, "score_out_of":100,
    "score_breakdown":{"budget_compatibility":{"points":30,"maximum":30,"percentage":100.0}, "workload_fit":{...}, "scalability":{...}, "reliability":{...}, "priority_fit":{...}},
    "monthly_cost":412.5, "annual_cost":4950.0, "currency":"USD",
    "cost_breakdown":{"compute":..,"memory":..,"storage":..,"egress":..,"discount":-..},
    "cost_projection":[{"month":1,"cost":412.5}, ... 12 items],
    "within_budget":true, "budget_utilization_percent":82.5, "budget_remaining_or_overage":87.5, "savings_vs_highest_estimate":120.0,
    "capabilities":{"workload":5,"scalability":5,"reliability":4,"cost_efficiency":4,"ecosystem":5},
    "strengths":["..."], "tradeoffs":["..."], "reason":"...", "description":"...", "tradeoff":"first tradeoff string",
    "recommendation_status":"BEST_MATCH|STRONG_ALTERNATIVE|ALTERNATIVE",
    "region_available":true, "regions_in_area":3, "free_tier":"...", "website":"https://...", "demo":true
  }]
}
```
8 results, sorted by rank.

## Cost calculator
`POST /api/cost-estimate`
```json
{ "provider":"aws", "cpu":2, "ram":4, "instances":1, "hours_per_day":24, "storage":50,
  "database_storage":20, "outbound_gb":50, "commitment":"On-demand" }
```
→ `{ provider, provider_name, monthly_cost, annual_cost, currency:"USD", commitment,
     breakdown:{compute, memory, storage, database, outbound_traffic, discount}, demo:true, disclaimer }`
`provider` accepts id (aws) or display name (AWS / Microsoft Azure / Google Cloud ...).

## FinOps Lab (Multi-Cloud Split-Stack & Bill-Shock Simulator)
- `POST /api/finops/split-stack` `{ workload, cpu, ram, storage_gb, database_gb, egress_gb, region, commitment }` → computes the optimal 3-tier multi-cloud split-stack (Compute + Managed DB + Storage/Egress) with honest cross-cloud overhead, single-vendor comparison across all 8 clouds, and a multi-provider Terraform snippet.
- `POST /api/finops/bill-shock` `{ workload, cpu, ram, storage_gb, baseline_egress_gb, commitment, scenario: "viral_launch|egress_storm|black_friday|ai_burst|custom", compute_multiplier?, egress_multiplier?, storage_multiplier? }` → stress-tests all 8 clouds under traffic/egress spikes, returns Resilience Grades (`A+`–`F`), egress trap share, and a 6-point 1x–10x cost explosion curve.

## History (auth required)
- `GET /api/history` → `[ {id, created_at, workload, budget, cpu, ram, storage, traffic, priority, region, commitment, recommended_provider, recommended_provider_id, estimated_monthly_cost_usd, top_score, source:"form|ai"} ]` newest first
- `DELETE /api/history/{id}` → 204 (404 if not yours)
- `DELETE /api/history` → 204 clears all of the user's history
- `GET /api/history/stats` → `{ total_runs, avg_budget, avg_best_cost, favourite_provider, provider_counts:{name:n}, monthly_runs:[{month:"2026-12", runs:n}] }`

## AI Cloud Architect
- `GET /api/ai/status` → `{ gemini_enabled: bool, model: "gemini-2.5-flash" | null }`
- `POST /api/ai/architect` `{ "prompt": "10..2000 chars" }` (public, saved to history when authed) →
```json
{ "source":"gemini|rules",
  "requirements":{ workload, budget, cpu, ram, storage, traffic, priority, region, commitment },
  "assumptions":["Assumed 50k monthly users → High traffic", "..."],
  "recommendation": { ...same as POST /api/recommendations response... },
  "architecture": { "provider_id":"aws", "provider":"AWS",
     "components":[{"layer":"Compute","service":"Amazon EKS","purpose":"..."}, ...],
     "mermaid":"flowchart LR ..." },
  "narrative":"markdown text (2-4 short paragraphs)" }
```

## Exports
- `POST /api/export/terraform` body = recommendation request + `"provider":"aws"` → `text/plain` main.tf (attachment `cloudwise-<provider>-main.tf`). Supported: aws, azure, gcp, digitalocean, oci, linode, alibaba, ibm.
- `POST /api/export/report` body = recommendation request → `text/markdown` (attachment `cloudwise-report.md`)

## Health
- `GET /api/health` → `{status:"UP", application, version, ai_enabled}`
