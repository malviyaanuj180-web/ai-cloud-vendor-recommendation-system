import { useEffect, useRef, useState } from "react";
import {
  Bot,
  Check,
  Copy,
  Cpu,
  Download,
  RotateCcw,
  Send,
  SlidersHorizontal,
  Sparkles,
  User as UserIcon,
} from "lucide-react";
import {
  aiArchitect,
  aiStatus,
  clearAiChatHistory,
  downloadText,
  exportTerraform,
  getAiChatHistory,
} from "../../api/client.js";
import { formatUSD } from "../../lib/format.js";
import { Markdown } from "../../utils/markdown.jsx";
import "./ai.css";

const STARTER_PROMPTS = [
  "Food delivery app for 50,000 users in India with image uploads, budget $300/month",
  "Machine learning training pipeline for computer vision with GPU, 500GB dataset, budget $800/month",
  "B2B SaaS analytics dashboard for Europe with high reliability and 1-year plan, budget $450/month",
  "Student startup mobile backend API with low traffic and tight budget of $60/month",
];

const FOLLOWUP_CHIPS = [
  "Optimize for lowest cost and cut budget by 35%",
  "Move deployment to India region",
  "Switch to 1-year reserved commitment for discounts",
  "Scale this architecture for Very High traffic",
];

function createWelcomeMessage() {
  return {
    id: "welcome",
    role: "assistant",
    timestamp: new Date().toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" }),
    text:
      "Hi! I'm **CloudWise AI Architect**. Tell me what you're building — your app type, expected users, region, and monthly budget — and I'll design a layered cloud architecture, rank all 8 cloud providers, and generate ready-to-deploy Terraform.\n\nYou can also send follow-ups like *\"switch to India\"* or *\"cut budget to $120/mo\"* to refine the architecture live.",
    result: null,
  };
}

function buildContextualPrompt(userMessage, lastResult) {
  if (!lastResult?.requirements) return userMessage;
  const trimmed = userMessage.trim();
  // If user writes a long standalone spec, treat as fresh; if short follow-up, carry forward prior context.
  if (trimmed.length > 140) return trimmed;
  const r = lastResult.requirements;
  const contextSummary = [
    r.workload ? `Workload: ${r.workload}` : null,
    r.budget != null ? `Previous budget: $${r.budget}/month` : null,
    r.cpu != null ? `${r.cpu} vCPU` : null,
    r.ram != null ? `${r.ram} GB RAM` : null,
    r.storage != null ? `${r.storage} GB storage` : null,
    r.traffic ? `Traffic: ${r.traffic}` : null,
    r.region ? `Region: ${r.region}` : null,
    r.commitment ? `Commitment: ${r.commitment}` : null,
  ]
    .filter(Boolean)
    .join(", ");
  return `Previous architecture context (${contextSummary}). User follow-up refinement: ${trimmed}`;
}

