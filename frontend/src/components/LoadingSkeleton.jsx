/**
 * Animated pulse placeholder for loading card grids and data tables.
 */
export default function LoadingSkeleton({
  variant = 'cards',
  count = 3,
  rows = 5,
  columns = 4,
  className = '',
}) {
  if (variant === 'table') {
    return (
      <div
        className={`animate-pulse overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm ${className}`}
        aria-busy="true"
        aria-label="Loading table data"
      >
        <div className="border-b border-slate-200 bg-slate-50 px-4 py-3">
          <div className="grid gap-4" style={{ gridTemplateColumns: `repeat(${columns}, minmax(0, 1fr))` }}>
            {Array.from({ length: columns }).map((_, index) => (
              <div key={index} className="h-3 rounded bg-slate-200" />
            ))}
          </div>
        </div>
        <div className="divide-y divide-slate-100 px-4">
          {Array.from({ length: rows }).map((_, rowIndex) => (
            <div
              key={rowIndex}
              className="grid gap-4 py-3.5"
              style={{ gridTemplateColumns: `repeat(${columns}, minmax(0, 1fr))` }}
            >
              {Array.from({ length: columns }).map((__, colIndex) => (
                <div key={colIndex} className="h-3.5 rounded bg-slate-200/80" />
              ))}
            </div>
          ))}
        </div>
      </div>
    );
  }

  return (
    <div
      className={`grid gap-4 md:grid-cols-3 ${className}`}
      aria-busy="true"
      aria-label="Loading content"
    >
      {Array.from({ length: count }).map((_, index) => (
        <div
          key={index}
          className="animate-pulse rounded-xl border border-slate-200 bg-white p-5 shadow-sm"
        >
          <div className="h-3 w-1/3 rounded bg-slate-200" />
          <div className="mt-3 h-7 w-1/2 rounded bg-slate-200" />
          <div className="mt-4 h-3 w-2/3 rounded bg-slate-100" />
        </div>
      ))}
    </div>
  );
}
