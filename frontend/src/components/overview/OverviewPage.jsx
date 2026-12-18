import { useCallback, useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Bookmark, Sparkles, History, DollarSign, RefreshCw, Radio } from "lucide-react";
import {
  ResponsiveContainer,
  LineChart,
  Line,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
} from "recharts";
import {
  getHistoryStats,
  getProviderPricingTable,
  syncLivePricing,
  getCurrencies,
} from "../../api/client.js";
import { formatUSD } from "../../lib/format.js";
import {
  PageHeading,
  Stat,
  ActionCard,
  EmptyState,
  ErrorState,
  LoadingSkeleton,
} from "../ui/index.js";

export default function OverviewPage({ savedCount, onNavigate, statsRefreshKey }) {
  const { t } = useTranslation();
  const [stats, setStats] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [azurePricing, setAzurePricing] = useState(null);
  const [fxInfo, setFxInfo] = useState(null);
  const [syncingLive, setSyncingLive] = useState(false);
  const [syncNote, setSyncNote] = useState("");

  const loadStats = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await getHistoryStats();
      setStats(data);
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, []);

  const loadLiveFeeds = useCallback(async () => {
    try {
      const [rows, fx] = await Promise.all([
        getProviderPricingTable().catch(() => null),
        getCurrencies().catch(() => null),
      ]);
      if (Array.isArray(rows)) {
        const az = rows.find((r) => r.id === "azure");
        if (az) setAzurePricing(az);
      }
      if (fx) setFxInfo(fx);
    } catch {
      // keep UI clean if offline
    }
  }, []);

  const handleSyncLiveAzure = async () => {
    setSyncingLive(true);
    setSyncNote("");
    try {
      const res = await syncLivePricing();
      if (Array.isArray(res?.providers)) {
        const az = res.providers.find((r) => r.id === "azure");
        if (az) setAzurePricing(az);
      }
      setSyncNote(res?.message || "Live Azure retail rates synced.");
    } catch {
      setSyncNote("Live sync unavailable right now — using verified catalog.");
    } finally {
      setSyncingLive(false);
    }
  };

  useEffect(() => {
    loadStats();
    loadLiveFeeds();
  }, [loadStats, loadLiveFeeds, statsRefreshKey]);

  const totalRuns = stats?.total_runs ?? 0;
  const monthlyData = Array.isArray(stats?.monthly_runs) ? stats.monthly_runs : [];
  const providerData = stats?.provider_counts
    ? Object.entries(stats.provider_counts).map(([provider, runs]) => ({
        provider,
        runs,
      }))
    : [];

  return (
    <>
      <PageHeading
        eyebrow="YOUR CLOUD WORKSPACE"
        title="Overview"
        description="Track your real recommendation runs, average estimated costs, and top matched cloud providers."
        action={
          <button
            type="button"
            className="cw-button cw-primary"
            onClick={() => onNavigate("recommendations")}
          >
            ✧ Get recommendations
          </button>
        }
      />

      {/* SUMMARY CARDS */}
      <div className="cw-stats">
        <Stat
          icon="☁"
          label="Cloud providers"
          value="08"
          note="Platforms compared"
        />

        <Stat
          icon={<History size={20} />}
          label="Total runs"
          value={loading ? "…" : totalRuns}
          note={
            stats?.favourite_provider
              ? `Top match: ${stats.favourite_provider}`
              : "From your history"
          }
        />

        <Stat
          icon={<DollarSign size={20} />}
          label="Avg best cost"
          value={
            loading
              ? "…"
              : totalRuns > 0
                ? `${formatUSD(stats?.avg_best_cost)}/mo`
                : "—"
          }
          note={
            totalRuns > 0 && stats?.avg_budget != null
              ? `Avg budget: ${formatUSD(stats.avg_budget)}/mo`
              : "Run a recommendation to see"
          }
        />

        <Stat
          icon={<Bookmark size={20} />}
          label="Saved options"
          value={savedCount}
          note="Saved for your account"
        />
      </div>

      {/* LIVE EXTERNAL DATA FEEDS (AZURE RETAIL PRICES + LIVE 8-CURRENCY FX) */}
      <section
        className="cloud-insights"
        style={{
          marginTop: "16px",
          padding: "16px 20px",
          display: "flex",
          flexWrap: "wrap",
          alignItems: "center",
          justifyContent: "space-between",
          gap: "12px",
        }}
      >
        <div style={{ display: "flex", flexWrap: "wrap", alignItems: "center", gap: "18px" }}>
          <div style={{ display: "flex", alignItems: "center", gap: "8px" }}>
            <Radio size={17} style={{ color: "#16a34a" }} />
            <div>
              <div style={{ fontSize: "12px", fontWeight: 700, letterSpacing: "0.04em", opacity: 0.72 }}>
                LIVE MARKET DATA FEEDS
              </div>
              <div style={{ fontSize: "13.5px", fontWeight: 600 }}>
                Azure Retail VM:{" "}
                {azurePricing
                  ? `$${Number(azurePricing.vcpuHour ?? azurePricing.vcpu_hour ?? 0.0312).toFixed(4)}/vCPU·hr (${
                      (azurePricing.pricingSource || azurePricing.pricing_source) === "LIVE_AZURE_RETAIL_API"
                        ? "LIVE prices.azure.com"
                        : "Verified Catalog"
                    })`
                  : "Loading…"}
                {"  ·  "}
                FX:{" "}
                {fxInfo?.currencies
                  ? `1 USD = ₹${Number(
                      fxInfo.currencies.find((c) => c.code === "INR")?.rateFromUsd ??
                        fxInfo.currencies.find((c) => c.code === "INR")?.rate_from_usd ??
                        84.5
                    ).toFixed(2)} INR (${fxInfo.source === "live" ? "LIVE" : "Ref"})`
                  : "8 currencies ready"}
              </div>
              {syncNote && (
                <div style={{ fontSize: "12px", color: "#15803d", marginTop: "3px" }}>
                  {syncNote}
                </div>
              )}
            </div>
          </div>
        </div>

        <button
          type="button"
          className="cw-button cw-outline"
          onClick={handleSyncLiveAzure}
          disabled={syncingLive}
          style={{ display: "inline-flex", alignItems: "center", gap: "6px" }}
        >
          <RefreshCw size={15} className={syncingLive ? "cw-spin" : ""} />
          {syncingLive ? "Syncing Azure…" : "Sync Live Azure Prices"}
        </button>
      </section>

      {/* ANALYTICS FROM REAL HISTORY STATS */}
      <section className="cloud-insights">
        <div className="insights-heading">
          <div>
            <p className="cw-eyebrow">YOUR RECOMMENDATION ACTIVITY</p>
            <h2>{t("cloudInsights", "Cloud Insights")}</h2>
            <p>Live analytics computed from your recommendation and AI Architect history.</p>
          </div>
          {totalRuns > 0 && (
            <button
              type="button"
              className="cw-button cw-outline"
              onClick={() => onNavigate("history")}
            >
              View full history →
            </button>
          )}
        </div>

        {loading && <LoadingSkeleton cards={2} label="Loading workspace insights…" height={160} />}

        {!loading && error && <ErrorState error={error} onRetry={loadStats} />}

        {!loading && !error && totalRuns === 0 && (
          <EmptyState
            title="No recommendation runs yet"
            description="Run your first cloud recommendation or describe your app in the AI Architect to populate live activity charts and cost statistics."
            action={() => onNavigate("recommendations")}
            actionLabel="Run first recommendation →"
          />
        )}

        {!loading && !error && totalRuns > 0 && (
          <div className="charts-grid">
            {/* MONTHLY RUNS */}
            <article className="chart-card">
              <div className="chart-card-heading">
                <div>
                  <h3>Monthly Recommendation Runs</h3>
                  <p className="chart-description">Your recommendation &amp; AI Architect runs by month</p>
                </div>
                <span className="chart-icon">↗</span>
              </div>

              <div className="chart-container">
                <ResponsiveContainer width="100%" height="100%">
                  <LineChart data={monthlyData} margin={{ top: 10, right: 12, left: 0, bottom: 0 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" vertical={false} />
                    <XAxis
                      dataKey="month"
                      tick={{ fontSize: 12, fill: "#64748b" }}
                      axisLine={false}
                      tickLine={false}
                    />
                    <YAxis
                      allowDecimals={false}
                      tick={{ fontSize: 11, fill: "#64748b" }}
                      axisLine={false}
                      tickLine={false}
                      width={36}
                    />
                    <Tooltip
                      contentStyle={{
                        borderRadius: "10px",
                        border: "1px solid #e2e8f0",
                        boxShadow: "0 4px 14px rgba(15,23,42,0.08)",
                      }}
                      formatter={(value) => [`${value} run${Number(value) === 1 ? "" : "s"}`, "Runs"]}
                    />
                    <Line
                      type="monotone"
                      dataKey="runs"
                      name="Runs"
                      stroke="#315be8"
                      strokeWidth={3}
                      dot={{ r: 4, fill: "#315be8", strokeWidth: 2, stroke: "#ffffff" }}
                      activeDot={{ r: 6 }}
                    />
                  </LineChart>
                </ResponsiveContainer>
              </div>
            </article>

            {/* TOP MATCHED PROVIDERS */}
            <article className="chart-card">
              <div className="chart-card-heading">
                <div>
                  <h3>Top Matched Providers</h3>
                  <p className="chart-description">How often each provider ranked #1 in your runs</p>
                </div>
                <span className="chart-icon">⇄</span>
              </div>

              <div className="chart-container">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={providerData} margin={{ top: 10, right: 12, left: 0, bottom: 0 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" vertical={false} />
                    <XAxis
                      dataKey="provider"
                      tick={{ fontSize: 11, fill: "#64748b" }}
                      axisLine={false}
                      tickLine={false}
                      interval={0}
                    />
                    <YAxis
                      allowDecimals={false}
                      tick={{ fontSize: 11, fill: "#64748b" }}
                      axisLine={false}
                      tickLine={false}
                      width={36}
                    />
                    <Tooltip
                      contentStyle={{
                        borderRadius: "10px",
                        border: "1px solid #e2e8f0",
                        boxShadow: "0 4px 14px rgba(15,23,42,0.08)",
                      }}
                      formatter={(value) => [`${value} win${Number(value) === 1 ? "" : "s"}`, "Ranked #1"]}
                    />
                    <Bar dataKey="runs" name="Ranked #1" fill="#315be8" radius={[6, 6, 0, 0]} maxBarSize={56} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </article>
          </div>
        )}
      </section>

      {/* QUICK ACTIONS */}
      <div className="cw-action-grid">
        <ActionCard
          icon={<Sparkles size={20} />}
          title="Ask the AI Cloud Architect"
          description="Describe your app in plain English to get an architecture diagram, provider picks, and Terraform."
          action="Open AI Architect"
          onClick={() => onNavigate("ai-architect")}
        />

        <ActionCard
          icon="✧"
          title="Find the right cloud"
          description="Enter your workload requirements and adjust what-if weights to compare 8 cloud providers."
          action="Configure workload"
          onClick={() => onNavigate("recommendations")}
        />

        <ActionCard
          icon="$"
          title="Plan your cloud budget"
          description="Estimate monthly and annual infrastructure costs with 1-year or 3-year commitment discounts."
          action="Open cost estimator"
          onClick={() => onNavigate("cost")}
        />
      </div>
    </>
  );
}
