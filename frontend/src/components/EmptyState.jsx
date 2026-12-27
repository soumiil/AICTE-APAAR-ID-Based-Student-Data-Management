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
      className={`flex flex-col items-center justify-center rounded-xl border border-dashed border-white/15 bg-white/[0.04] px-6 py-10 text-center backdrop-blur-md ${className}`}
    >
      <div className="flex h-12 w-12 items-center justify-center rounded-full bg-white/10 text-slate-300 ring-1 ring-white/10">
        <Icon className="h-6 w-6" />
      </div>
      <h3 className="mt-3 text-sm font-bold text-white">{title}</h3>
      {subtitle && <p className="mt-1 max-w-md text-xs text-slate-400">{subtitle}</p>}
      {actionLabel && onAction && (
        <button
          type="button"
          onClick={onAction}
          className="mt-4 inline-flex items-center rounded-lg bg-blue-600 px-4 py-2 text-xs font-semibold text-white transition hover:bg-blue-500"
        >
          {actionLabel}
        </button>
      )}
    </div>
  );
}
