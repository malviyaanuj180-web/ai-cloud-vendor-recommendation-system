import { useState } from "react";
import { costEstimate as fetchCostEstimate } from "../../api/client.js";
import { COMMITMENTS, providerIdFromName } from "../../lib/options.js";
import { formatUSD, getActiveCurrency } from "../../lib/format.js";
import {
  PageHeading,
  SectionHeading,
  Field,
  ErrorState,
} from "../ui/index.js";

const PROVIDER_REGIONS = {
  AWS: [
    ["ap-south-1", "Mumbai, India"],
    ["ap-south-2", "Hyderabad, India"],
    ["us-east-1", "US East"],
  ],
  "Microsoft Azure": [
    ["centralindia", "Central India"],
    ["southindia", "South India"],
    ["eastus", "US East"],
  ],
  "Google Cloud": [
    ["asia-south1", "Mumbai, India"],
    ["asia-south2", "Delhi, India"],
    ["us-central1", "Iowa, US"],
  ],
  "Oracle Cloud": [
    ["ap-mumbai-1", "Mumbai, India"],
    ["ap-hyderabad-1", "Hyderabad, India"],
    ["us-ashburn-1", "US East"],
  ],
  "IBM Cloud": [
    ["in-che", "Chennai, India"],
    ["us-east", "US East"],
    ["eu-de", "Frankfurt, Europe"],
  ],
  DigitalOcean: [
    ["blr1", "Bangalore, India"],
    ["nyc1", "New York, US"],
    ["sgp1", "Singapore"],
  ],
  "Akamai Cloud": [
    ["ap-south", "Mumbai / Singapore"],
    ["us-east", "Newark, US"],
    ["eu-central", "Frankfurt, Europe"],
  ],
  "Alibaba Cloud": [
    ["ap-south-1", "Mumbai, India"],
    ["ap-southeast-1", "Singapore"],
    ["us-east-1", "US East"],
  ],
};

const INITIAL_COST_FORM = {
  provider: "AWS",
  region: "ap-south-1",
  commitment: "On-demand",
  cpu: "2",
  ram: "4",
  instances: "1",
  hoursPerDay: "24",
  storage: "50",
  storageType: "SSD",
  databaseType: "sql",
  databaseSize: "small",
  databaseStorage: "20",
  databaseBackupDays: "7",
  outboundGB: "50",
};

