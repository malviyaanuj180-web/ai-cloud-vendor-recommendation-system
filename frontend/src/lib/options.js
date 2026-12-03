// Shared option lists (mirrors GET /api/meta/options; used as offline fallback)

export const WORKLOADS = [
  "Web Application",
  "Mobile Application",
  "Machine Learning",
  "Data Analytics",
  "Database",
  "Development & Testing",
  "Storage & Backup",
];
export const TRAFFIC = ["Low", "Medium", "High", "Very High"];
export const PRIORITIES = ["Balanced", "Lowest Cost", "Performance", "Scalability", "Reliability"];
export const REGIONS = ["Global", "India", "North America", "Europe", "Asia Pacific"];
export const COMMITMENTS = ["On-demand", "1-year", "3-year"];

export const DEFAULT_OPTIONS = {
  workloads: WORKLOADS,
  traffic: TRAFFIC,
  priorities: PRIORITIES,
  regions: REGIONS,
  commitments: COMMITMENTS,
};

export const DEFAULT_WEIGHTS = {
  budget: 30,
  workload: 30,
  scalability: 15,
  reliability: 15,
  priority: 10,
};

export const WEIGHT_LABELS = {
  budget: "Budget fit",
  workload: "Workload fit",
  scalability: "Scalability",
  reliability: "Reliability",
  priority: "Priority fit",
};

export const BREAKDOWN_LABELS = {
  budget_compatibility: "Budget",
  workload_fit: "Workload",
  scalability: "Scalability",
  reliability: "Reliability",
  priority_fit: "Priority",
};

export const INITIAL_REC_FORM = {
  workload: "Web Application",
  budget: "100",
  cpu: "2",
  ram: "4",
  storage: "50",
  traffic: "Medium",
  priority: "Balanced",
  region: "Global",
  commitment: "On-demand",
  growth_rate_percent: "5",
};

/** Display name used by the cost estimator → backend provider id */
export const PROVIDER_NAME_TO_ID = {
  AWS: "aws",
  "Amazon Web Services": "aws",
  "Microsoft Azure": "azure",
  Azure: "azure",
  "Google Cloud": "gcp",
  "Oracle Cloud": "oci",
  "IBM Cloud": "ibm",
  DigitalOcean: "digitalocean",
  "Akamai Cloud": "linode",
  Linode: "linode",
  "Alibaba Cloud": "alibaba",
};

export function providerIdFromName(name) {
  if (!name) return null;
  return PROVIDER_NAME_TO_ID[name] || String(name).toLowerCase();
}

/** Turn form state (strings) into the API request payload. */
export function buildRecommendationRequest(form, weights) {
  const payload = {
    workload: form.workload,
    budget: Number(form.budget),
    cpu: Number(form.cpu),
    ram: Number(form.ram),
    storage: Number(form.storage),
    traffic: form.traffic,
    priority: form.priority,
    region: form.region || "Global",
    commitment: form.commitment || "On-demand",
  };
  const growth = Number(form.growth_rate_percent);
  if (form.growth_rate_percent !== "" && Number.isFinite(growth)) {
    payload.growth_rate_percent = growth;
  }
  if (weights) payload.weights = { ...weights };
  return payload;
}

/** Turn an API request / requirements / history row into form state. */
export function requestToForm(source = {}) {
  const pick = (key) =>
    source[key] === undefined || source[key] === null ? INITIAL_REC_FORM[key] : String(source[key]);
  return {
    workload: pick("workload"),
    budget: pick("budget"),
    cpu: pick("cpu"),
    ram: pick("ram"),
    storage: pick("storage"),
    traffic: pick("traffic"),
    priority: pick("priority"),
    region: pick("region"),
    commitment: pick("commitment"),
    growth_rate_percent: pick("growth_rate_percent"),
  };
}

export function validateRecommendationRequest(payload) {
  if (!Number.isFinite(payload.budget) || payload.budget <= 0) return "Budget must be greater than 0.";
  if (!Number.isInteger(payload.cpu) || payload.cpu < 1 || payload.cpu > 256)
    return "CPU cores must be a whole number between 1 and 256.";
  if (!Number.isInteger(payload.ram) || payload.ram < 1) return "RAM must be a whole number of GB (≥ 1).";
  if (!Number.isInteger(payload.storage) || payload.storage < 1)
    return "Storage must be a whole number of GB (≥ 1).";
  return "";
}
