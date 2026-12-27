const STATUS_STYLES = {
  verified: 'bg-emerald-500/15 text-emerald-300 ring-emerald-400/30',
  completed: 'bg-emerald-500/15 text-emerald-300 ring-emerald-400/30',
  active: 'bg-emerald-500/15 text-emerald-300 ring-emerald-400/30',
  approved: 'bg-emerald-500/15 text-emerald-300 ring-emerald-400/30',
  resolved: 'bg-emerald-500/15 text-emerald-300 ring-emerald-400/30',
  pending: 'bg-amber-500/15 text-amber-300 ring-amber-400/30',
  pending_institution_approval: 'bg-amber-500/15 text-amber-300 ring-amber-400/30',
  processing: 'bg-amber-500/15 text-amber-300 ring-amber-400/30',
  failed: 'bg-red-500/15 text-red-300 ring-red-400/30',
  quarantined: 'bg-red-500/15 text-red-300 ring-red-400/30',
  rejected: 'bg-red-500/15 text-red-300 ring-red-400/30',
  revoked: 'bg-red-500/15 text-red-300 ring-red-400/30',
  inactive: 'bg-white/10 text-slate-300 ring-white/15',
};

/**
 * Color-coded status pill for verification, enrollment, batch, and consent states.
 */
export default function StatusBadge({ status = 'inactive', label, className = '' }) {
  const normalized = String(status).trim().toLowerCase();
  const styleClass = STATUS_STYLES[normalized] || STATUS_STYLES.inactive;

  return (
    <span
      className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-[11px] font-semibold ring-1 ${styleClass} ${className}`}
    >
      {label || status}
    </span>
  );
}
