export default function ActionCard({ icon, title, description, action, onClick }) {
  return (
    <article className="cw-panel cw-action-card">
      <div className="cw-action-icon">{icon}</div>
      <h3>{title}</h3>
      <p>{description}</p>

      <button type="button" className="cw-text-button" onClick={onClick}>
        {action} →
      </button>
    </article>
  );
}