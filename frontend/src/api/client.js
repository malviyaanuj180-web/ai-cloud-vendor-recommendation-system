// CloudWise API client — thin fetch wrapper around the v2 backend contract
// (see docs/API.md). All JSON is snake_case and passed through untouched.

export const API_URL = String(
  import.meta.env.VITE_API_URL || "http://localhost:8080"
).replace(/\/+$/, "");

export const TOKEN_KEY = "cloudwiseToken";
export const USER_KEY = "cloudwiseUser";
export const LOGOUT_EVENT = "cloudwise:logout";

/* ---------------- session helpers ---------------- */

export function getToken() {
  try {
    return localStorage.getItem(TOKEN_KEY) || null;
  } catch {
    return null;
  }
}

export function getStoredUser() {
  try {
    return JSON.parse(localStorage.getItem(USER_KEY)) || null;
  } catch {
    return null;
  }
}

export function saveSession(token, user) {
  if (token) localStorage.setItem(TOKEN_KEY, token);
  if (user) localStorage.setItem(USER_KEY, JSON.stringify(user));
}

export function clearSession() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
}

/* ---------------- errors ---------------- */

export class ApiError extends Error {
  constructor(message, { status = 0, fieldErrors = null, data = null } = {}) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.fieldErrors = fieldErrors;
    this.data = data;
    this.isNetworkError = status === 0;
  }
}

export const NETWORK_ERROR_MESSAGE =
  "Cannot reach the CloudWise server. The backend may be waking up — free hosting can take ~50 seconds. Please retry shortly.";

async function parseError(response) {
  let data = null;
  let text = "";
  try {
    text = await response.text();
    data = text ? JSON.parse(text) : null;
  } catch {
    data = null;
  }

  const fieldErrors =
    data && data.errors && typeof data.errors === "object" ? data.errors : null;

  const message =
    (data && (data.message || data.error)) ||
    (text && text.length < 300 ? text : "") ||
    `Request failed (${response.status})`;

  return new ApiError(message, { status: response.status, fieldErrors, data });
}

/* ---------------- core request ---------------- */

/**
 * @param {string} path  e.g. "/api/providers"
 * @param {object} opts
 * @param {string} [opts.method]
 * @param {any}    [opts.body]      JSON-serialisable body
 * @param {"none"|"optional"|"required"} [opts.auth]
 * @param {"json"|"text"|"none"} [opts.responseType]
 * @param {AbortSignal} [opts.signal]
 */
export async function request(
  path,
  { method = "GET", body, auth = "none", responseType = "json", signal } = {}
) {
  const headers = { Accept: responseType === "text" ? "text/plain, text/markdown, */*" : "application/json" };
  if (body !== undefined) headers["Content-Type"] = "application/json";

  const token = auth !== "none" ? getToken() : null;
  if (token) headers.Authorization = `Bearer ${token}`;

  let response;
  try {
    response = await fetch(`${API_URL}${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal,
    });
    // Retry once on transient Render gateway wake-up responses (502/503/504)
    if ([502, 503, 504].includes(response.status) && !signal?.aborted) {
      await new Promise((resolve) => setTimeout(resolve, 3000));
      response = await fetch(`${API_URL}${path}`, {
        method,
        headers,
        body: body !== undefined ? JSON.stringify(body) : undefined,
        signal,
      });
    }
  } catch (error) {
    if (error?.name === "AbortError") throw error;
    throw new ApiError(NETWORK_ERROR_MESSAGE, { status: 0 });
  }

  if (response.status === 401 && token) {
    // Token is invalid or expired: drop the session everywhere.
    clearSession();
    window.dispatchEvent(new CustomEvent(LOGOUT_EVENT, { detail: { reason: "expired" } }));

    // Public endpoints still work anonymously — retry once without the token.
    if (auth === "optional") {
      return request(path, { method, body, auth: "none", responseType, signal });
    }
  }

  if (!response.ok) throw await parseError(response);

  if (responseType === "none" || response.status === 204) return null;
  if (responseType === "text") return response.text();

  const text = await response.text();
  return text ? JSON.parse(text) : null;
}

/* ---------------- endpoint helpers ---------------- */

// Auth
export const register = ({ name, email, password }) =>
  request("/api/auth/register", { method: "POST", body: { name, email, password } });

export const login = ({ email, password }) =>
  request("/api/auth/login", { method: "POST", body: { email, password } });

export const me = () => request("/api/auth/me", { auth: "required" });

export const deleteAccount = (password) =>
  request("/api/auth/me", {
    method: "DELETE",
    body: { password },
    auth: "required",
    responseType: "none",
  });

// Catalog & Live Pricing Sync
export const getProviders = () => request("/api/providers");
export const getProviderPricingTable = () => request("/api/providers/pricing-table");
export const syncLivePricing = () =>
  request("/api/providers/sync", { method: "POST" });
export const getOptions = () => request("/api/meta/options");
export const getCurrencies = () => request("/api/meta/currencies");
export const health = () => request("/api/health");

// Recommendations & cost
export const recommend = (payload, opts = {}) =>
  request("/api/recommendations", { method: "POST", body: payload, auth: "optional", ...opts });

export const costEstimate = (payload) =>
  request("/api/cost-estimate", { method: "POST", body: payload, auth: "optional" });

export const getCostEstimateHistory = () =>
  request("/api/cost-estimate/history", { auth: "required" });

// Saved recommendations (DB-backed)
export const getSavedRecommendations = () =>
  request("/api/saved", { auth: "required" });

export const saveRecommendationApi = (payload) =>
  request("/api/saved", { method: "POST", body: payload, auth: "required" });

export const deleteSavedRecommendationApi = (id) =>
  request(`/api/saved/${encodeURIComponent(id)}`, {
    method: "DELETE",
    auth: "required",
    responseType: "none",
  });

// AI chat history (DB-backed)
export const getAiChatHistory = () =>
  request("/api/ai/chat", { auth: "required" });

export const clearAiChatHistory = () =>
  request("/api/ai/chat", { method: "DELETE", auth: "required", responseType: "none" });

// FinOps Lab (Multi-Cloud Split-Stack & Bill-Shock Simulator)
export const optimizeSplitStack = (payload) =>
  request("/api/finops/split-stack", { method: "POST", body: payload });

export const simulateBillShock = (payload) =>
  request("/api/finops/bill-shock", { method: "POST", body: payload });

// History (auth required)
export const getHistory = () => request("/api/history", { auth: "required" });

export const deleteHistory = (id) =>
  request(`/api/history/${encodeURIComponent(id)}`, {
    method: "DELETE",
    auth: "required",
    responseType: "none",
  });

export const clearHistory = () =>
  request("/api/history", { method: "DELETE", auth: "required", responseType: "none" });

export const getHistoryStats = () => request("/api/history/stats", { auth: "required" });

// AI architect
export const aiStatus = () => request("/api/ai/status");

export const aiArchitect = (prompt) =>
  request("/api/ai/architect", { method: "POST", body: { prompt }, auth: "optional" });

// Exports (text responses)
export const exportTerraform = (payload, provider) =>
  request("/api/export/terraform", {
    method: "POST",
    body: { ...payload, provider },
    auth: "optional",
    responseType: "text",
  });

export const exportReport = (payload) =>
  request("/api/export/report", {
    method: "POST",
    body: payload,
    auth: "optional",
    responseType: "text",
  });

/* ---------------- utils ---------------- */

export function downloadText(filename, text, mime = "text/plain") {
  const blob = new Blob([text], { type: `${mime};charset=utf-8` });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
