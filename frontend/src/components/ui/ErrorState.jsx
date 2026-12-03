import { RefreshCw, WifiOff, AlertTriangle } from "lucide-react";
import "./ui.css";

/**
 * Friendly error panel. Network errors (status 0) get a "backend is waking up"
 * hint, since the free hosting tier can take ~50 s to cold-start.
 */
export default function ErrorState({ error, onRetry, compact = false }) {
  if (!error) return null;

  const message = typeof error === "string" ? error : error.message;
  const isNetwork = typeof error === "object" && (error.isNetworkError || error.status === 0);

  return (
    <div className={`cw-error-state ${compact ? "is-compact" : ""}`} role="alert">
      <span className="cw-error-state-icon">
        {isNetwork ? <WifiOff size={20} /> : <AlertTriangle size={20} />}
      </span>

      <div className="cw-error-state-body">
        <strong>{isNetwork ? "Backend is waking up" : "Something went wrong"}</strong>
        <p>
          {isNetwork
            ? "We couldn't reach the CloudWise server. Free hosting can take ~50 seconds to start after a period of inactivity — please retry in a moment."
            : message}
        </p>
      </div>

      {onRetry && (
        <button type="button" className="cw-button cw-outline" onClick={onRetry}>
          <RefreshCw size={15} /> Retry
        </button>
      )}
    </div>
  );
}
