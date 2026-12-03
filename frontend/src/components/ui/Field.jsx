export default function Field({ label, children, error, hint }) {
  return (
    <label className={`cw-field ${error ? "cw-field-invalid" : ""}`}>
      <span>{label}</span>
      {children}
      {hint && !error && <small className="cw-field-hint">{hint}</small>}
      {error && <small className="cw-field-error">{error}</small>}
    </label>
  );
}