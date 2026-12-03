import { useCallback, useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Bookmark, Sparkles, History, DollarSign } from "lucide-react";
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
import { getHistoryStats } from "../../api/client.js";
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

  useEffect(() => {
    loadStats();
  }, [loadStats, statsRefreshKey]);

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
