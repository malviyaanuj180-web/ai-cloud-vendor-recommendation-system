import { useEffect, useState } from "react";
import {
  Sparkles,
  ArrowRight,
  SlidersHorizontal,
  Download,
  Copy,
  Check,
  Cpu,
  ChevronDown,
} from "lucide-react";
import {
  aiArchitect,
  aiStatus,
  downloadText,
  exportTerraform,
} from "../../api/client.js";
import { formatUSD } from "../../lib/format.js";
import { Markdown } from "../../utils/markdown.jsx";
import {
  PageHeading,
  SectionHeading,
  ErrorState,
  LoadingSkeleton,
} from "../ui/index.js";
import "./ai.css";

const EXAMPLE_PROMPTS = [
  "Food delivery app for 50,000 users in India with image uploads, budget $300/month",
  "Machine learning training pipeline for computer vision models with GPU acceleration, 500GB dataset, budget $800/month",
  "B2B SaaS analytics dashboard for European customers with high reliability and 1-year commitment, budget $450/month",
  "Early-stage mobile startup backend API with low initial traffic and tight student budget of $60/month",
];

export default function AiArchitectPage({ onFineTune, onRunComplete, onToast }) {
  const [prompt, setPrompt] = useState("");
  const [status, setStatus] = useState(null);
  const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [exportingTf, setExportingTf] = useState(false);
  const [copiedMermaid, setCopiedMermaid] = useState(false);

  useEffect(() => {
    let cancelled = false;
    aiStatus()
      .then((data) => {
        if (!cancelled) setStatus(data);
      })
      .catch(() => {
        if (!cancelled) setStatus({ gemini_enabled: false, model: null });
      });
    return () => {
      cancelled = true;
    };
  }, []);

  async function handleAnalyze(event, overridePrompt) {
    event?.preventDefault?.();
    const text = (overridePrompt ?? prompt).trim();
    if (text.length < 10) {
      setError("Please describe your application in at least 10 characters.");
      return;
    }

    setLoading(true);
    setError(null);
    try {
      const response = await aiArchitect(text);
      setResult(response);
      onRunComplete?.();
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }

  async function handleDownloadTerraform() {
    if (!result) return;
    const providerId =
      result.architecture?.provider_id ||
      result.recommendation?.results?.[0]?.id ||
      "aws";

    setExportingTf(true);
    try {
      const tf = await exportTerraform(result.requirements || {}, providerId);
      downloadText(`cloudwise-${providerId}-main.tf`, tf, "text/plain");
      onToast?.(`Downloaded cloudwise-${providerId}-main.tf`);
    } catch (err) {
      setError(err);
    } finally {
      setExportingTf(false);
    }
  }

  async function handleCopyMermaid() {
    if (!result?.architecture?.mermaid) return;
    try {
      await navigator.clipboard.writeText(result.architecture.mermaid);
      setCopiedMermaid(true);
      onToast?.("Mermaid diagram source copied to clipboard");
      setTimeout(() => setCopiedMermaid(false), 2000);
    } catch {
      onToast?.("Unable to copy to clipboard");
    }
  }

  const req = result?.requirements || {};
  const topThree = result?.recommendation?.results?.slice(0, 3) || [];
  const components = result?.architecture?.components || [];

  const statusBadge =
    status == null ? null : status.gemini_enabled ? (
      <span className="cw-badge cw-badge-ai">
        <Sparkles size={13} /> Powered by Gemini
        {status.model ? ` (${status.model})` : ""}
      </span>
    ) : (
      <span className="cw-badge cw-badge-info">
        <Cpu size={13} /> Rule-based engine
      </span>
    );

  return (
    <>
      <PageHeading
        eyebrow="NATURAL LANGUAGE CLOUD DESIGN"
        title="AI Cloud Architect"
        description="Describe your application, users, region, and budget in plain English. CloudWise extracts requirements, designs a layered architecture, and ranks the best cloud providers."
        action={<div className="cw-ai-header-badges">{statusBadge}</div>}
      />

      <form className="cw-panel cw-form cw-ai-prompt-panel" onSubmit={handleAnalyze}>
        <label className="cw-field">
          <span>Describe what you are building</span>
          <textarea
            className="cw-ai-textarea"
            placeholder="Example: Food delivery app for 50,000 users in India with image uploads, real-time order tracking, and a budget of $300/month..."
            value={prompt}
            onChange={(e) => setPrompt(e.target.value)}
            maxLength={2000}
            disabled={loading}
          />
        </label>

        <div>
          <p className="cw-muted" style={{ margin: "0 0 8px", fontSize: 12 }}>
            Try an example prompt:
          </p>
          <div className="cw-ai-examples">
            {EXAMPLE_PROMPTS.map((example) => (
              <button
                key={example}
                type="button"
                className="cw-ai-example-chip"
                onClick={() => setPrompt(example)}
                disabled={loading}
              >
                {example}
              </button>
            ))}
          </div>
        </div>

        <div className="cw-ai-submit-row">
          <span className="cw-muted" style={{ fontSize: 12 }}>
            {prompt.trim().length} / 2000 characters
          </span>
          <button
            type="submit"
            className="cw-button cw-primary"
            disabled={loading || prompt.trim().length < 10}
          >
            <Sparkles size={16} />
            {loading ? "Designing architecture…" : "Design cloud architecture →"}
          </button>
        </div>
      </form>

      {loading && (
        <LoadingSkeleton
          cards={3}
          label="AI Architect is designing your cloud architecture…"
          height={130}
        />
      )}

      {!loading && error && (
        <ErrorState error={error} onRetry={() => handleAnalyze()} />
      )}

      {!loading && result && (
        <div className="cw-ai-results">
          {/* Action bar */}
          <div className="cw-ai-action-bar">
            <div className="cw-ai-header-badges">
              <span
                className={`cw-badge ${
                  result.source === "gemini" ? "cw-badge-ai" : "cw-badge-info"
                }`}
              >
                {result.source === "gemini" ? (
                  <>
                    <Sparkles size={12} /> Generated by Gemini
                  </>
                ) : (
                  <>
                    <Cpu size={12} /> Rule-based engine
                  </>
                )}
              </span>
              {result.architecture?.provider && (
                <span className="cw-badge cw-badge-success">
                  Recommended stack: {result.architecture.provider}
                </span>
              )}
            </div>

            <div className="cw-ai-action-buttons">
              <button
                type="button"
                className="cw-button cw-primary"
                onClick={() => onFineTune?.(result.requirements)}
              >
                <SlidersHorizontal size={15} /> Fine-tune in Recommender
              </button>
              <button
                type="button"
                className="cw-button cw-outline"
                onClick={handleDownloadTerraform}
                disabled={exportingTf}
              >
                <Download size={15} />
                {exportingTf
                  ? "Exporting…"
                  : `Download Terraform (${result.architecture?.provider || "Top match"})`}
              </button>
            </div>
          </div>

          {/* Detected requirements & assumptions */}
          <section className="cw-panel cw-form">
            <SectionHeading
              title="Detected requirements"
              description="Parameters inferred from your description."
            />

            <div className="cw-ai-chips-row">
              {req.workload && <span className="cw-chip">Workload: {req.workload}</span>}
              {req.budget != null && (
                <span className="cw-chip">Budget: {formatUSD(req.budget)}/mo</span>
              )}
              {req.cpu != null && <span className="cw-chip cw-chip-muted">{req.cpu} vCPU</span>}
              {req.ram != null && <span className="cw-chip cw-chip-muted">{req.ram} GB RAM</span>}
              {req.storage != null && (
                <span className="cw-chip cw-chip-muted">{req.storage} GB Storage</span>
              )}
              {req.traffic && <span className="cw-chip cw-chip-muted">Traffic: {req.traffic}</span>}
              {req.priority && (
                <span className="cw-chip cw-chip-muted">Priority: {req.priority}</span>
              )}
              {req.region && <span className="cw-chip cw-chip-muted">Region: {req.region}</span>}
              {req.commitment && (
                <span className="cw-chip cw-chip-muted">Plan: {req.commitment}</span>
              )}
            </div>

            {Array.isArray(result.assumptions) && result.assumptions.length > 0 && (
              <div>
                <strong style={{ fontSize: 13 }}>Assumptions</strong>
                <ul className="cw-ai-assumptions">
                  {result.assumptions.map((item, idx) => (
                    <li key={idx}>{item}</li>
                  ))}
                </ul>
              </div>
            )}
          </section>

          {/* Narrative */}
          {result.narrative && (
            <section className="cw-panel cw-form">
              <SectionHeading
                title="Architectural rationale"
                description="Why this stack and provider fit your workload."
              />
              <Markdown text={result.narrative} />
            </section>
          )}

          {/* Architecture layered component flow */}
          {components.length > 0 && (
            <section className="cw-panel cw-form">
              <SectionHeading
                title={`Proposed ${result.architecture?.provider || "Cloud"} architecture`}
                description="Layered components from entry point to data and observability."
              />

              <div className="cw-arch-flow">
                {components.map((comp, idx) => (
                  <div className="cw-arch-step" key={`${comp.layer}-${comp.service}-${idx}`}>
                    <article className="cw-arch-card">
                      <span className="cw-arch-layer">{comp.layer}</span>
                      <strong>{comp.service}</strong>
                      <p>{comp.purpose}</p>
                    </article>
                    {idx < components.length - 1 && (
                      <span className="cw-arch-arrow" aria-hidden="true">
                        <ArrowRight size={18} />
                      </span>
                    )}
                  </div>
                ))}
              </div>

              {result.architecture?.mermaid && (
                <details className="cw-mermaid-details">
                  <summary>
                    <span>Diagram source (Mermaid)</span>
                    <ChevronDown size={16} />
                  </summary>
                  <div className="cw-mermaid-head">
                    <span className="cw-muted" style={{ fontSize: 12 }}>
                      Paste into mermaid.live or GitHub Markdown to render.
                    </span>
                    <button
                      type="button"
                      className="cw-button cw-outline cw-btn-sm"
                      onClick={handleCopyMermaid}
                    >
                      {copiedMermaid ? <Check size={14} /> : <Copy size={14} />}
                      {copiedMermaid ? "Copied" : "Copy Mermaid"}
                    </button>
                  </div>
                  <pre className="cw-mermaid-pre">{result.architecture.mermaid}</pre>
                </details>
              )}
            </section>
          )}

          {/* Top 3 mini cards */}
          {topThree.length > 0 && (
            <section className="cw-panel cw-form">
              <SectionHeading
                title="Top 3 provider matches"
                description="Ranked by overall fit for the inferred requirements."
              />

              <div className="cw-ai-top3-grid">
                {topThree.map((item, idx) => (
                  <article
                    key={item.id || item.provider}
                    className={`cw-ai-mini-card ${idx === 0 ? "is-best" : ""}`}
                  >
                    <div className="cw-ai-mini-top">
                      <span
                        className={`cw-badge ${
                          idx === 0 ? "cw-badge-success" : "cw-badge-info"
                        }`}
                      >
                        #{item.rank || idx + 1}{" "}
                        {idx === 0 ? "Best Match" : "Alternative"}
                      </span>
                      <strong>
                        {item.score}/{item.score_out_of || 100}
                      </strong>
                    </div>

                    <h4>{item.provider}</h4>
                    <p className="cw-ai-mini-service">{item.service}</p>

                    <div className="cw-ai-mini-cost">
                      <strong>{formatUSD(item.monthly_cost)}</strong>
                      <span>
                        /month ·{" "}
                        {item.within_budget ? "Within budget" : "Over budget"}
                      </span>
                    </div>
                  </article>
                ))}
              </div>
            </section>
          )}
        </div>
      )}
    </>
  );
}
