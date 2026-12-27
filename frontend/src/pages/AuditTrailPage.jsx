import { useEffect, useState } from 'react';
import {
  ShieldCheck,
  AlertTriangle,
  RefreshCw,
  CheckCircle2,
  Link2,
  Filter,
  FileSearch,
} from 'lucide-react';
import { auditApi } from '../api/auditApi';
import { useAuth } from '../context/AuthContext';
import EmptyState from '../components/EmptyState';
import LoadingSkeleton from '../components/LoadingSkeleton';
import { PAGINATION } from '../utils/constants';

/**
 * Displays the immutable SHA-256 hash-chained audit ledger with filtering,
 * pagination, and super-admin chain integrity verification.
 */
export default function AuditTrailPage() {
  const { user } = useAuth();
  const isSuperAdmin = user?.role === 'SUPER_ADMIN';

  const [logs, setLogs] = useState([]);
  const [page, setPage] = useState(PAGINATION.DEFAULT_PAGE);
  const [totalPages, setTotalPages] = useState(0);
  const [actionFilter, setActionFilter] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [verifying, setVerifying] = useState(false);
  const [verificationResult, setVerificationResult] = useState(null);

  const fetchLogs = async (targetPage = page, targetAction = actionFilter) => {
    setLoading(true);
    setError('');
    try {
      if (!isSuperAdmin && !user?.institutionId) {
        setLogs([]);
        setTotalPages(0);
        setError('Institution context is missing for this account.');
        return;
      }
      const response = isSuperAdmin
        ? await auditApi.getAllLogs({
            actionType: targetAction,
            page: targetPage,
            size: PAGINATION.AUDIT_PAGE_SIZE,
          })
        : await auditApi.getInstitutionLogs({
            institutionId: user.institutionId,
            actionType: targetAction,
            page: targetPage,
            size: PAGINATION.AUDIT_PAGE_SIZE,
          });
      setLogs(response.data?.content || []);
      setTotalPages(response.data?.totalPages || 0);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Failed to load audit logs');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchLogs(PAGINATION.DEFAULT_PAGE, '');
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user?.role]);

  const handleVerifyChain = async () => {
    setVerifying(true);
    setError('');
    try {
      const response = await auditApi.verifyChain();
      setVerificationResult(response.data);
      fetchLogs(page, actionFilter);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Chain verification failed');
    } finally {
      setVerifying(false);
    }
  };

  const handleFilterSubmit = (event) => {
    event.preventDefault();
    setPage(PAGINATION.DEFAULT_PAGE);
    fetchLogs(PAGINATION.DEFAULT_PAGE, actionFilter);
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-xl font-bold text-white">
            Immutable SHA-256 Hash-Chained Audit Ledger
          </h1>
          <p className="text-sm text-slate-400">
            Every record links to its predecessor via{' '}
            <code className="rounded bg-white/10 px-1.5 py-0.5 text-xs text-blue-200">
              SHA-256(previous_hash | canonical_fields)
            </code>
          </p>
        </div>

        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={() => fetchLogs(page, actionFilter)}
            aria-label="Refresh audit logs"
            className="inline-flex items-center gap-1.5 rounded-lg border border-white/15 bg-white/10 px-3.5 py-2 text-xs font-semibold text-slate-200 transition hover:bg-white/15 hover:text-white"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Refresh
          </button>

          {isSuperAdmin && (
            <button
              type="button"
              disabled={verifying}
              onClick={handleVerifyChain}
              className="inline-flex items-center gap-2 rounded-lg bg-aicte-emerald px-4 py-2 text-xs font-semibold text-white shadow transition hover:bg-emerald-600 disabled:opacity-60"
            >
              <ShieldCheck className="h-4 w-4" />
              {verifying ? 'Verifying Chain...' : 'Verify Hash Chain Integrity'}
            </button>
          )}
        </div>
      </div>

      {verificationResult && (
        <div
          className={`flex items-start gap-3 rounded-xl p-4 ring-1 backdrop-blur-md ${
            verificationResult.intact
              ? 'bg-emerald-500/15 text-emerald-200 ring-emerald-400/30'
              : 'bg-red-500/15 text-red-200 ring-red-400/30'
          }`}
        >
          {verificationResult.intact ? (
            <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-emerald-400" />
          ) : (
            <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-red-400" />
          )}
          <div className="text-sm">
            <p className="font-bold text-white">
              {verificationResult.intact
                ? 'Hash Chain Integrity Verified'
                : `Tampering / Break Detected at Sequence #${verificationResult.brokenAtSequence}`}
            </p>
            <p className="mt-0.5 text-xs">
              {verificationResult.message} (Range: #{verificationResult.fromSequence} to #
              {verificationResult.toSequence})
            </p>
          </div>
        </div>
      )}

      {isSuperAdmin && (
        <form onSubmit={handleFilterSubmit} className="flex flex-wrap items-center gap-3">
          <div className="relative flex-1 min-w-[240px] max-w-sm">
            <Filter className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <input
              type="text"
              value={actionFilter}
              onChange={(event) => setActionFilter(event.target.value)}
              placeholder="Filter by actionType (e.g. MFA_VERIFIED_LOGIN)"
              className="glass-input w-full rounded-lg py-2 pl-9 pr-3 text-xs"
            />
          </div>
          <button
            type="submit"
            className="rounded-lg bg-blue-600 px-4 py-2 text-xs font-semibold text-white transition hover:bg-blue-500"
          >
            Apply Filter
          </button>
          {actionFilter && (
            <button
              type="button"
              onClick={() => {
                setActionFilter('');
                setPage(PAGINATION.DEFAULT_PAGE);
                fetchLogs(PAGINATION.DEFAULT_PAGE, '');
              }}
              className="text-xs font-semibold text-slate-300 hover:text-white hover:underline"
            >
              Clear
            </button>
          )}
        </form>
      )}

      {error && (
        <div className="rounded-lg bg-red-500/15 p-3 text-xs text-red-200 ring-1 ring-red-400/30">
          {error}
        </div>
      )}

      {loading ? (
        <LoadingSkeleton variant="table" rows={6} columns={7} />
      ) : logs.length === 0 ? (
        <EmptyState
          icon={FileSearch}
          title="No audit records found"
          subtitle="Try clearing your action filter or refreshing the immutable audit ledger."
        />
      ) : (
        <div className="glass-table-wrap overflow-hidden rounded-xl">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-white/10 text-left text-xs">
              <thead className="bg-white/[0.05] font-semibold uppercase tracking-wider text-slate-300">
                <tr>
                  <th className="px-4 py-3">Seq #</th>
                  <th className="px-4 py-3">Timestamp</th>
                  <th className="px-4 py-3">Action</th>
                  <th className="px-4 py-3">Actor / Role</th>
                  <th className="px-4 py-3">Entity</th>
                  <th className="px-4 py-3">Summary</th>
                  <th className="px-4 py-3">Hash Chain Link</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/10">
                {logs.map((entry) => (
                  <tr key={entry.id} className="hover:bg-white/[0.04]">
                    <td className="px-4 py-3 font-mono font-bold text-white">
                      #{entry.sequenceNumber}
                    </td>
                    <td className="whitespace-nowrap px-4 py-3 text-slate-300">
                      {new Date(entry.timestamp).toLocaleString()}
                    </td>
                    <td className="px-4 py-3">
                      <span className="inline-flex rounded-md bg-blue-500/20 px-2 py-0.5 font-mono text-[11px] font-semibold text-blue-300 ring-1 ring-blue-400/30">
                        {entry.actionType}
                      </span>
                    </td>
                    <td className="px-4 py-3">
                      <p className="font-medium text-white">{entry.actorEmail || 'SYSTEM'}</p>
                      <p className="text-[11px] text-slate-400">{entry.actorRole}</p>
                    </td>
                    <td className="px-4 py-3">
                      <p className="font-semibold text-slate-200">{entry.entityType}</p>
                      <p className="max-w-[130px] truncate font-mono text-[11px] text-slate-400">
                        {entry.entityId}
                      </p>
                    </td>
                    <td className="max-w-xs px-4 py-3 text-slate-300">{entry.payloadSummary}</td>
                    <td className="px-4 py-3 font-mono text-[10px] text-slate-400">
                      <div className="flex items-center gap-1 text-slate-400">
                        <Link2 className="h-3 w-3" />
                        <span>prev: {entry.previousHash?.slice(0, 12)}…</span>
                      </div>
                      <div className="font-semibold text-emerald-300">
                        curr: {entry.currentHash?.slice(0, 12)}…
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {totalPages > 1 && (
            <div className="flex items-center justify-between border-t border-white/10 bg-white/[0.04] px-4 py-3 text-xs">
              <span className="text-slate-300">
                Page {page + 1} of {totalPages}
              </span>
              <div className="flex gap-2">
                <button
                  type="button"
                  disabled={page === 0}
                  aria-label="Previous audit page"
                  onClick={() => {
                    const previousPage = page - 1;
                    setPage(previousPage);
                    fetchLogs(previousPage, actionFilter);
                  }}
                  className="rounded border border-white/15 bg-white/10 px-3 py-1 font-semibold text-slate-200 transition hover:bg-white/20 disabled:opacity-40"
                >
                  Previous
                </button>
                <button
                  type="button"
                  disabled={page + 1 >= totalPages}
                  aria-label="Next audit page"
                  onClick={() => {
                    const nextPage = page + 1;
                    setPage(nextPage);
                    fetchLogs(nextPage, actionFilter);
                  }}
                  className="rounded border border-white/15 bg-white/10 px-3 py-1 font-semibold text-slate-200 transition hover:bg-white/20 disabled:opacity-40"
                >
                  Next
                </button>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
