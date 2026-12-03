import "./ui.css";

/** Shimmering placeholder block. */
export function Skeleton({ width = "100%", height = 16, radius = 8, className = "" }) {
  return (
    <span
      className={`cw-skeleton ${className}`}
      style={{ width, height, borderRadius: radius }}
      aria-hidden="true"
    />
  );
}

/** A card-shaped group of skeleton lines. */
export function SkeletonCard({ lines = 3, height = 120 }) {
  return (
    <div className="cw-panel cw-skeleton-card" aria-hidden="true">
      <Skeleton width="45%" height={18} />
      <Skeleton height={height} radius={10} />
      {Array.from({ length: lines }, (_, index) => (
        <Skeleton key={index} width={`${90 - index * 15}%`} height={12} />
      ))}
    </div>
  );
}

/** Grid of skeleton cards with an accessible loading label. */
export default function LoadingSkeleton({ cards = 3, label = "Loading…", height = 120 }) {
  return (
    <div className="cw-skeleton-grid" role="status" aria-live="polite">
      <span className="cw-visually-hidden">{label}</span>
      {Array.from({ length: cards }, (_, index) => (
        <SkeletonCard key={index} height={height} />
      ))}
    </div>
  );
}
