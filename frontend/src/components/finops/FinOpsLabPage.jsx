import { useCallback, useEffect, useState } from "react";
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { Layers, Flame, Download, Copy, Check, AlertTriangle, ShieldCheck } from "lucide-react";
import {
  downloadText,
  optimizeSplitStack,
  simulateBillShock,
} from "../../api/client.js";
import { formatUSD } from "../../lib/format.js";
import { Field, PageHeading, SectionHeading } from "../ui/index.js";
import "./finops.css";

const SCENARIOS = [
  { id: "viral_launch", label: "Viral Launch (10x)", badge: "10x Egress · 3.5x Compute" },
  { id: "egress_storm", label: "Egress / Media Storm", badge: "15x Egress · 1.5x Compute" },
  { id: "black_friday", label: "Black Friday Sale", badge: "6x Egress · 4x Compute" },
  { id: "ai_burst", label: "AI Inference Burst", badge: "5x Compute · 4x Egress" },
  { id: "custom", label: "Custom Spike", badge: "Set your own multipliers" },
];

const CURVE_COLORS = ["#10b981", "#ef4444", "#2563eb", "#f59e0b"];

const GRADE_CLASS = {
  "A+": "grade-a",
  A: "grade-a",
  B: "grade-b",
  C: "grade-c",
  D: "grade-d",
  F: "grade-f",
};

