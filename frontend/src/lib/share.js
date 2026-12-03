// Share links: encode a recommendation request as base64url JSON in ?share=

const SHARE_KEYS = [
  "workload",
  "budget",
  "cpu",
  "ram",
  "storage",
  "traffic",
  "priority",
  "region",
  "commitment",
  "growth_rate_percent",
  "weights",
];

const WEIGHT_KEYS = ["budget", "workload", "scalability", "reliability", "priority"];

function bytesToBase64(bytes) {
  let binary = "";
  bytes.forEach((byte) => {
    binary += String.fromCharCode(byte);
  });
  return btoa(binary);
}

function base64ToBytes(base64) {
  const binary = atob(base64);
  return Uint8Array.from(binary, (char) => char.charCodeAt(0));
}

export function toBase64Url(text) {
  return bytesToBase64(new TextEncoder().encode(text))
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");
}

export function fromBase64Url(value) {
  const base64 = value.replace(/-/g, "+").replace(/_/g, "/");
  const padded = base64 + "=".repeat((4 - (base64.length % 4)) % 4);
  return new TextDecoder().decode(base64ToBytes(padded));
}

function pickRequest(source) {
  const result = {};
  SHARE_KEYS.forEach((key) => {
    if (source[key] === undefined || source[key] === null || source[key] === "") return;
    if (key === "weights") {
      if (typeof source.weights !== "object") return;
      const weights = {};
      WEIGHT_KEYS.forEach((weightKey) => {
        const value = Number(source.weights[weightKey]);
        if (Number.isFinite(value) && value >= 0) weights[weightKey] = value;
      });
      if (Object.keys(weights).length) result.weights = weights;
      return;
    }
    result[key] = source[key];
  });
  return result;
}

/** Encode a recommendation request into a URL-safe string. */
export function encodeShare(requestPayload) {
  return toBase64Url(JSON.stringify(pickRequest(requestPayload || {})));
}

/** Decode a ?share= value. Returns a sanitised request object, or null if invalid. */
export function decodeShare(value) {
  if (!value || typeof value !== "string") return null;
  try {
    const parsed = JSON.parse(fromBase64Url(value.trim()));
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) return null;
    const picked = pickRequest(parsed);
    if (typeof picked.workload !== "string") return null;
    ["budget", "cpu", "ram", "storage", "growth_rate_percent"].forEach((key) => {
      if (picked[key] !== undefined) {
        const numberValue = Number(picked[key]);
        if (Number.isFinite(numberValue)) picked[key] = numberValue;
        else delete picked[key];
      }
    });
    return picked;
  } catch {
    return null;
  }
}

export function buildShareUrl(requestPayload, origin = window.location.origin) {
  return `${origin}/dashboard?share=${encodeShare(requestPayload)}`;
}
