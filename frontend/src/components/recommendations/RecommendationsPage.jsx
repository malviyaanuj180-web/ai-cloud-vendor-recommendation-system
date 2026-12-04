import { useEffect, useRef, useState } from "react";
import {
  Bookmark,
  ChevronDown,
  ChevronUp,
  Download,
  FileText,
  Globe,
  Printer,
  RotateCcw,
  Share2,
  SlidersHorizontal,
  Check,
} from "lucide-react";
import {
  ResponsiveContainer,
  RadarChart,
  PolarGrid,
  PolarAngleAxis,
  PolarRadiusAxis,
  Radar,
  BarChart,
  Bar,
  LineChart,
  Line,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  Legend,
  ReferenceLine,
} from "recharts";
import {
  downloadText,
  exportReport,
  exportTerraform,
} from "../../api/client.js";
import {
  BREAKDOWN_LABELS,
  DEFAULT_OPTIONS,
  DEFAULT_WEIGHTS,
  WEIGHT_LABELS,
  buildRecommendationRequest,
} from "../../lib/options.js";
import {
  CHART_COLORS,
  convertFromUsd,
  formatConverted,
  formatUSD,
  getActiveCurrency,
  getCurrencyInfo,
} from "../../lib/format.js";
import { buildShareUrl } from "../../utils/shareLink.js";
import {
  PageHeading,
  SectionHeading,
  Field,
  ErrorState,
  LoadingSkeleton,
} from "../ui/index.js";
import "./recommendations.css";

const CAPABILITY_AXES = [
  { key: "workload", label: "Workload" },
  { key: "scalability", label: "Scalability" },
  { key: "reliability", label: "Reliability" },
  { key: "cost_efficiency", label: "Cost Efficiency" },
  { key: "ecosystem", label: "Ecosystem" },
];

function ScoreBreakdownBars({ breakdown }) {
  if (!breakdown || typeof breakdown !== "object") return null;
  const entries = Object.entries(breakdown);
  if (entries.length === 0) return null;

  return (
    <div className="cw-score-bars">
      {entries.map(([key, item]) => {
        const pct = Math.max(0, Math.min(100, Number(item?.percentage) || 0));
        const label = BREAKDOWN_LABELS[key] || key;
        return (
          <div className="cw-score-bar-row" key={key}>
            <span>{label}</span>
            <div className="cw-score-bar-track">
              <div className="cw-score-bar-fill" style={{ width: `${pct}%` }} />
            </div>
            <span className="cw-score-bar-val">
              {item?.points ?? 0}/{item?.maximum ?? 0}
            </span>
          </div>
        );
      })}
    </div>
  );
}