export default function AiArchitectPage({
  userKey = "guest",
  onFineTune,
  onRunComplete,
  onToast,
}) {
  const [messages, setMessages] = useState(() => [createWelcomeMessage()]);
  const [input, setInput] = useState("");
  const [status, setStatus] = useState(null);
  const [loading, setLoading] = useState(false);
  const [exportingId, setExportingId] = useState(null);
  const [copiedId, setCopiedId] = useState(null);

  const threadEndRef = useRef(null);
  const inputRef = useRef(null);

  // Load real persisted chat messages from MySQL database on mount / user switch
  useEffect(() => {
    let cancelled = false;
    getAiChatHistory()
      .then((rows) => {
        if (cancelled) return;
        if (Array.isArray(rows) && rows.length > 0) {
          setMessages([
            createWelcomeMessage(),
            ...rows.map((row) => ({
              id: `db-${row.id}`,
              role: row.role,
              timestamp: row.created_at
                ? new Date(row.created_at).toLocaleTimeString([], {
                    hour: "2-digit",
                    minute: "2-digit",
                  })
                : "",
              text: row.content,
              result: row.result || null,
            })),
          ]);
        } else {
          setMessages([createWelcomeMessage()]);
        }
      })
      .catch(() => {
        if (!cancelled) setMessages([createWelcomeMessage()]);
      });
    return () => {
      cancelled = true;
    };
  }, [userKey]);

  useEffect(() => {
    threadEndRef.current?.scrollIntoView({ behavior: "smooth", block: "end" });
  }, [messages, loading]);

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

  const lastResult = [...messages]
    .reverse()
    .find((m) => m.role === "assistant" && m.result)?.result;

  async function sendMessage(overrideText) {
    const raw = (overrideText ?? input).trim();
    if (!raw || loading) return;

    const now = new Date().toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
    const userMsg = {
      id: `u-${Date.now()}`,
      role: "user",
      timestamp: now,
      text: raw,
    };

    setMessages((prev) => [...prev, userMsg]);
    if (!overrideText) setInput("");

    // Ensure backend minimum prompt length (10 chars) is always satisfied cleanly
    let promptToSend = buildContextualPrompt(raw, lastResult);
    if (promptToSend.length < 10) {
      promptToSend = `Cloud architecture recommendation request: ${promptToSend}`;
    }

    setLoading(true);
    try {
      const response = await aiArchitect(promptToSend);
      const top = response?.recommendation?.results?.[0];
      const botMsg = {
        id: `a-${Date.now()}`,
        role: "assistant",
        timestamp: new Date().toLocaleTimeString([], {
          hour: "2-digit",
          minute: "2-digit",
        }),
        text:
          response.narrative ||
          (top
            ? `I recommend **${top.provider}** (${top.service}) at an estimated **${formatUSD(top.monthly_cost)}/month** with a match score of **${top.score}/100**.`
            : "Here is your tailored cloud architecture recommendation."),
        result: response,
      };
      setMessages((prev) => [...prev, botMsg]);
      onRunComplete?.();
    } catch (err) {
      const errMsg = {
        id: `e-${Date.now()}`,
        role: "assistant",
        timestamp: new Date().toLocaleTimeString([], {
          hour: "2-digit",
          minute: "2-digit",
        }),
        isError: true,
        text:
          err?.message ||
          "Sorry, I couldn't reach the CloudWise architect server right now. Please try again in a moment.",
        result: null,
      };
      setMessages((prev) => [...prev, errMsg]);
    } finally {
      setLoading(false);
      inputRef.current?.focus();
    }
  }

  function handleFormSubmit(e) {
    e.preventDefault();
    sendMessage();
  }

  function handleKeyDown(e) {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      sendMessage();
    }
  }

  async function handleNewChat() {
    try {
      await clearAiChatHistory();
    } catch {
      // ignore if unauthenticated
    }
    setMessages([createWelcomeMessage()]);
    setInput("");
    onToast?.("Started a fresh AI Architect conversation.");
  }

  async function handleDownloadTerraform(msgId, result) {
    if (!result) return;
    const providerId =
      result.architecture?.provider_id ||
      result.recommendation?.results?.[0]?.id ||
      "aws";

    setExportingId(msgId);
    try {
      const tf = await exportTerraform(result.requirements || {}, providerId);
      downloadText(`cloudwise-${providerId}-main.tf`, tf, "text/plain");
      onToast?.(`Downloaded cloudwise-${providerId}-main.tf`);
    } catch (err) {
      onToast?.(err?.message || "Failed to export Terraform.");
    } finally {
      setExportingId(null);
    }
  }

  async function handleCopyMermaid(msgId, mermaid) {
    if (!mermaid) return;
    try {
      await navigator.clipboard.writeText(mermaid);
      setCopiedId(msgId);
      onToast?.("Mermaid diagram copied to clipboard.");
      setTimeout(() => setCopiedId(null), 2000);
    } catch {
      onToast?.("Unable to copy to clipboard.");
    }
  }

  return (
    <div className="cw-chat-shell">
      {/* Top Chat Header */}
      <header className="cw-chat-header">
        <div className="cw-chat-header-left">
          <div className="cw-chat-avatar-lg">
            <Bot size={22} />
          </div>
          <div>
            <h1>AI Cloud Architect</h1>
            <p>Conversational cloud designer · 8 providers · Terraform ready</p>
          </div>
        </div>

        <div className="cw-chat-header-right">
          {status &&
            (status.gemini_enabled ? (
              <span className="cw-badge cw-badge-ai">
                <Sparkles size={13} /> Gemini {status.model || "2.5 Flash"}
              </span>
            ) : (
              <span className="cw-badge cw-badge-info">
                <Cpu size={13} /> Hybrid Rule Engine
              </span>
            ))}

          <button
            type="button"
            className="cw-button cw-outline cw-btn-sm"
            onClick={handleNewChat}
            disabled={loading}
          >
            <RotateCcw size={14} /> New chat
          </button>
        </div>
      </header>

      {/* Scrollable Chat Thread */}
      <div className="cw-chat-thread" role="log" aria-live="polite">
        {messages.map((msg, idx) => {
          const isUser = msg.role === "user";
          const res = msg.result;
          const req = res?.requirements || {};
          const topThree = res?.recommendation?.results?.slice(0, 3) || [];
          const components = res?.architecture?.components || [];
          const isLatestAssistant = !isUser && idx === messages.length - 1;

          return (
            <div
              key={msg.id}
              className={`cw-chat-row ${isUser ? "is-user" : "is-assistant"}`}
            >
              <div className={`cw-chat-avatar ${isUser ? "is-user" : "is-assistant"}`}>
                {isUser ? <UserIcon size={16} /> : <Bot size={16} />}
              </div>

              <div
                className={`cw-chat-bubble ${isUser ? "is-user" : "is-assistant"} ${
                  msg.isError ? "is-error" : ""
                }`}
              >
                <div className="cw-chat-meta">
                  <strong>{isUser ? "You" : "CloudWise Architect"}</strong>
                  <span>{msg.timestamp}</span>
                </div>

                {isUser ? (
                  <p className="cw-chat-user-text">{msg.text}</p>
                ) : (
                  <div className="cw-chat-markdown">
                    <Markdown text={msg.text} />
                  </div>
                )}

                {/* Starter chips on welcome message when conversation hasn't started */}
                {msg.id === "welcome" && messages.length === 1 && (
                  <div className="cw-chat-chips">
                    {STARTER_PROMPTS.map((example) => (
                      <button
                        key={example}
                        type="button"
                        className="cw-chat-chip"
                        onClick={() => sendMessage(example)}
                        disabled={loading}
                      >
                        {example}
                      </button>
                    ))}
                  </div>
                )}

                {/* Rich architecture payload inside assistant reply */}
                {res && (
                  <div className="cw-chat-card-stack">
                    {/* Detected requirements pills */}
                    <div className="cw-ai-chips-row">
                      {req.workload && (
                        <span className="cw-chip">{req.workload}</span>
                      )}
                      {req.budget != null && (
                        <span className="cw-chip">
                          Budget: {formatUSD(req.budget)}/mo
                        </span>
                      )}
                      {req.cpu != null && (
                        <span className="cw-chip cw-chip-muted">
                          {req.cpu} vCPU · {req.ram} GB RAM
                        </span>
                      )}
                      {req.storage != null && (
                        <span className="cw-chip cw-chip-muted">
                          {req.storage} GB Storage
                        </span>
                      )}
                      {req.region && (
                        <span className="cw-chip cw-chip-muted">{req.region}</span>
                      )}
                      {req.commitment && (
                        <span className="cw-chip cw-chip-muted">{req.commitment}</span>
                      )}
                    </div>

                    {/* Top 3 Cloud Providers */}
                    {topThree.length > 0 && (
                      <div className="cw-chat-providers">
                        {topThree.map((p, rankIdx) => (
                          <div
                            key={p.id}
                            className={`cw-chat-provider-card ${
                              rankIdx === 0 ? "is-best" : ""
                            }`}
                          >
                            <div className="cw-chat-provider-top">
                              <span className="cw-chat-rank">
                                {rankIdx === 0 ? "★ Best Match" : `#${rankIdx + 1}`}
                              </span>
                              <span className="cw-chat-score">{p.score}/100</span>
                            </div>
                            <h4>{p.provider}</h4>
                            <p className="cw-chat-service">{p.service}</p>
                            <div className="cw-chat-price">
                              {formatUSD(p.monthly_cost)} <span>/mo</span>
                            </div>
                          </div>
                        ))}
                      </div>
                    )}

                    {/* Architecture Components Flow */}
                    {components.length > 0 && (
                      <div className="cw-chat-layers">
                        <span className="cw-chat-section-label">
                          Proposed {res.architecture?.provider || "Cloud"} Architecture
                        </span>
                        <div className="cw-chat-layer-grid">
                          {components.map((comp, cIdx) => (
                            <div key={cIdx} className="cw-chat-layer-item">
                              <span className="cw-chat-layer-tag">{comp.layer}</span>
                              <strong>{comp.service}</strong>
                              <small>{comp.purpose}</small>
                            </div>
                          ))}
                        </div>
                      </div>
                    )}

                    {/* Action Bar */}
                    <div className="cw-chat-actions">
                      <button
                        type="button"
                        className="cw-button cw-primary cw-btn-sm"
                        onClick={() => onFineTune?.(res.requirements)}
                      >
                        <SlidersHorizontal size={14} /> Fine-tune in Recommender
                      </button>
                      <button
                        type="button"
                        className="cw-button cw-outline cw-btn-sm"
                        onClick={() => handleDownloadTerraform(msg.id, res)}
                        disabled={exportingId === msg.id}
                      >
                        <Download size={14} />
                        {exportingId === msg.id ? "Exporting…" : "Download Terraform"}
                      </button>
                      {res.architecture?.mermaid && (
                        <button
                          type="button"
                          className="cw-button cw-outline cw-btn-sm"
                          onClick={() =>
                            handleCopyMermaid(msg.id, res.architecture.mermaid)
                          }
                        >
                          {copiedId === msg.id ? (
                            <Check size={14} />
                          ) : (
                            <Copy size={14} />
                          )}
                          {copiedId === msg.id ? "Copied" : "Copy Diagram"}
                        </button>
                      )}
                    </div>

                    {/* Contextual Follow-up Chips on latest reply */}
                    {isLatestAssistant && (
                      <div className="cw-chat-followups">
                        <span>Refine this design:</span>
                        <div className="cw-chat-chips">
                          {FOLLOWUP_CHIPS.map((chip) => (
                            <button
                              key={chip}
                              type="button"
                              className="cw-chat-chip is-followup"
                              onClick={() => sendMessage(chip)}
                              disabled={loading}
                            >
                              {chip}
                            </button>
                          ))}
                        </div>
                      </div>
                    )}
                  </div>
                )}
              </div>
            </div>
          );
        })}

        {loading && (
          <div className="cw-chat-row is-assistant">
            <div className="cw-chat-avatar is-assistant">
              <Bot size={16} />
            </div>
            <div className="cw-chat-bubble is-assistant cw-chat-typing">
              <span className="cw-typing-dots" aria-hidden="true">
                <i />
                <i />
                <i />
              </span>
              <span>Designing your cloud architecture &amp; pricing all 8 clouds…</span>
            </div>
          </div>
        )}

        <div ref={threadEndRef} />
      </div>

      {/* Chat Composer */}
      <form className="cw-chat-composer" onSubmit={handleFormSubmit}>
        <textarea
          ref={inputRef}
          className="cw-chat-input"
          rows={1}
          placeholder="Ask AI Cloud Architect… (e.g. 'SaaS app for 20k users in India, budget $200/mo' or 'make it cheaper')"
          value={input}
          onChange={(e) => setInput(e.target.value)}
          onKeyDown={handleKeyDown}
          maxLength={2000}
          disabled={loading}
        />
        <button
          type="submit"
          className="cw-chat-send"
          disabled={loading || !input.trim()}
          aria-label="Send message"
        >
          <Send size={17} />
          <span>Send</span>
        </button>
      </form>
    </div>
  );
}
