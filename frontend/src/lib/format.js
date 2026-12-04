export const DEFAULT_CURRENCIES = [
  { code: "USD", name: "US Dollar", symbol: "$", rate_from_usd: 1.0 },
  { code: "INR", name: "Indian Rupee", symbol: "₹", rate_from_usd: 84.5 },
  { code: "EUR", name: "Euro", symbol: "€", rate_from_usd: 0.92 },
  { code: "GBP", name: "British Pound", symbol: "£", rate_from_usd: 0.79 },
  { code: "AUD", name: "Australian Dollar", symbol: "A$", rate_from_usd: 1.54 },
  { code: "CAD", name: "Canadian Dollar", symbol: "C$", rate_from_usd: 1.39 },
  { code: "SGD", name: "Singapore Dollar", symbol: "S$", rate_from_usd: 1.34 },
  { code: "JPY", name: "Japanese Yen", symbol: "¥", rate_from_usd: 153.0 },
];

const STORAGE_KEY = "cloudwiseCurrency";

let catalog = DEFAULT_CURRENCIES;
let activeCode = (() => {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved && DEFAULT_CURRENCIES.some((c) => c.code === saved)) {
      return saved;
    }
  } catch {
    // ignore storage errors (SSR / tests)
  }
  return "USD";
})();

export function setCurrencyCatalog(currencies) {
  if (Array.isArray(currencies) && currencies.length > 0) {
    catalog = currencies;
  }
}

export function getCurrencyCatalog() {
  return catalog;
}

export function getActiveCurrency() {
  return activeCode;
}

export function setActiveCurrency(code) {
  const upper = String(code || "USD").toUpperCase();
  if (catalog.some((c) => c.code === upper)) {
    activeCode = upper;
    try {
      localStorage.setItem(STORAGE_KEY, upper);
    } catch {
      // ignore
    }
  }
  return activeCode;
}

export function getCurrencyInfo(code = activeCode) {
  return catalog.find((c) => c.code === code) || catalog[0];
}

export function convertFromUsd(usdAmount, code = activeCode) {
  const num = Number(usdAmount);
  if (!Number.isFinite(num)) return 0;
  const info = getCurrencyInfo(code);
  const converted = num * (Number(info.rate_from_usd) || 1);
  return info.code === "JPY" ? Math.round(converted) : Math.round(converted * 100) / 100;
}

/** Formats a value that is ALREADY converted into the target currency. */
export function formatConverted(value, { digits, code = activeCode } = {}) {
  const number = Number(value);
  if (!Number.isFinite(number)) return "—";
  const info = getCurrencyInfo(code);
  const maxDigits = digits ?? (info.code === "JPY" || info.code === "INR" ? 0 : 2);
  const locale = info.code === "INR" ? "en-IN" : "en-US";
  const sign = number < 0 ? "-" : "";
  return `${sign}${info.symbol}${Math.abs(number).toLocaleString(locale, {
    maximumFractionDigits: maxDigits,
    minimumFractionDigits: 0,
  })}`;
}

/** Converts a USD amount from the API into the user's selected display currency and formats it. */
export function formatUSD(usdValue, opts = {}) {
  const number = Number(usdValue);
  if (!Number.isFinite(number)) return "—";
  const converted = convertFromUsd(number, opts.code);
  return formatConverted(converted, opts);
}

export function formatDate(value) {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);
  return date.toLocaleString(undefined, {
    year: "numeric",
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

export function titleCase(key) {
  return String(key)
    .replace(/_/g, " ")
    .replace(/\b\w/g, (char) => char.toUpperCase());
}

/** Fallback palette when a provider colour is missing */
export const CHART_COLORS = [
  "#315be8",
  "#10b981",
  "#f59e0b",
  "#ef4444",
  "#8b5cf6",
  "#06b6d4",
  "#ec4899",
  "#64748b",
];
