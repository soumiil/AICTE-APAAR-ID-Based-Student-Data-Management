import { Inbox } from 'lucide-react';

/**
 * Reusable empty-state card with an icon, title, subtitle, and optional action button.
 */
export default function EmptyState({
  icon: Icon = Inbox,
  title,
  subtitle,
  actionLabel,
  onAction,
  className = '',
}) {
  return (
    <div
      className={`flex flex-col items-center justify-center rounded-xl border border-dashed border-slate-300 bg-white px-6 py-10 text-center shadow-sm ${className}`}
    >
      <div className="flex h-12 w-12 items-center justify-center rounded-full bg-slate-100 text-slate-500">
        <Icon className="h-6 w-6" />
      </div>
      <h3 className="mt-3 text-sm font-bold text-slate-900">{title}</h3>
      {subtitle && <p className="mt-1 max-w-md text-xs text-slate-500">{subtitle}</p>}
      {actionLabel && onAction && (
        <button
          type="button"
          onClick={onAction}
          className="mt-4 inline-flex items-center rounded-lg bg-aicte-navy px-4 py-2 text-xs font-semibold text-white transition hover:bg-blue-900"
        >
          {actionLabel}
        </button>
      )}
    </div>
  );
}