export default function CostEstimatorPage({ commitments = COMMITMENTS }) {
  const [form, setForm] = useState(INITIAL_COST_FORM);
  const [estimate, setEstimate] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const regionOptions = PROVIDER_REGIONS[form.provider] || PROVIDER_REGIONS.AWS;

  async function handleCalculate(event) {
    event?.preventDefault?.();
    setLoading(true);
    setError(null);

    try {
      const payload = {
        provider: providerIdFromName(form.provider) || form.provider,
        cpu: Number(form.cpu),
        ram: Number(form.ram),
        instances: Number(form.instances),
        hours_per_day: Number(form.hoursPerDay),
        storage: Number(form.storage),
        database_storage: Number(form.databaseStorage),
        outbound_gb: Number(form.outboundGB),
        commitment: form.commitment,
      };

      if (
        payload.cpu <= 0 ||
        payload.ram <= 0 ||
        payload.instances <= 0 ||
        payload.hours_per_day <= 0 ||
        payload.hours_per_day > 24 ||
        payload.storage < 0 ||
        payload.database_storage < 0 ||
        payload.outbound_gb < 0
      ) {
        throw new Error("Please enter valid resource values (hours/day must be 1–24).");
      }

      const response = await fetchCostEstimate(payload);
      setEstimate(response);
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }

  const breakdown = estimate?.breakdown || {};
  const discountAmount = Number(breakdown.discount || 0);

  return (
    <>
      <PageHeading
        eyebrow="COST PLANNING"
        title="Cloud cost estimator"
        description="Configure your infrastructure and commitment term to estimate monthly and annual cloud spend from the CloudWise pricing catalog."
      />

      <form className="cw-panel cw-form" onSubmit={handleCalculate}>
        <SectionHeading
          title="Cloud configuration"
          description="Choose your provider, region and commitment plan."
        />

        <div className="cw-form-grid">
          <Field label="Cloud provider">
            <select
              value={form.provider}
              onChange={(e) => {
                const provider = e.target.value;
                const nextRegions = PROVIDER_REGIONS[provider] || PROVIDER_REGIONS.AWS;
                setForm((old) => ({
                  ...old,
                  provider,
                  region: nextRegions[0][0],
                }));
                setEstimate(null);
              }}
            >
              <option value="AWS">Amazon Web Services (AWS)</option>
              <option value="Microsoft Azure">Microsoft Azure</option>
              <option value="Google Cloud">Google Cloud</option>
              <option value="Oracle Cloud">Oracle Cloud</option>
              <option value="IBM Cloud">IBM Cloud</option>
              <option value="DigitalOcean">DigitalOcean</option>
              <option value="Akamai Cloud">Akamai Cloud (Linode)</option>
              <option value="Alibaba Cloud">Alibaba Cloud</option>
            </select>
          </Field>

          <Field label="Region">
            <select
              value={form.region}
              onChange={(e) => setForm((old) => ({ ...old, region: e.target.value }))}
            >
              {regionOptions.map(([value, label]) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
            </select>
          </Field>

          <Field label="Commitment term">
            <select
              value={form.commitment}
              onChange={(e) => setForm((old) => ({ ...old, commitment: e.target.value }))}
            >
              {commitments.map((option) => (
                <option key={option} value={option}>
                  {option}
                </option>
              ))}
            </select>
          </Field>
        </div>

        <SectionHeading
          title="Compute resources"
          description="Specify virtual machine capacity and daily usage."
        />

        <div className="cw-form-grid">
          <Field label="CPU cores per instance">
            <input
              type="number"
              min="1"
              max="256"
              required
              value={form.cpu}
              onChange={(e) => setForm((old) => ({ ...old, cpu: e.target.value }))}
            />
          </Field>

          <Field label="RAM per instance (GB)">
            <input
              type="number"
              min="1"
              max="4096"
              required
              value={form.ram}
              onChange={(e) => setForm((old) => ({ ...old, ram: e.target.value }))}
            />
          </Field>

          <Field label="Number of instances">
            <input
              type="number"
              min="1"
              max="1000"
              required
              value={form.instances}
              onChange={(e) => setForm((old) => ({ ...old, instances: e.target.value }))}
            />
          </Field>

          <Field label="Running hours per day">
            <input
              type="number"
              min="1"
              max="24"
              required
              value={form.hoursPerDay}
              onChange={(e) => setForm((old) => ({ ...old, hoursPerDay: e.target.value }))}
            />
          </Field>
        </div>

        <SectionHeading
          title="Storage, database & network"
          description="Configure block storage, managed database size, and monthly outbound traffic."
        />

        <div className="cw-form-grid">
          <Field label="Storage capacity (GB)">
            <input
              type="number"
              min="0"
              required
              value={form.storage}
              onChange={(e) => setForm((old) => ({ ...old, storage: e.target.value }))}
            />
          </Field>

          <Field label="Storage type">
            <select
              value={form.storageType}
              onChange={(e) => setForm((old) => ({ ...old, storageType: e.target.value }))}
            >
              <option value="SSD">SSD</option>
              <option value="HDD">HDD</option>
            </select>
          </Field>

          <Field label="Database storage (GB)">
            <input
              type="number"
              min="0"
              required
              value={form.databaseStorage}
              onChange={(e) => setForm((old) => ({ ...old, databaseStorage: e.target.value }))}
            />
          </Field>

          <Field label="Outbound data transfer (GB/month)">
            <input
              type="number"
              min="0"
              required
              value={form.outboundGB}
              onChange={(e) => setForm((old) => ({ ...old, outboundGB: e.target.value }))}
            />
          </Field>
        </div>

        {error && <ErrorState error={error} onRetry={() => handleCalculate()} compact />}

        <button className="cw-button cw-primary" type="submit" disabled={loading}>
          {loading ? "Calculating cost estimate…" : "Calculate monthly cloud cost →"}
        </button>
      </form>

      {estimate && (
        <section className="cw-panel cw-form" style={{ marginTop: 22 }}>
          <SectionHeading
            title="Estimated cloud cost"
            description={`${estimate.provider_name || form.provider} · ${estimate.commitment || form.commitment} · ${form.region}`}
          />

          <div className="cw-form-grid" style={{ marginBottom: 18 }}>
            <article className="cw-stat-card">
              <p>Estimated monthly cost</p>
              <strong>{formatUSD(estimate.monthly_cost)}</strong>
              <span>{getActiveCurrency()} / month</span>
            </article>

            <article className="cw-stat-card">
              <p>Estimated annual cost</p>
              <strong>{formatUSD(estimate.annual_cost)}</strong>
              <span>{getActiveCurrency()} / year</span>
            </article>

            {discountAmount !== 0 && (
              <article className="cw-stat-card">
                <p>Commitment discount</p>
                <strong style={{ color: "#067647" }}>{formatUSD(discountAmount)}</strong>
                <span>{estimate.commitment} savings / month</span>
              </article>
            )}
          </div>

          <SectionHeading title="Monthly cost breakdown" />

          <div className="cw-form-grid">
            {[
              ["Compute (CPU)", breakdown.compute],
              ["Memory (RAM)", breakdown.memory],
              ["Storage", breakdown.storage],
              ["Managed Database", breakdown.database],
              ["Outbound Traffic", breakdown.outbound_traffic],
              ...(discountAmount !== 0 ? [["Commitment Discount", discountAmount]] : []),
            ].map(([label, amount]) => (
              <article className="cw-stat-card" key={label}>
                <p>{label}</p>
                <strong style={label === "Commitment Discount" ? { color: "#067647" } : undefined}>
                  {formatUSD(amount ?? 0)}
                </strong>
              </article>
            ))}
          </div>

          <p className="cw-muted" style={{ marginTop: 14 }}>
            {estimate.disclaimer ||
              "Estimates are based on CloudWise catalog rates and exclude taxes, support plans, and specialized licensing. Verify final pricing with the provider's calculator."}
          </p>
        </section>
      )}
    </>
  );
}