export default function FinOpsLabPage({ options, onNotify }) {
  const [activeTab, setActiveTab] = useState("split");

  // --- Split-Stack state ---
  const [splitForm, setSplitForm] = useState({
    workload: "Web Application",
    cpu: 4,
    ram: 16,
    storage_gb: 300,
    database_gb: 100,
    egress_gb: 4000,
    region: "Global",
    commitment: "On-demand",
  });
  const [splitData, setSplitData] = useState(null);
  const [splitLoading, setSplitLoading] = useState(false);
  const [splitError, setSplitError] = useState("");
  const [copiedTf, setCopiedTf] = useState(false);

  // --- Bill-Shock state ---
  const [shockForm, setShockForm] = useState({
    workload: "Web Application",
    cpu: 4,
    ram: 16,
    storage_gb: 250,
    baseline_egress_gb: 1000,
    commitment: "On-demand",
    scenario: "viral_launch",
    compute_multiplier: 3.5,
    egress_multiplier: 10,
    storage_multiplier: 1.5,
  });
  const [shockData, setShockData] = useState(null);
  const [shockLoading, setShockLoading] = useState(false);
  const [shockError, setShockError] = useState("");

  const runSplit = useCallback(async (payload) => {
    setSplitLoading(true);
    setSplitError("");
    try {
      const res = await optimizeSplitStack(payload);
      setSplitData(res);
    } catch (err) {
      setSplitError(err?.message || "Failed to compute multi-cloud split-stack.");
    } finally {
      setSplitLoading(false);
    }
  }, []);

  const runShock = useCallback(async (payload) => {
    setShockLoading(true);
    setShockError("");
    try {
      const res = await simulateBillShock(payload);
      setShockData(res);
    } catch (err) {
      setShockError(err?.message || "Failed to run bill-shock stress simulation.");
    } finally {
      setShockLoading(false);
    }
  }, []);

  // Auto-run initial calculation on mount so judges see live results immediately
  useEffect(() => {
    runSplit({
      workload: "Web Application",
      cpu: 4,
      ram: 16,
      storage_gb: 300,
      database_gb: 100,
      egress_gb: 4000,
      region: "Global",
      commitment: "On-demand",
    });
    runShock({
      workload: "Web Application",
      cpu: 4,
      ram: 16,
      storage_gb: 250,
      baseline_egress_gb: 1000,
      commitment: "On-demand",
      scenario: "viral_launch",
    });
  }, [runSplit, runShock]);

  const handleSplitSubmit = (e) => {
    e.preventDefault();
    runSplit({
      ...splitForm,
      cpu: Number(splitForm.cpu) || 4,
      ram: Number(splitForm.ram) || 16,
      storage_gb: Number(splitForm.storage_gb) || 250,
      database_gb: Number(splitForm.database_gb) || 0,
      egress_gb: Number(splitForm.egress_gb) || 0,
    });
  };

  const handleShockSubmit = (e) => {
    e.preventDefault();
    runShock({
      ...shockForm,
      cpu: Number(shockForm.cpu) || 4,
      ram: Number(shockForm.ram) || 16,
      storage_gb: Number(shockForm.storage_gb) || 250,
      baseline_egress_gb: Number(shockForm.baseline_egress_gb) || 500,
      compute_multiplier: Number(shockForm.compute_multiplier) || 3,
      egress_multiplier: Number(shockForm.egress_multiplier) || 8,
      storage_multiplier: Number(shockForm.storage_multiplier) || 1.5,
    });
  };

  const handleScenarioClick = (scenarioId) => {
    const next = { ...shockForm, scenario: scenarioId };
    setShockForm(next);
    if (scenarioId !== "custom") {
      runShock({
        ...next,
        cpu: Number(next.cpu) || 4,
        ram: Number(next.ram) || 16,
        storage_gb: Number(next.storage_gb) || 250,
        baseline_egress_gb: Number(next.baseline_egress_gb) || 500,
      });
    }
  };

  const handleCopyTerraform = async () => {
    if (!splitData?.terraform_snippet) return;
    try {
      await navigator.clipboard.writeText(splitData.terraform_snippet);
      setCopiedTf(true);
      onNotify?.("Multi-cloud Terraform copied to clipboard.");
      setTimeout(() => setCopiedTf(false), 2000);
    } catch {
      onNotify?.("Copy failed — use Download instead.");
    }
  };

  // Chart data for Split-Stack vs Single-Vendor
  const splitChartData = splitData
    ? [
        {
          name: "Hybrid Split",
          cost: splitData.hybrid_monthly_cost,
          fill: "#10b981",
          isHybrid: true,
        },
        ...(splitData.single_vendor_comparison || []).map((v) => ({
          name: v.short_name,
          cost: v.monthly_cost,
          fill: v.color || "#3b82f6",
          isHybrid: false,
        })),
      ]
    : [];

  // Chart series for Bill-Shock curve
  const shockCurveSeries =
    shockData?.shock_curve?.[0]?.costs
      ? Object.keys(shockData.shock_curve[0].costs)
      : [];
  const shockCurveData = (shockData?.shock_curve || []).map((pt) => ({
    label: pt.label,
    ...pt.costs,
  }));

  const workloads = options?.workloads || [
    "Web Application",
    "Mobile Application",
    "Machine Learning",
    "Data Analytics",
    "Database",
    "Development & Testing",
    "Storage & Backup",
  ];
  const regions = options?.regions || [
    "Global",
    "India",
    "North America",
    "Europe",
    "Asia Pacific",
  ];
  const commitments = options?.commitments || ["On-demand", "1-year", "3-year"];

  return (
    <div className="cw-finops-page">
      <PageHeading
        title="FinOps Lab"
        subtitle="Go beyond single-vendor calculators: build optimal multi-cloud split-stacks and stress-test all 8 clouds against viral bill-shock."
      />

      <div className="cw-finops-tabs" role="tablist" aria-label="FinOps Lab tools">
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === "split"}
          className={`cw-finops-tab ${activeTab === "split" ? "is-active" : ""}`}
          onClick={() => setActiveTab("split")}
        >
          <Layers size={18} />
          <span>Multi-Cloud Split-Stack Optimizer</span>
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === "shock"}
          className={`cw-finops-tab ${activeTab === "shock" ? "is-active" : ""}`}
          onClick={() => setActiveTab("shock")}
        >
          <Flame size={18} />
          <span>Bill-Shock Stress Simulator</span>
        </button>
      </div>

      {/* ===================== TAB 1: SPLIT-STACK OPTIMIZER ===================== */}
      {activeTab === "split" && (
        <div className="cw-finops-section">
          <form className="cw-panel cw-finops-form" onSubmit={handleSplitSubmit}>
            <SectionHeading title="Workload & Traffic Profile" />
            <div className="cw-finops-grid">
              <Field label="Workload">
                <select
                  value={splitForm.workload}
                  onChange={(e) => setSplitForm({ ...splitForm, workload: e.target.value })}
                >
                  {workloads.map((w) => (
                    <option key={w} value={w}>{w}</option>
                  ))}
                </select>
              </Field>
              <Field label="vCPU">
                <input
                  type="number"
                  min={1}
                  max={512}
                  value={splitForm.cpu}
                  onChange={(e) => setSplitForm({ ...splitForm, cpu: e.target.value })}
                />
              </Field>
              <Field label="RAM (GB)">
                <input
                  type="number"
                  min={1}
                  max={2048}
                  value={splitForm.ram}
                  onChange={(e) => setSplitForm({ ...splitForm, ram: e.target.value })}
                />
              </Field>
              <Field label="Object Storage (GB)">
                <input
                  type="number"
                  min={1}
                  max={100000}
                  value={splitForm.storage_gb}
                  onChange={(e) => setSplitForm({ ...splitForm, storage_gb: e.target.value })}
                />
              </Field>
              <Field label="Managed DB (GB)">
                <input
                  type="number"
                  min={0}
                  max={50000}
                  value={splitForm.database_gb}
                  onChange={(e) => setSplitForm({ ...splitForm, database_gb: e.target.value })}
                />
              </Field>
              <Field label="Monthly Egress (GB)">
                <input
                  type="number"
                  min={0}
                  max={500000}
                  value={splitForm.egress_gb}
                  onChange={(e) => setSplitForm({ ...splitForm, egress_gb: e.target.value })}
                />
              </Field>
              <Field label="Target Region">
                <select
                  value={splitForm.region}
                  onChange={(e) => setSplitForm({ ...splitForm, region: e.target.value })}
                >
                  {regions.map((r) => (
                    <option key={r} value={r}>{r}</option>
                  ))}
                </select>
              </Field>
              <Field label="Commitment">
                <select
                  value={splitForm.commitment}
                  onChange={(e) => setSplitForm({ ...splitForm, commitment: e.target.value })}
                >
                  {commitments.map((c) => (
                    <option key={c} value={c}>{c}</option>
                  ))}
                </select>
              </Field>
            </div>
            <div className="cw-finops-actions">
              <button type="submit" className="cw-button cw-primary" disabled={splitLoading}>
                {splitLoading ? "Optimizing..." : "Optimize Multi-Cloud Stack"}
              </button>
            </div>
            {splitError && <p className="cw-finops-error">{splitError}</p>}
          </form>

          {splitData && (
            <>
              <div className="cw-finops-banner is-success">
                <ShieldCheck size={20} />
                <span>{splitData.headline}</span>
              </div>

              <div className="cw-finops-kpis">
                <div className="cw-panel cw-finops-kpi">
                  <span className="cw-finops-kpi-label">Hybrid Split Monthly</span>
                  <strong>{formatUSD(splitData.hybrid_monthly_cost)}</strong>
                  <small>
                    Includes {formatUSD(splitData.cross_cloud_overhead)}/mo cross-cloud overhead
                  </small>
                </div>
                <div className="cw-panel cw-finops-kpi">
                  <span className="cw-finops-kpi-label">
                    vs Cheapest Single ({splitData.best_single_vendor?.short_name})
                  </span>
                  <strong className={splitData.annual_savings_vs_single > 0 ? "is-positive" : ""}>
                    {splitData.annual_savings_vs_single > 0
                      ? `Save ${formatUSD(splitData.annual_savings_vs_single)}/yr`
                      : formatUSD(splitData.best_single_vendor?.monthly_cost) + "/mo"}
                  </strong>
                  <small>
                    {splitData.savings_percent_vs_single > 0
                      ? `${splitData.savings_percent_vs_single}% cheaper than single-cloud`
                      : "Single-vendor is competitive at this scale"}
                  </small>
                </div>
                <div className="cw-panel cw-finops-kpi">
                  <span className="cw-finops-kpi-label">
                    vs Hyperscaler ({splitData.hyperscaler_baseline?.short_name})
                  </span>
                  <strong className="is-positive">
                    Save {formatUSD(Math.max(0, splitData.annual_savings_vs_hyperscaler))}/yr
                  </strong>
                  <small>
                    {Math.max(0, splitData.savings_percent_vs_hyperscaler)}% below{" "}
                    {splitData.hyperscaler_baseline?.provider_name}
                  </small>
                </div>
                <div className="cw-panel cw-finops-kpi">
                  <span className="cw-finops-kpi-label">Clouds Combined</span>
                  <strong>{splitData.distinct_providers_used} Providers</strong>
                  <small>{splitData.layers?.length} decoupled architecture tiers</small>
                </div>
              </div>

              <div className="cw-panel">
                <SectionHeading title="Recommended Hybrid Split-Stack Blueprint" />
                <div className="cw-split-layers">
                  {(splitData.layers || []).map((layer) => (
                    <div key={layer.layer} className="cw-split-layer-card">
                      <div className="cw-split-layer-top">
                        <span className="cw-split-layer-badge">{layer.layer}</span>
                        <span
                          className="cw-split-provider-pill"
                          style={{ borderColor: layer.color, color: layer.color }}
                        >
                          {layer.short_name}
                        </span>
                      </div>
                      <h4>{layer.service}</h4>
                      <p className="cw-split-layer-reason">{layer.reason}</p>
                      <div className="cw-split-layer-cost">
                        {formatUSD(layer.monthly_cost)} <span>/ month</span>
                      </div>
                    </div>
                  ))}
                </div>
              </div>

              <div className="cw-panel">
                <SectionHeading title="Monthly Cost: Hybrid Split-Stack vs Single-Vendor All-in-One" />
                <div className="cw-finops-chart">
                  <ResponsiveContainer width="100%" height={300}>
                    <BarChart data={splitChartData} margin={{ top: 12, right: 16, left: 4, bottom: 8 }}>
                      <CartesianGrid strokeDasharray="3 3" opacity={0.35} />
                      <XAxis dataKey="name" tick={{ fontSize: 12 }} />
                      <YAxis tick={{ fontSize: 12 }} />
                      <Tooltip formatter={(val) => [formatUSD(val), "Monthly Cost"]} />
                      <Bar dataKey="cost" radius={[8, 8, 0, 0]}>
                        {splitChartData.map((entry, idx) => (
                          <Cell key={idx} fill={entry.fill} />
                        ))}
                      </Bar>
                    </BarChart>
                  </ResponsiveContainer>
                </div>
              </div>

              <div className="cw-finops-two-col">
                <div className="cw-panel">
                  <div className="cw-finops-code-head">
                    <SectionHeading title="Multi-Cloud Terraform Blueprint" />
                    <div className="cw-finops-code-btns">
                      <button
                        type="button"
                        className="cw-button cw-outline cw-btn-sm"
                        onClick={handleCopyTerraform}
                      >
                        {copiedTf ? <Check size={14} /> : <Copy size={14} />}
                        <span>{copiedTf ? "Copied" : "Copy"}</span>
                      </button>
                      <button
                        type="button"
                        className="cw-button cw-primary cw-btn-sm"
                        onClick={() =>
                          downloadText(
                            "cloudwise-multicloud-main.tf",
                            splitData.terraform_snippet
                          )
                        }
                      >
                        <Download size={14} />
                        <span>Download .tf</span>
                      </button>
                    </div>
                  </div>
                  <pre className="cw-finops-code">{splitData.terraform_snippet}</pre>
                </div>

                <div className="cw-panel">
                  <SectionHeading title="Honest Engineering Tradeoffs" />
                  <ul className="cw-finops-tradeoffs">
                    {(splitData.tradeoffs || []).map((t, idx) => (
                      <li key={idx}>{t}</li>
                    ))}
                  </ul>
                </div>
              </div>
            </>
          )}
        </div>
      )}

      {/* ===================== TAB 2: BILL-SHOCK SIMULATOR ===================== */}
      {activeTab === "shock" && (
        <div className="cw-finops-section">
          <div className="cw-panel">
            <SectionHeading title="Select a Stress-Test Scenario" />
            <div className="cw-scenario-pills">
              {SCENARIOS.map((sc) => (
                <button
                  key={sc.id}
                  type="button"
                  className={`cw-scenario-pill ${shockForm.scenario === sc.id ? "is-active" : ""}`}
                  onClick={() => handleScenarioClick(sc.id)}
                >
                  <strong>{sc.label}</strong>
                  <span>{sc.badge}</span>
                </button>
              ))}
            </div>

            <form className="cw-finops-form-inner" onSubmit={handleShockSubmit}>
              <div className="cw-finops-grid">
                <Field label="Workload">
                  <select
                    value={shockForm.workload}
                    onChange={(e) => setShockForm({ ...shockForm, workload: e.target.value })}
                  >
                    {workloads.map((w) => (
                      <option key={w} value={w}>{w}</option>
                    ))}
                  </select>
                </Field>
                <Field label="Baseline vCPU">
                  <input
                    type="number"
                    min={1}
                    max={512}
                    value={shockForm.cpu}
                    onChange={(e) => setShockForm({ ...shockForm, cpu: e.target.value })}
                  />
                </Field>
                <Field label="Baseline RAM (GB)">
                  <input
                    type="number"
                    min={1}
                    max={2048}
                    value={shockForm.ram}
                    onChange={(e) => setShockForm({ ...shockForm, ram: e.target.value })}
                  />
                </Field>
                <Field label="Baseline Egress (GB/mo)">
                  <input
                    type="number"
                    min={10}
                    max={200000}
                    value={shockForm.baseline_egress_gb}
                    onChange={(e) =>
                      setShockForm({ ...shockForm, baseline_egress_gb: e.target.value })
                    }
                  />
                </Field>
                {shockForm.scenario === "custom" && (
                  <>
                    <Field label="Compute Spike (x)">
                      <input
                        type="number"
                        step="0.5"
                        min={1}
                        max={50}
                        value={shockForm.compute_multiplier}
                        onChange={(e) =>
                          setShockForm({ ...shockForm, compute_multiplier: e.target.value })
                        }
                      />
                    </Field>
                    <Field label="Egress Spike (x)">
                      <input
                        type="number"
                        step="0.5"
                        min={1}
                        max={50}
                        value={shockForm.egress_multiplier}
                        onChange={(e) =>
                          setShockForm({ ...shockForm, egress_multiplier: e.target.value })
                        }
                      />
                    </Field>
                  </>
                )}
              </div>
              <div className="cw-finops-actions">
                <button type="submit" className="cw-button cw-primary" disabled={shockLoading}>
                  {shockLoading ? "Simulating..." : "Run Bill-Shock Simulation"}
                </button>
              </div>
              {shockError && <p className="cw-finops-error">{shockError}</p>}
            </form>
          </div>

          {shockData && (
            <>
              <div className="cw-finops-banner is-warning">
                <AlertTriangle size={20} />
                <div>
                  <strong>{shockData.headline}</strong>
                  <p>{shockData.egress_trap_warning}</p>
                </div>
              </div>

              <div className="cw-finops-kpis">
                <div className="cw-panel cw-finops-kpi">
                  <span className="cw-finops-kpi-label">Most Resilient Cloud</span>
                  <strong className="is-positive">
                    {shockData.most_resilient_provider?.short_name} (Grade{" "}
                    {shockData.most_resilient_provider?.resilience_grade})
                  </strong>
                  <small>
                    {shockData.most_resilient_provider?.bill_multiplier}x bill under shock (
                    {formatUSD(shockData.most_resilient_provider?.shock_monthly_cost)}/mo)
                  </small>
                </div>
                <div className="cw-panel cw-finops-kpi">
                  <span className="cw-finops-kpi-label">Highest Bill Shock</span>
                  <strong className="is-danger">
                    {shockData.highest_shock_provider?.short_name} (+
                    {formatUSD(shockData.highest_shock_provider?.bill_increase_usd)})
                  </strong>
                  <small>
                    {shockData.highest_shock_provider?.bill_multiplier}x spike ·{" "}
                    {shockData.highest_shock_provider?.egress_share_of_shock_percent}% from egress
                  </small>
                </div>
                <div className="cw-panel cw-finops-kpi">
                  <span className="cw-finops-kpi-label">Cheapest vs Priciest Spread</span>
                  <strong>{formatUSD(shockData.max_shock_spread_usd)}/mo</strong>
                  <small>Cost difference during a single peak-traffic month</small>
                </div>
              </div>

              <div className="cw-panel">
                <SectionHeading title="Cost Explosion Curve (1x → 10x Traffic Spike)" />
                <div className="cw-finops-chart">
                  <ResponsiveContainer width="100%" height={300}>
                    <LineChart data={shockCurveData} margin={{ top: 12, right: 20, left: 4, bottom: 8 }}>
                      <CartesianGrid strokeDasharray="3 3" opacity={0.35} />
                      <XAxis dataKey="label" tick={{ fontSize: 12 }} />
                      <YAxis tick={{ fontSize: 12 }} />
                      <Tooltip formatter={(val) => formatUSD(val)} />
                      <Legend />
                      {shockCurveSeries.map((seriesName, idx) => (
                        <Line
                          key={seriesName}
                          type="monotone"
                          dataKey={seriesName}
                          stroke={CURVE_COLORS[idx % CURVE_COLORS.length]}
                          strokeWidth={3}
                          dot={{ r: 4 }}
                        />
                      ))}
                    </LineChart>
                  </ResponsiveContainer>
                </div>
              </div>

              <div className="cw-panel">
                <SectionHeading title="All 8 Providers — Bill-Shock Resilience Scorecard" />
                <div className="cw-table-wrap">
                  <table className="cw-table">
                    <thead>
                      <tr>
                        <th>Provider</th>
                        <th>Baseline / mo</th>
                        <th>Shock Bill / mo</th>
                        <th>Jump</th>
                        <th>Egress Share</th>
                        <th>Free Egress</th>
                        <th>Grade</th>
                        <th>Risk Insight</th>
                      </tr>
                    </thead>
                    <tbody>
                      {(shockData.providers || []).map((p) => (
                        <tr key={p.provider_id}>
                          <td>
                            <span
                              className="cw-provider-dot"
                              style={{ background: p.color }}
                            />
                            <strong>{p.provider_name}</strong>
                          </td>
                          <td>{formatUSD(p.baseline_monthly_cost)}</td>
                          <td>
                            <strong>{formatUSD(p.shock_monthly_cost)}</strong>
                          </td>
                          <td>
                            +{formatUSD(p.bill_increase_usd)} ({p.bill_multiplier}x)
                          </td>
                          <td>{p.egress_share_of_shock_percent}%</td>
                          <td>{p.free_egress_gb.toLocaleString()} GB</td>
                          <td>
                            <span
                              className={`cw-grade-badge ${
                                GRADE_CLASS[p.resilience_grade] || "grade-c"
                              }`}
                            >
                              {p.resilience_grade}
                            </span>
                          </td>
                          <td className="cw-risk-note">{p.risk_note}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </>
          )}
        </div>
      )}
    </div>
  );
}
