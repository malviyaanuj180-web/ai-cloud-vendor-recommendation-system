package com.cloudrecommendation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:cloudwise_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class ApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void publicCatalogHealthAndOptionsWork() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providers", hasSize(8)))
                .andExpect(jsonPath("$.catalog_version").isNotEmpty());

        mockMvc.perform(get("/api/meta/options"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workloads", hasSize(7)));

        mockMvc.perform(get("/api/meta/currencies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.base").value("USD"))
                .andExpect(jsonPath("$.currencies", hasSize(8)));
    }

    @Test
    void finOpsSplitStackAndBillShockEndpointsWork() throws Exception {
        mockMvc.perform(post("/api/finops/split-stack")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "workload": "Web Application",
                                  "cpu": 4,
                                  "ram": 16,
                                  "storage_gb": 300,
                                  "database_gb": 100,
                                  "egress_gb": 4000,
                                  "region": "Global",
                                  "commitment": "On-demand"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hybrid_monthly_cost", greaterThan(0.0)))
                .andExpect(jsonPath("$.layers", hasSize(3)))
                .andExpect(jsonPath("$.single_vendor_comparison", hasSize(8)))
                .andExpect(jsonPath("$.terraform_snippet", containsString("CloudWise Multi-Cloud Split-Stack")));

        mockMvc.perform(post("/api/finops/bill-shock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "workload": "Web Application",
                                  "cpu": 4,
                                  "ram": 16,
                                  "storage_gb": 250,
                                  "baseline_egress_gb": 1000,
                                  "commitment": "On-demand",
                                  "scenario": "viral_launch"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scenario").value("viral_launch"))
                .andExpect(jsonPath("$.providers", hasSize(8)))
                .andExpect(jsonPath("$.shock_curve", hasSize(6)))
                .andExpect(jsonPath("$.most_resilient_provider.resilience_grade").isNotEmpty())
                .andExpect(jsonPath("$.highest_shock_provider.bill_increase_usd", greaterThan(0.0)));
    }

    @Test
    void historyRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/history"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void endToEndAuthRecommendationsHistoryAiAndExports() throws Exception {
        // 1. Register user A
        MvcResult regA = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Alice Dev","email":"alice@example.com","password":"password123"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.token_type").value("Bearer"))
                .andReturn();
        String tokenA = mapper.readTree(regA.getResponse().getContentAsString()).get("token").asText();

        // 2. /api/auth/me returns profile
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice@example.com"));

        // 3. Run recommendation as user A -> persisted to A's history
        String recBody = """
                {
                  "workload":"Machine Learning",
                  "budget":500,
                  "cpu":4,
                  "ram":16,
                  "storage":250,
                  "traffic":"High",
                  "priority":"Performance",
                  "region":"India",
                  "commitment":"1-year"
                }
                """;
        mockMvc.perform(post("/api/recommendations")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(recBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results", hasSize(8)))
                .andExpect(jsonPath("$.summary.best_match").isNotEmpty());

        // 4. User A sees 1 history record and stats
        MvcResult histRes = mockMvc.perform(get("/api/history").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].source").value("form"))
                .andReturn();
        long historyId = mapper.readTree(histRes.getResponse().getContentAsString()).get(0).get("id").asLong();

        mockMvc.perform(get("/api/history/stats").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_runs").value(1));

        // 5. User B cannot see or delete User A's history
        MvcResult regB = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Bob Ops","email":"bob@example.com","password":"password123"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String tokenB = mapper.readTree(regB.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(get("/api/history").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(delete("/api/history/" + historyId).header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // 6. Cost estimate (authenticated -> saved into cost_estimates table)
        mockMvc.perform(post("/api/cost-estimate")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"provider":"AWS","cpu":2,"ram":4,"instances":2,"hours_per_day":24,"storage":100,"database_storage":50,"outbound_gb":200,"commitment":"1-year"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("aws"))
                .andExpect(jsonPath("$.breakdown.discount", lessThan(0.0)));

        mockMvc.perform(get("/api/cost-estimate/history").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].provider_id").value("aws"));

        // 6b. Saved recommendations (DB-backed) & cloud_providers pricing table
        MvcResult savedRes = mockMvc.perform(post("/api/saved")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"provider_id":"gcp","provider_name":"Google Cloud","service":"Vertex AI","workload":"Machine Learning","monthly_cost_usd":412.5,"score":87,"budget":500,"cpu":4,"ram":16,"storage":250,"traffic":"High","priority":"Performance","region":"India","commitment":"1-year"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.provider_id").value("gcp"))
                .andReturn();
        long savedId = mapper.readTree(savedRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/saved").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/api/providers/pricing-table"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(8)));

        // 7. AI Architect (authenticated -> persisted into ai_chat_messages table)
        mockMvc.perform(post("/api/ai/architect")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prompt":"E-commerce web app for 30,000 users in India with product images, budget $250/month"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("rules"))
                .andExpect(jsonPath("$.architecture.components", not(empty())))
                .andExpect(jsonPath("$.recommendation.results", hasSize(8)));

        mockMvc.perform(get("/api/ai/chat").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].role").value("user"))
                .andExpect(jsonPath("$[1].role").value("assistant"));

        // Ensure delete saved works cleanly
        mockMvc.perform(delete("/api/saved/" + savedId).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNoContent());

        // 8. Exports
        mockMvc.perform(post("/api/export/terraform")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"provider":"aws","workload":"Web Application","budget":300,"cpu":4,"ram":8,"storage":100,"traffic":"Medium","priority":"Balanced","region":"India"}
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("cloudwise-aws-main.tf")))
                .andExpect(content().string(containsString("aws_instance")));

        mockMvc.perform(post("/api/export/report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(recBody))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("# CloudWise Cloud Vendor Recommendation Report")));

        // 9. Validation errors use structured ApiError shape
        mockMvc.perform(post("/api/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"workload":"","budget":-5,"cpu":0,"ram":0,"storage":0,"traffic":"","priority":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors.budget").isNotEmpty());

        // 10. Delete account requires auth + valid password and removes user + history
        mockMvc.perform(delete("/api/auth/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"password":"password123"}
                                """))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/auth/me")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"password":"wrong-password"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Incorrect password"));

        mockMvc.perform(delete("/api/auth/me")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"password":"password123"}
                                """))
                .andExpect(status().isNoContent());

        // Deleted user can no longer log in or fetch profile
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"alice@example.com","password":"password123"}
                                """))
                .andExpect(status().isUnauthorized());
    }
}
