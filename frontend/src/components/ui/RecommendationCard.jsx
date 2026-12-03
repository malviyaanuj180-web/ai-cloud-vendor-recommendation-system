import { formatUSD } from "../../lib/format.js";

export default function RecommendationCard({ item, onSave, onSetup }) {
  const name = item.provider || item.provider_name || item.name || "Cloud option";
  const cost = item.monthly_cost ?? item.estimated_cost ?? null;
  const description =
    item.description || item.reason || item.service || "Recommended cloud configuration.";

  return (
    <article className="cw-provider-card cw-recommendation-card">
      <span className="cw-result-tag">{item.role || "CLOUD RECOMMENDATION"}</span>

      <h3>{name}</h3>
      <p>{description}</p>

      <div className="cw-result-cost">
        {cost != null ? `Estimated cost: ${formatUSD(cost)}/month` : "Cost estimate unavailable"}
      </div>

      {item.instance_type && <p>Instance: {item.instance_type}</p>}
      {item.region && <p>Region: {item.region}</p>}

      <button type="button" className="cw-button cw-primary" onClick={onSetup}>
        See setup steps →
      </button>

      <button type="button" className="cw-button cw-outline" onClick={onSave}>
        Save recommendation
      </button>
    </article>
  );
}
