export default function Stat({ icon, label, value, note }) {
  return (
    <article className="cw-stat-card">
      <div className="cw-stat-icon">{icon}</div>
      <p>{label}</p>
      <strong>{value}</strong>
      <span>{note}</span>
    </article>
  );
}