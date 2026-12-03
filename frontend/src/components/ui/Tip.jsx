export default function Tip({ title, text }) {
  return (
    <div className="cw-tip">
      <span>✓</span>
      <div>
        <strong>{title}</strong>
        <p>{text}</p>
      </div>
    </div>
  );
}