export default function PageHeading({ eyebrow, title, description, action }) {
  return (
    <div className="cw-page-heading">
      <div>
        {eyebrow && <p className="cw-eyebrow">{eyebrow}</p>}
        {title && <h1>{title}</h1>}
        {description && <p>{description}</p>}
      </div>
      {action}
    </div>
  );
}