export default function RecommendationsPage({
  form,
  onFormChange,
  weights,
  onWeightsChange,
  options = DEFAULT_OPTIONS,
  response,
  loading,
  error,
  onRun,
  onSaveToggle,
  isSaved,
  onSetup,
  onToast,
}) {
  const [weightsOpen, setWeightsOpen] = useState(false);
  const [showAllResults, setShowAllResults] = useState(false);
  const [exportingKey, setExportingKey] = useState("");
  const [copiedShare, setCopiedShare] = useState(false);

  // Debounced what-if re-run when weights change after first run
  const hasRun = Boolean(response?.results?.length);
  const debounceRef = useRef(null);
  const lastWeightsJson = useRef(JSON.stringify(weights));

  useEffect(() => {
    const serialized = JSON.stringify(weights);
    if (serialized === lastWeightsJson.current) return;
    lastWeightsJson.current = serialized;

    if (!hasRun) return;

    clearTimeout(debounceRef.current);
    debounceRef.current = setTimeout(() => {
      onRun(form, weights, { silent: false });
    }, 400);

    return () => clearTimeout(debounceRef.current);
  }, [weights, hasRun, form, onRun]);

  const results = response?.results || [];
  const summary = response?.summary || null;
  const best = results[0] || null;
  const alternatives = results.slice(1);
  const topThree = results.slice(0, 3);
  const budgetValue = Number(response?.input?.budget ?? form.budget) || 0;

  const activeCurrency = getActiveCurrency();
  const currencyInfo = getCurrencyInfo(activeCurrency);
  const budgetLineValue = convertFromUsd(budgetValue);

  // Build RadarChart data for top 3 capabilities
  const radarData = CAPABILITY_AXES.map((axis) => {
    const row = { metric: axis.label };
    topThree.forEach((item) => {
      row[item.short_name || item.provider] = Number(item.capabilities?.[axis.key]) || 0;
    });
    return row;
  });

  // Build stacked BarChart data for cost_breakdown (converted to active display currency)
  const costBreakdownData = results.map((item) => ({
    provider: item.short_name || item.provider,
    Compute: convertFromUsd(Math.max(0, Number(item.cost_breakdown?.compute) || 0)),
    Memory: convertFromUsd(Math.max(0, Number(item.cost_breakdown?.memory) || 0)),
    Storage: convertFromUsd(Math.max(0, Number(item.cost_breakdown?.storage) || 0)),
    Egress: convertFromUsd(Math.max(0, Number(item.cost_breakdown?.egress) || 0)),
  }));

  // Build 12-month LineChart projection data for top 3 (converted to active display currency)
  const projectionData = Array.from({ length: 12 }, (_, idx) => {
    const month = idx + 1;
    const row = { month: `M${month}` };
    topThree.forEach((item) => {
      const point = item.cost_projection?.find((p) => p.month === month) || item.cost_projection?.[idx];
      if (point) {
        row[item.short_name || item.provider] = convertFromUsd(Number(point.cost) || 0);
      }
    });
    return row;
  });

  async function handleDownloadTerraform(item) {
    const providerId = item.id || "aws";
    setExportingKey(`tf-${providerId}`);
    try {
      const payload = buildRecommendationRequest(form, weights);
      const tf = await exportTerraform(payload, providerId);
      downloadText(`cloudwise-${providerId}-main.tf`, tf, "text/plain");
      onToast?.(`Downloaded cloudwise-${providerId}-main.tf`);
    } catch (err) {
      onToast?.(err?.message || "Failed to export Terraform.");
    } finally {
      setExportingKey("");
    }
  }

  async function handleDownloadReport() {
    setExportingKey("report");
    try {
      const payload = buildRecommendationRequest(form, weights);
      const md = await exportReport(payload);
      downloadText("cloudwise-report.md", md, "text/markdown");
      onToast?.("Downloaded cloudwise-report.md");
    } catch (err) {
      onToast?.(err?.message || "Failed to export report.");
    } finally {
      setExportingKey("");
    }
  }

  async function handleCopyShareLink() {
    const payload = buildRecommendationRequest(form, weights);
    const url = buildShareUrl(payload);
    try {
      await navigator.clipboard.writeText(url);
      setCopiedShare(true);
      onToast?.("Share link copied to clipboard");
      setTimeout(() => setCopiedShare(false), 2200);
    } catch {
      onToast?.("Could not copy link automatically");
    }
  }

  function handleSubmit(event) {
    event.preventDefault();
    onRun(form, weights);
  }

  return (
    <>
      <PageHeading
        eyebrow="SMART CLOUD PLANNING"
        title="Cloud recommendations"
        description="Configure your workload, region, commitment term, and scoring weights to compare 8 cloud platforms."
        action={
          hasRun ? (
            <div className="cw-rec-page-actions">
              <button
                type="button"
                className="cw-button cw-outline cw-btn-sm"
                onClick={handleDownloadReport}
                disabled={exportingKey === "report"}
              >
                <FileText size={14} />
                {exportingKey === "report" ? "Exporting…" : "Download report (.md)"}
              </button>
              <button
                type="button"
                className="cw-button cw-outline cw-btn-sm"
                onClick={() => window.print()}
              >
                <Printer size={14} /> Print / Save as PDF
              </button>
              <button
                type="button"
                className="cw-button cw-outline cw-btn-sm"
                onClick={handleCopyShareLink}
              >
                {copiedShare ? <Check size={14} /> : <Share2 size={14} />}
                {copiedShare ? "Link copied" : "Copy share link"}
              </button>
            </div>
          ) : null
        }
      />

      <div className="cw-two-column cw-no-print">
        <form className="cw-panel cw-form" onSubmit={handleSubmit}>
          <SectionHeading
            title="Workload requirements"
            description="Configure your infrastructure needs, region, and pricing commitment."
          />

          <div className="cw-form-grid">
            <Field label="Workload type">
              <select name="workload" value={form.workload} onChange={onFormChange}>
                {(options.workloads || DEFAULT_OPTIONS.workloads).map((option) => (
                  <option key={option} value={option}>
                    {option}
                  </option>
                ))}
              </select>
            </Field>

            <Field label="Monthly budget (USD)">
              <input
                name="budget"
                type="number"
                min="1"
                required
                value={form.budget}
                onChange={onFormChange}
              />
            </Field>

            <Field label="CPU cores">
              <input
                name="cpu"
                type="number"
                min="1"
                max="256"
                required
                value={form.cpu}
                onChange={onFormChange}
              />
            </Field>

            <Field label="RAM (GB)">
              <input
                name="ram"
                type="number"
                min="1"
                required
                value={form.ram}
                onChange={onFormChange}
              />
            </Field>

            <Field label="Storage (GB)">
              <input
                name="storage"
                type="number"
                min="1"
                required
                value={form.storage}
                onChange={onFormChange}
              />
            </Field>

            <Field label="Expected traffic">
              <select name="traffic" value={form.traffic} onChange={onFormChange}>
                {(options.traffic || DEFAULT_OPTIONS.traffic).map((option) => (
                  <option key={option} value={option}>
                    {option}
                  </option>
                ))}
              </select>
            </Field>

            <Field label="Primary priority">
              <select name="priority" value={form.priority} onChange={onFormChange}>
                {(options.priorities || DEFAULT_OPTIONS.priorities).map((option) => (
                  <option key={option} value={option}>
                    {option}
                  </option>
                ))}
              </select>
            </Field>

            <Field label="Target region">
              <select name="region" value={form.region} onChange={onFormChange}>
                {(options.regions || DEFAULT_OPTIONS.regions).map((option) => (
                  <option key={option} value={option}>
                    {option}
                  </option>
                ))}
              </select>
            </Field>

            <Field label="Commitment term">
              <select name="commitment" value={form.commitment} onChange={onFormChange}>
                {(options.commitments || DEFAULT_OPTIONS.commitments).map((option) => (
                  <option key={option} value={option}>
                    {option}
                  </option>
                ))}
              </select>
            </Field>
          </div>

          {/* Collapsible What-if scoring weights */}
          <div className="cw-weights-box">
            <button
              type="button"
              className="cw-weights-toggle"
              onClick={() => setWeightsOpen((prev) => !prev)}
              aria-expanded={weightsOpen}
            >
              <span className="cw-weights-toggle-left">
                <SlidersHorizontal size={15} />
                What-if: scoring weights
                {hasRun && (
                  <span className="cw-badge cw-badge-info" style={{ fontWeight: 600 }}>
                    Live re-ranking
                  </span>
                )}
              </span>
              {weightsOpen ? <ChevronUp size={16} /> : <ChevronDown size={16} />}
            </button>

            {weightsOpen && (
              <div className="cw-weights-body">
                <div className="cw-weights-grid">
                  {Object.keys(DEFAULT_WEIGHTS).map((key) => (
                    <label className="cw-weight-slider" key={key}>
                      <span className="cw-weight-slider-head">
                        <span>{WEIGHT_LABELS[key]}</span>
                        <strong>{weights[key]}</strong>
                      </span>
                      <input
                        type="range"
                        min="0"
                        max="100"
                        value={weights[key]}
                        onChange={(e) =>
                          onWeightsChange({
                            ...weights,
                            [key]: Number(e.target.value),
                          })
                        }
                      />
                    </label>
                  ))}
                </div>

                <div className="cw-weights-footer">
                  <span className="cw-muted" style={{ fontSize: 12 }}>
                    Weights are automatically normalized to 100% by the scoring engine.
                  </span>
                  <button
                    type="button"
                    className="cw-button cw-outline cw-btn-sm"
                    onClick={() => onWeightsChange({ ...DEFAULT_WEIGHTS })}
                  >
                    <RotateCcw size={13} /> Reset defaults
                  </button>
                </div>
              </div>
            )}
          </div>

          {error && <ErrorState error={error} onRetry={() => onRun(form, weights)} compact />}

          <button
            type="submit"
            className="cw-button cw-primary cw-full"
            disabled={loading}
            style={{ marginTop: 16 }}
          >
            {loading ? "Analyzing 8 cloud providers…" : "Generate recommendations →"}
          </button>
        </form>
      </div>

      {loading && !hasRun && (
        <LoadingSkeleton cards={3} label="Generating cloud recommendations…" height={140} />
      )}

      {hasRun && best && (
        <section className="cw-results-section">
          <div className="cw-results-heading">
            <div>
              <h2>Recommendation results</h2>
              <p>
                {response.input?.workload || form.workload} · {response.input?.region || form.region} ·{" "}
                {response.input?.commitment || form.commitment}
              </p>
            </div>
            <span className="cw-results-count">
              {results.length} providers ranked
              {response.catalog_version ? ` · Catalog v${response.catalog_version}` : ""}
            </span>
          </div>

          {/* Summary headline banner */}
          {summary && (
            <div className="cw-summary-banner">
              <p className="cw-summary-headline">{summary.headline}</p>
              <div className="cw-summary-pills">
                <span className="cw-badge cw-badge-success">
                  Best match: {best.provider} ({best.score}/100)
                </span>
                {summary.cheapest && (
                  <span className="cw-badge cw-badge-info">
                    Cheapest: {results.find((r) => r.id === summary.cheapest)?.provider || summary.cheapest}
                  </span>
                )}
                {summary.highest_rated && (
                  <span className="cw-badge cw-badge-info">
                    Highest rated: {results.find((r) => r.id === summary.highest_rated)?.provider || summary.highest_rated}
                  </span>
                )}
                <span className="cw-badge cw-badge-warning">
                  {summary.within_budget_count ?? 0} of {results.length} within {formatUSD(budgetValue)}/mo budget
                </span>
              </div>
            </div>
          )}

          {/* FEATURED #1 RESULT */}
          <article className="cw-featured-result">
            <div className="cw-featured-left">
              <span className="cw-eyebrow">BEST CLOUD MATCH · RANK #1</span>

              <h2 className="cw-recommended-cloud-name">{best.provider}</h2>
              <p className="cw-recommended-service">{best.service}</p>

              <div className="cw-card-badges">
                <span
                  className={`cw-badge ${
                    best.within_budget ? "cw-badge-success" : "cw-badge-warning"
                  }`}
                >
                  {best.within_budget
                    ? `Within budget (${Math.round(best.budget_utilization_percent || 0)}% used)`
                    : `Over budget by ${formatUSD(Math.abs(best.budget_remaining_or_overage || 0))}`}
                </span>
                <span
                  className={`cw-badge ${
                    best.region_available ? "cw-badge-info" : "cw-badge-warning"
                  }`}
                >
                  <Globe size={12} />
                  {best.region_available
                    ? `${best.regions_in_area || 1}+ regions in ${response.input?.region || form.region}`
                    : "Limited regional presence"}
                </span>
              </div>

              <div className="cw-match-section">
                <div
                  className="cw-match-circle"
                  style={{ "--score": `${Math.max(0, Math.min(100, Number(best.score) || 0))}%` }}
                  role="progressbar"
                  aria-label="Workload match"
                  aria-valuemin={0}
                  aria-valuemax={100}
                  aria-valuenow={Number(best.score) || 0}
                >
                  <div className="cw-match-circle-inner">
                    <strong>{best.score}%</strong>
                    <span>Match</span>
                  </div>
                </div>
                <p className="cw-match-caption">Overall weighted score</p>
              </div>

              <div className="cw-featured-actions">
                <div className="cw-direct-cost">
                  <span>Estimated monthly cost</span>
                  <strong>{formatUSD(best.monthly_cost)}</strong>
                  <small>{formatUSD(best.annual_cost)} / year</small>
                  {best.savings_vs_highest_estimate > 0 && (
                    <small style={{ color: "#067647" }}>
                      Saves {formatUSD(best.savings_vs_highest_estimate)}/mo vs highest
                    </small>
                  )}
                </div>

                <button
                  type="button"
                  className="cw-button cw-primary"
                  onClick={() => onSetup(best.provider)}
                >
                  View setup steps →
                </button>

                <button
                  type="button"
                  className="cw-button cw-outline"
                  onClick={() => handleDownloadTerraform(best)}
                  disabled={exportingKey === `tf-${best.id}`}
                >
                  <Download size={15} />
                  {exportingKey === `tf-${best.id}` ? "Exporting…" : "Download Terraform"}
                </button>

                <button
                  type="button"
                  className={`cw-button cw-outline cw-save-icon ${isSaved(best) ? "is-saved" : ""}`}
                  onClick={() => onSaveToggle(best)}
                  title={isSaved(best) ? "Remove from saved" : "Save recommendation"}
                  aria-label="Save recommendation"
                >
                  <Bookmark size={20} />
                </button>
              </div>
            </div>

            <div className="cw-featured-right">
              <div className="cw-workload-details">
                <h3>Score breakdown</h3>
                <ScoreBreakdownBars breakdown={best.score_breakdown} />
              </div>

              <div className="cw-why-fits">
                <h3>Why it fits</h3>
                <p>{best.reason || best.description}</p>

                <div className="cw-pros-cons">
                  {Array.isArray(best.strengths) && best.strengths.length > 0 && (
                    <div>
                      <h4>Strengths</h4>
                      <ul>
                        {best.strengths.map((s, idx) => (
                          <li key={idx}>{s}</li>
                        ))}
                      </ul>
                    </div>
                  )}

                  {Array.isArray(best.tradeoffs) && best.tradeoffs.length > 0 && (
                    <div>
                      <h4>Trade-offs</h4>
                      <ul>
                        {best.tradeoffs.map((tItem, idx) => (
                          <li key={idx}>{tItem}</li>
                        ))}
                      </ul>
                    </div>
                  )}
                </div>
              </div>
            </div>
          </article>

          {/* VISUAL COMPARISON CHARTS */}
          <div className="cw-rec-charts-grid">
            {/* 1. RadarChart: Top 3 capabilities */}
            <article className="cw-rec-chart-card">
              <h3>Capability comparison (Top 3)</h3>
              <p className="cw-rec-chart-sub">Ratings out of 5 across key cloud dimensions</p>
              <div className="cw-rec-chart-box">
                <ResponsiveContainer width="100%" height="100%">
                  <RadarChart data={radarData}>
                    <PolarGrid stroke="#cbd5e1" />
                    <PolarAngleAxis dataKey="metric" tick={{ fontSize: 11, fill: "#64748b" }} />
                    <PolarRadiusAxis domain={[0, 5]} tick={{ fontSize: 10 }} />
                    {topThree.map((item, idx) => {
                      const key = item.short_name || item.provider;
                      const color = item.color || CHART_COLORS[idx % CHART_COLORS.length];
                      return (
                        <Radar
                          key={key}
                          name={item.provider}
                          dataKey={key}
                          stroke={color}
                          fill={color}
                          fillOpacity={0.18}
                        />
                      );
                    })}
                    <Legend wrapperStyle={{ fontSize: 12 }} />
                    <Tooltip />
                  </RadarChart>
                </ResponsiveContainer>
              </div>
            </article>

            {/* 2. Stacked BarChart: Cost breakdown per provider */}
            <article className="cw-rec-chart-card">
              <h3>Monthly cost breakdown</h3>
              <p className="cw-rec-chart-sub">Compute, memory, storage &amp; egress ({activeCurrency}/mo)</p>
              <div className="cw-rec-chart-box">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={costBreakdownData} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" vertical={false} />
                    <XAxis dataKey="provider" tick={{ fontSize: 11, fill: "#64748b" }} />
                    <YAxis tickFormatter={(v) => `${currencyInfo.symbol}${v}`} tick={{ fontSize: 11, fill: "#64748b" }} width={58} />
                    <Tooltip formatter={(value) => formatConverted(value)} />
                    <Legend wrapperStyle={{ fontSize: 12 }} />
                    <Bar dataKey="Compute" stackId="a" fill="#315be8" />
                    <Bar dataKey="Memory" stackId="a" fill="#8b5cf6" />
                    <Bar dataKey="Storage" stackId="a" fill="#10b981" />
                    <Bar dataKey="Egress" stackId="a" fill="#f59e0b" radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </article>

            {/* 3. LineChart: 12-month cost projection with budget reference line */}
            <article className="cw-rec-chart-card">
              <h3>12-month cost projection (Top 3)</h3>
              <p className="cw-rec-chart-sub">
                Projected monthly spend with {formatUSD(budgetValue)} budget line
              </p>
              <div className="cw-rec-chart-box">
                <ResponsiveContainer width="100%" height="100%">
                  <LineChart data={projectionData} margin={{ top: 8, right: 12, left: 0, bottom: 0 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" vertical={false} />
                    <XAxis dataKey="month" tick={{ fontSize: 11, fill: "#64748b" }} />
                    <YAxis tickFormatter={(v) => `${currencyInfo.symbol}${v}`} tick={{ fontSize: 11, fill: "#64748b" }} width={60} />
                    <Tooltip formatter={(value) => formatConverted(value)} />
                    <Legend wrapperStyle={{ fontSize: 12 }} />
                    {budgetLineValue > 0 && (
                      <ReferenceLine
                        y={budgetLineValue}
                        stroke="#ef4444"
                        strokeDasharray="4 4"
                        label={{ value: `Budget ${formatUSD(budgetValue)}`, fill: "#ef4444", fontSize: 11, position: "insideTopRight" }}
                      />
                    )}
                    {topThree.map((item, idx) => {
                      const key = item.short_name || item.provider;
                      const color = item.color || CHART_COLORS[idx % CHART_COLORS.length];
                      return (
                        <Line
                          key={key}
                          type="monotone"
                          dataKey={key}
                          name={item.provider}
                          stroke={color}
                          strokeWidth={2.5}
                          dot={false}
                        />
                      );
                    })}
                  </LineChart>
                </ResponsiveContainer>
              </div>
            </article>
          </div>

          {/* ALTERNATIVE CARDS */}
          <div className="cw-alternatives-heading">
            <div>
              <h2>Other ranked providers</h2>
            </div>
          </div>

          <div className="cw-alternatives-grid">
            {(showAllResults ? alternatives : alternatives.slice(0, 2)).map((item) => (
              <article className="cw-alternative-card" key={item.id || item.provider}>
                <div className="cw-alternative-top">
                  <span className="cw-alternative-label">
                    RANK #{item.rank} · {item.recommendation_status?.replace(/_/g, " ") || "ALTERNATIVE"}
                  </span>
                  <div className="cw-alternative-score">
                    <strong>{item.score}%</strong>
                    <span>match</span>
                  </div>
                </div>

                <h3>{item.provider}</h3>
                <p className="cw-alternative-service">{item.service}</p>

                <div className="cw-card-badges">
                  <span
                    className={`cw-badge ${
                      item.within_budget ? "cw-badge-success" : "cw-badge-warning"
                    }`}
                  >
                    {item.within_budget ? "Within budget" : "Over budget"}
                  </span>
                  <span
                    className={`cw-badge ${
                      item.region_available ? "cw-badge-info" : "cw-badge-warning"
                    }`}
                  >
                    <Globe size={11} />
                    {item.region_available
                      ? `${item.regions_in_area || 1}+ regions`
                      : "Limited region"}
                  </span>
                </div>

                <ScoreBreakdownBars breakdown={item.score_breakdown} />

                <p className="cw-alternative-description" style={{ marginTop: 10 }}>
                  {item.reason || item.description}
                </p>

                {Array.isArray(item.strengths) && item.strengths.length > 0 && (
                  <div className="cw-alternative-tradeoff" style={{ marginBottom: 6 }}>
                    <strong>Strength:</strong> {item.strengths[0]}
                  </div>
                )}

                {(item.tradeoffs?.[0] || item.tradeoff) && (
                  <div className="cw-alternative-tradeoff">
                    <strong>Trade-off:</strong> {item.tradeoffs?.[0] || item.tradeoff}
                  </div>
                )}

                <div className="cw-alternative-actions">
                  <div className="cw-direct-cost">
                    <span>Estimated monthly cost</span>
                    <strong>{formatUSD(item.monthly_cost)}</strong>
                    <small>{formatUSD(item.annual_cost)} / year</small>
                  </div>

                  <div className="cw-card-btn-row">
                    <button
                      type="button"
                      className="cw-button cw-primary cw-btn-sm"
                      onClick={() => onSetup(item.provider)}
                    >
                      Setup steps →
                    </button>

                    <button
                      type="button"
                      className="cw-button cw-outline cw-btn-sm"
                      onClick={() => handleDownloadTerraform(item)}
                      disabled={exportingKey === `tf-${item.id}`}
                    >
                      <Download size={13} />
                      {exportingKey === `tf-${item.id}` ? "…" : "Terraform"}
                    </button>

                    <button
                      type="button"
                      className={`cw-button cw-outline cw-save-icon cw-btn-sm ${
                        isSaved(item) ? "is-saved" : ""
                      }`}
                      onClick={() => onSaveToggle(item)}
                      title={isSaved(item) ? "Remove from saved" : "Save recommendation"}
                      aria-label="Save recommendation"
                    >
                      <Bookmark size={16} />
                    </button>
                  </div>
                </div>
              </article>
            ))}
          </div>

          {alternatives.length > 2 && (
            <div className="cw-view-more-container">
              <button
                type="button"
                className="cw-button cw-outline"
                onClick={() => setShowAllResults((previous) => !previous)}
              >
                {showAllResults
                  ? "View fewer options ↑"
                  : `View all ${results.length} providers ↓ (${alternatives.length - 2} more)`}
              </button>
            </div>
          )}

          <p className="cw-results-disclaimer">
            {response.disclaimer ||
              "Estimates are based on CloudWise catalog rates. Verify current provider pricing and regional availability before production deployment."}
          </p>
        </section>
      )}
    </>
  );
}
