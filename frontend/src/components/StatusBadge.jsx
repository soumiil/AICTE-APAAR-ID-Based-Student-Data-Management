const STATUS_STYLES = {
  verified: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
  completed: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
  active: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
  approved: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
  resolved: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
  pending: 'bg-amber-50 text-amber-800 ring-amber-200',
  pending_institution_approval: 'bg-amber-50 text-amber-800 ring-amber-200',
  processing: 'bg-amber-50 text-amber-800 ring-amber-200',
  failed: 'bg-red-50 text-red-700 ring-red-200',
  quarantined: 'bg-red-50 text-red-700 ring-red-200',
  rejected: 'bg-red-50 text-red-700 ring-red-200',
  revoked: 'bg-red-50 text-red-700 ring-red-200',
  inactive: 'bg-slate-100 text-slate-600 ring-slate-200',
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
