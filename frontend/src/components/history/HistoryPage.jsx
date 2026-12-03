import { useCallback, useEffect, useState } from "react";
import { Play, Trash2, Sparkles, SlidersHorizontal, History as HistoryIcon, DollarSign, Award } from "lucide-react";
import {
  clearHistory,
  deleteHistory,
  getHistory,
  getHistoryStats,
} from "../../api/client.js";
import { formatDate, formatUSD } from "../../lib/format.js";
import {
  PageHeading,
  Stat,
  EmptyState,
  ErrorState,
  LoadingSkeleton,
} from "../ui/index.js";
import "./history.css";

export default function HistoryPage({ onRerun, onNavigate, onHistoryChanged, refreshKey }) {
  const [items, setItems] = useState([]);
  const [stats, setStats] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [deletingId, setDeletingId] = useState(null);
  const [confirmClear, setConfirmClear] = useState(false);
  const [clearing, setClearing] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [historyList, historyStats] = await Promise.all([
        getHistory(),
        getHistoryStats(),
      ]);
      setItems(Array.isArray(historyList) ? historyList : []);
      setStats(historyStats || null);
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadData();
  }, [loadData, refreshKey]);

  async function handleDelete(id) {
    setDeletingId(id);
    setError(null);
    try {
      await deleteHistory(id);
      setItems((prev) => prev.filter((item) => item.id !== id));
      const updatedStats = await getHistoryStats().catch(() => null);
      if (updatedStats) setStats(updatedStats);
      onHistoryChanged?.();
    } catch (err) {
      setError(err);
    } finally {
      setDeletingId(null);
    }
  }

  async function handleClearAll() {
    setClearing(true);
    setError(null);
    try {
      await clearHistory();
      setItems([]);
      setStats({
        total_runs: 0,
        avg_budget: 0,
        avg_best_cost: 0,
        favourite_provider: null,
        provider_counts: {},
        monthly_runs: [],
      });
      setConfirmClear(false);
      onHistoryChanged?.();
    } catch (err) {
      setError(err);
    } finally {
      setClearing(false);
    }
  }

  return (
    <>
      <PageHeading
        eyebrow="RUN ARCHIVE"
        title="Recommendation history"
        description="Revisit, re-run, or manage your past cloud recommendations and AI Architect sessions."
        action={
          items.length > 0 && !confirmClear ? (
            <button
              type="button"
              className="cw-button cw-outline cw-btn-danger"
              onClick={() => setConfirmClear(true)}
            >
              <Trash2 size={15} /> Clear all
            </button>
          ) : null
        }
      />

      {confirmClear && (
        <div className="cw-history-toolbar">
          <div className="cw-history-confirm">
            <span>Delete all {items.length} history entries? This cannot be undone.</span>
            <button
              type="button"
              className="cw-button cw-outline cw-btn-sm cw-btn-danger"
              onClick={handleClearAll}
              disabled={clearing}
            >
              {clearing ? "Clearing…" : "Confirm clear"}
            </button>
            <button
              type="button"
              className="cw-button cw-outline cw-btn-sm"
              onClick={() => setConfirmClear(false)}
              disabled={clearing}
            >
              Cancel
            </button>
          </div>
        </div>
      )}

      {stats && (
        <div className="cw-stats" style={{ marginBottom: 24 }}>
          <Stat
            icon={<HistoryIcon size={20} />}
            label="Total runs"
            value={stats.total_runs ?? 0}
            note="Saved to your account"
          />
          <Stat
            icon={<DollarSign size={20} />}
            label="Average budget"
            value={stats.total_runs > 0 ? `${formatUSD(stats.avg_budget)}/mo` : "—"}
            note="Across all runs"
          />
          <Stat
            icon={<DollarSign size={20} />}
            label="Avg top match cost"
            value={stats.total_runs > 0 ? `${formatUSD(stats.avg_best_cost)}/mo` : "—"}
            note="Best ranked provider"
          />
          <Stat
            icon={<Award size={20} />}
            label="Top provider"
            value={stats.favourite_provider || "—"}
            note="Most frequent #1 match"
          />
        </div>
      )}

      {loading && <LoadingSkeleton cards={3} label="Loading history…" height={90} />}

      {!loading && error && <ErrorState error={error} onRetry={loadData} />}

      {!loading && !error && items.length === 0 && (
        <EmptyState
          title="No history yet"
          description="Your recommendation runs and AI Architect analyses will automatically appear here while you are signed in."
          action={() => onNavigate("recommendations")}
          actionLabel="Generate recommendations →"
        />
      )}

      {!loading && items.length > 0 && (
        <section className="cw-panel cw-table-panel">
          <div className="cw-table-wrap">
            <table className="cw-table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Source</th>
                  <th>Workload &amp; Specs</th>
                  <th>Region / Plan</th>
                  <th>Budget</th>
                  <th>Top Recommendation</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {items.map((row) => (
                  <tr key={row.id}>
                    <td style={{ whiteSpace: "nowrap" }}>{formatDate(row.created_at)}</td>
                    <td>
                      <span
                        className={`cw-badge ${
                          row.source === "ai" ? "cw-badge-ai" : "cw-badge-info"
                        }`}
                      >
                        {row.source === "ai" ? (
                          <>
                            <Sparkles size={12} /> AI
                          </>
                        ) : (
                          <>
                            <SlidersHorizontal size={12} /> Form
                          </>
                        )}
                      </span>
                    </td>
                    <td>
                      <strong>{row.workload}</strong>
                      <div className="cw-history-specs">
                        {row.cpu} vCPU · {row.ram} GB RAM · {row.storage} GB · {row.traffic}
                      </div>
                    </td>
                    <td>
                      <div>{row.region || "Global"}</div>
                      <div className="cw-history-specs">
                        {row.commitment || "On-demand"} · {row.priority}
                      </div>
                    </td>
                    <td>{formatUSD(row.budget)}/mo</td>
                    <td>
                      <div className="cw-history-provider">
                        <strong>{row.recommended_provider || "—"}</strong>
                        <small>
                          {row.top_score != null ? `${row.top_score}/100` : ""}
                          {row.estimated_monthly_cost_usd != null
                            ? ` · ${formatUSD(row.estimated_monthly_cost_usd)}/mo`
                            : ""}
                        </small>
                      </div>
                    </td>
                    <td>
                      <div className="cw-history-actions">
                        <button
                          type="button"
                          className="cw-button cw-primary cw-btn-sm"
                          onClick={() => onRerun(row)}
                          title="Load these requirements and re-run"
                        >
                          <Play size={13} /> Re-run
                        </button>
                        <button
                          type="button"
                          className="cw-button cw-outline cw-btn-sm cw-btn-danger"
                          onClick={() => handleDelete(row.id)}
                          disabled={deletingId === row.id}
                          title="Delete history entry"
                          aria-label="Delete history entry"
                        >
                          <Trash2 size={13} />
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}
    </>
  );
}
