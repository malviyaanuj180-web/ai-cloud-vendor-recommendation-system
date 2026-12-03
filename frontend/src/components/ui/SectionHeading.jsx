export default function SectionHeading({ title, description }) {
  return (
    <div className="cw-section-heading">
      <h2>{title}</h2>
      {description && <p>{description}</p>}
    </div>
  );
}