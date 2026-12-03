# CloudWise — AI Cloud Vendor Recommendation System

[![CI](https://github.com/malviyaanuj180-web/ai-cloud-vendor-recommendation-system/actions/workflows/ci.yml/badge.svg)](https://github.com/malviyaanuj180-web/ai-cloud-vendor-recommendation-system/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5.6-6DB33F?logo=springboot&logoColor=white)
![React 19](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black)
![License: MIT](https://img.shields.io/badge/License-MIT-blue)

**CloudWise** is a full-stack decision-support platform that helps engineers, startups, and students choose the right cloud provider across **8 major platforms** (AWS, Microsoft Azure, Google Cloud, Oracle Cloud, IBM Cloud, DigitalOcean, Akamai Cloud, and Alibaba Cloud).

Describe your application in plain English—or enter exact workload requirements—to get an **explainable multi-criteria ranking**, **interactive what-if scoring**, **12-month cost projections**, **reference architecture blueprints**, and **downloadable Terraform starter templates**.

---

## Key Features

- **AI Cloud Architect (Gemini + Rule-Based Fallback):** Describe your project in plain English (e.g. *"Food delivery app for 50,000 users in India with image uploads, budget $300/month"*). CloudWise extracts workload sizing, explains assumptions, recommends the best provider, and generates a layered architecture blueprint with Mermaid diagram source. Works with **Google Gemini** when `GEMINI_API_KEY` is set and falls back seamlessly to a deterministic rule-based parser when offline.
- **Explainable Multi-Criteria Pricing & Scoring Engine:** Powered by a versioned provider catalogue (`providers.json`) with differentiated per-provider vCPU, RAM, storage, egress, free-tier allowances, regional footprints, and 1-year / 3-year commitment discounts.
- **What-If Simulator & Visual Analytics:** Adjust the 5 scoring weights (Budget, Workload Fit, Scalability, Reliability, Priority) with live sliders and inspect:
  - Capability **Radar Chart** (top 3 providers)
  - Stacked **Cost Breakdown Chart** (compute, memory, storage, egress, platform, commitment discount)
  - **12-Month Growth Projection** line chart against your monthly budget
- **One-Click Exports & Shareable Links:**
  - Download runnable starter **Terraform (`main.tf`)** templates tailored to all 8 providers
  - Export **Markdown reports** (`.md`) or **Print / Save as PDF**
  - Generate **shareable URLs** that pre-populate and run any workload scenario
- **Real End-to-End JWT Authentication & Per-User History:** Register/login with BCrypt + JWT, inspect per-user analytics and run history, re-run past scenarios, and save favourites.
- **Zero-Setup Local Dev & Full-Stack Docker:** Runs out of the box with an in-memory H2 database (`dev` profile) and a seeded demo user (`demo@cloudwise.dev` / `demo12345`), or spins up MySQL 8 + API + Nginx UI via `docker compose up`.

---

## System Architecture

```mermaid
flowchart LR
  User["Browser (React 19 + Vite + Recharts)"]
  API["Spring Boot 3.5 REST API (Java 21)"]
  Auth["JWT Security Filter & AuthService"]
  Engine["RecommendationEngine & PricingCalculator"]
  Catalog["Versioned providers.json Catalog"]
  AI["AI Cloud Architect (Gemini API / Rule Fallback)"]
  Export["Terraform & Markdown Exporters"]
  DB[("H2 (dev) / MySQL 8 (prod)")]

  User -->|"HTTPS + Bearer JWT"| API
  API --> Auth --> DB
  API --> Engine --> Catalog
  API --> AI --> Engine
  API --> Export --> Engine
  API -->|"Per-user history"| DB
```

---

## Quick Start (Zero-Setup Local Dev)

### 1. Start the Backend (Java 21, no MySQL needed in `dev`)

```bash
./mvnw spring-boot:run
```
*(On Windows PowerShell: `.\mvnw.cmd spring-boot:run`)*

The API starts on `http://localhost:8080` using the default `dev` profile (H2 in-memory DB).
- **Swagger UI:** `http://localhost:8080/swagger-ui/index.html`
- **Demo account:** `demo@cloudwise.dev` / `demo12345`

### 2. Start the Frontend (Node 20+)

```bash
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`.

### Option B: Run the Full Stack with Docker (MySQL 8 + Backend + Frontend)

```bash
docker compose up --build
```

- Frontend: `http://localhost:3000`
- Backend API: `http://localhost:8080`

---

## API Overview

Full request/response contracts are documented in [docs/API.md](docs/API.md) and interactively via Swagger UI.

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/api/health` | Public | Service status & AI mode |
| `GET` | `/api/providers` | Public | Versioned catalogue of all 8 providers |
| `GET` | `/api/meta/options` | Public | Valid workloads, traffic, priorities, regions, commitments |
| `POST` | `/api/auth/register` | Public | Create account & receive JWT |
| `POST` | `/api/auth/login` | Public | Sign in & receive JWT |
| `GET` | `/api/auth/me` | JWT | Current user profile |
| `POST` | `/api/recommendations` | Optional JWT | Rank all 8 providers (saved to history if signed in) |
| `POST` | `/api/cost-estimate` | Public | Detailed single-provider monthly/annual cost breakdown |
| `GET` | `/api/ai/status` | Public | Check whether Gemini AI or rule-based mode is active |
| `POST` | `/api/ai/architect` | Optional JWT | Plain-English sizing, recommendation & architecture blueprint |
| `POST` | `/api/export/terraform` | Public | Download starter `main.tf` for any of the 8 providers |
| `POST` | `/api/export/report` | Public | Download Markdown executive report |
| `GET` | `/api/history` | JWT | Signed-in user's recommendation history |
| `GET` | `/api/history/stats` | JWT | Aggregate analytics for the overview dashboard |
| `DELETE` | `/api/history/{id}` | JWT | Delete a single history record (owner-scoped) |

---

## Testing & Quality

```bash
# Backend unit + MockMvc integration tests + JaCoCo coverage report
./mvnw verify

# Frontend lint, Vitest unit tests, and production bundle
cd frontend
npm run lint
npm test
npm run build
```

---

## Production Deployment

See [.env.example](.env.example) and [frontend/.env.example](frontend/.env.example) for all environment variables:

- **Backend (Render / Railway / Docker):** Set `SPRING_PROFILES_ACTIVE=prod`, MySQL connection vars (`MYSQLHOST`, `MYSQLPORT`, `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`), a 32+ byte base64 `APP_JWT_SECRET`, `APP_CORS_ORIGINS` (e.g. `https://your-app.vercel.app`), and optionally `GEMINI_API_KEY`.
- **Frontend (Vercel / Netlify / Nginx):** Set `VITE_API_URL` to your deployed backend URL.

---

## Pricing Disclaimer

All rates and provider capability ratings in `src/main/resources/catalog/providers.json` are simplified, illustrative USD reference estimates for educational and comparative analysis. They are not live provider quotations or official benchmarks. Always verify current regional pricing, quotas, and service availability with each cloud provider before deploying to production.
