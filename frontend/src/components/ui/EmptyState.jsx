export default function EmptyState({
  icon,
  title,
  description,
  action,
  actionLabel = "Explore recommendations →",
}) {
  return (
    <div className="cw-panel cw-empty">
      {icon && <span>{icon}</span>}
      <h2>{title}</h2>
      <p>{description}</p>

      {action && (
        <button type="button" className="cw-button cw-primary" onClick={action}>
          {actionLabel}
        </button>
      )}
    </div>
  );
}