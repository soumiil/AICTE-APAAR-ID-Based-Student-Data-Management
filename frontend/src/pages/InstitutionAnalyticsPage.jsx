import { useEffect, useState } from 'react';
import {
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  Legend,
  ResponsiveContainer,
} from 'recharts';
import { Activity, AlertTriangle, BarChart3, CheckCircle2, Clock } from 'lucide-react';
import { analyticsApi } from '../api/analyticsApi';
import { institutionApi } from '../api/institutionApi';
import { useAuth } from '../context/AuthContext';
import EmptyState from '../components/EmptyState';
import LoadingSkeleton from '../components/LoadingSkeleton';
import { DEFAULT_ACADEMIC_YEAR } from '../utils/constants';

/**
 * Institution-level analytics dashboard displaying seat-fill progress,
 * quota utilization charts, and validation rule error breakdowns.
 */
export default function InstitutionAnalyticsPage() {
  const { user } = useAuth();
  const [institutions, setInstitutions] = useState([]);
  const [selectedInstId, setSelectedInstId] = useState(user?.institutionId || '');
  const [dashboard, setDashboard] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    institutionApi.listInstitutions().then((response) => {
      const list = response.data || [];
      setInstitutions(list);
      if (!selectedInstId && list.length > 0) {
        setSelectedInstId(user?.institutionId || list[0].id);
      }
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (!selectedInstId) return;
    setError('');
    setLoading(true);
    analyticsApi
      .getInstitutionDashboard(selectedInstId, DEFAULT_ACADEMIC_YEAR)
      .then((response) => setDashboard(response.data))
      .catch((requestError) =>
        setError(requestError.response?.data?.message || 'Failed to load institution analytics')
      )
      .finally(() => setLoading(false));
  }, [selectedInstId]);

  const errorChartData = dashboard
    ? Object.entries(dashboard.errorCodeBreakdown || {}).map(([rule, count]) => ({ rule, count }))
    : [];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-xl font-bold text-white">Institution Seat-Fill & Compliance Dashboard</h1>
          <p className="text-sm text-slate-400">
            Real-time quota utilization across General, Supernumerary (TFW/EWS/PMSSS), and Foreign (NRI/OCI/FN) seats.
          </p>
        </div>
        <select
          disabled={user?.role === 'COLLEGE_ADMINISTRATION'}
          value={selectedInstId}
          onChange={(event) => setSelectedInstId(event.target.value)}
          className="glass-input rounded-lg px-3 py-2 text-xs font-semibold disabled:opacity-60"
        >
          {institutions.map((institution) => (
            <option key={institution.id} value={institution.id}>
              {institution.name}
            </option>
          ))}
        </select>
      </div>

      {error && (
        <div className="rounded-lg bg-red-500/15 p-3 text-xs text-red-200 ring-1 ring-red-400/30">{error}</div>
      )}

      {loading && (
        <div className="space-y-6">
          <LoadingSkeleton variant="cards" count={4} className="md:grid-cols-4" />
          <LoadingSkeleton variant="cards" count={2} className="md:grid-cols-2" />
        </div>
      )}

      {!loading && !dashboard && !error && (
        <EmptyState
          icon={BarChart3}
          title="No institution analytics available"
          subtitle="Select an AICTE institution to inspect seat-fill rates, quota utilization, and validation rule errors."
        />
      )}

      {!loading && dashboard && (
        <>
          <div className="grid gap-4 md:grid-cols-4">
            <div className="glass-card rounded-xl p-4">
              <p className="text-xs font-medium text-slate-400">Verified / Sanctioned</p>
              <p className="mt-1 text-2xl font-bold text-white">
                {dashboard.totalVerifiedSeats} / {dashboard.totalSanctionedSeats}
              </p>
              <p className="mt-1 flex items-center gap-1 text-xs text-emerald-300">
                <CheckCircle2 className="h-3.5 w-3.5" /> {dashboard.seatFillRatePercent}% Filled
              </p>
            </div>
            <div className="glass-card rounded-xl p-4">
              <p className="text-xs font-medium text-slate-400">Pending Approval Queue</p>
              <p className="mt-1 text-2xl font-bold text-amber-300">{dashboard.pendingApprovalCount}</p>
              <p className="mt-1 flex items-center gap-1 text-xs text-slate-400">
                <Clock className="h-3.5 w-3.5" /> Student self-submissions
              </p>
            </div>
            <div className="glass-card rounded-xl p-4">
              <p className="text-xs font-medium text-slate-400">Quarantined Records</p>
              <p className="mt-1 text-2xl font-bold text-red-300">{dashboard.quarantinedCount}</p>
              <p className="mt-1 flex items-center gap-1 text-xs text-slate-400">
                <AlertTriangle className="h-3.5 w-3.5" /> Validation rule failures
              </p>
            </div>
            <div className="glass-card rounded-xl p-4">
              <p className="text-xs font-medium text-slate-400">Institution Risk Score</p>
              <p className="mt-1 text-2xl font-bold text-white">
                {dashboard.riskScore} <span className="text-sm font-semibold text-slate-300">({dashboard.riskBand})</span>
              </p>
              <p className="mt-1 flex items-center gap-1 text-xs text-slate-400">
                <Activity className="h-3.5 w-3.5" /> Z-Score: {dashboard.enrollmentZScore}
              </p>
            </div>
          </div>

          <div className="grid gap-6 lg:grid-cols-2">
            <div className="glass-card min-w-0 rounded-xl p-5">
              <h3 className="mb-4 text-sm font-bold text-white">Seat Utilization by Quota Category</h3>
              <div className="overflow-x-auto">
                <div className="h-72 min-w-[320px]">
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart data={dashboard.quotaBreakdown}>
                      <CartesianGrid strokeDasharray="3 3" stroke="rgba(255,255,255,0.1)" />
                      <XAxis dataKey="quotaType" tick={{ fill: '#cbd5e1', fontSize: 11 }} stroke="rgba(255,255,255,0.2)" />
                      <YAxis tick={{ fill: '#cbd5e1', fontSize: 11 }} stroke="rgba(255,255,255,0.2)" />
                      <Tooltip
                        contentStyle={{
                          backgroundColor: 'rgba(15, 23, 42, 0.95)',
                          borderColor: 'rgba(255, 255, 255, 0.15)',
                          borderRadius: '0.5rem',
                          color: '#f8fafc',
                        }}
                      />
                      <Legend wrapperStyle={{ color: '#cbd5e1', fontSize: '12px' }} />
                      <Bar dataKey="sanctionedSeats" name="Sanctioned" fill="#64748b" />
                      <Bar dataKey="filledSeats" name="Verified Filled" fill="#3b82f6" />
                    </BarChart>
                  </ResponsiveContainer>
                </div>
              </div>
            </div>

            <div className="glass-card min-w-0 rounded-xl p-5">
              <h3 className="mb-4 text-sm font-bold text-white">Row-Level Validation Error Breakdown</h3>
              {errorChartData.length === 0 ? (
                <EmptyState
                  icon={AlertTriangle}
                  title="No batch validation errors"
                  subtitle="No validation rule violations have been recorded for this institution."
                />
              ) : (
                <div className="overflow-x-auto">
                  <div className="h-72 min-w-[340px]">
                    <ResponsiveContainer width="100%" height="100%">
                      <BarChart data={errorChartData} layout="vertical">
                        <CartesianGrid strokeDasharray="3 3" stroke="rgba(255,255,255,0.1)" />
                        <XAxis type="number" tick={{ fill: '#cbd5e1', fontSize: 11 }} stroke="rgba(255,255,255,0.2)" />
                        <YAxis type="category" dataKey="rule" width={180} tick={{ fill: '#cbd5e1', fontSize: 10 }} stroke="rgba(255,255,255,0.2)" />
                        <Tooltip
                          contentStyle={{
                            backgroundColor: 'rgba(15, 23, 42, 0.95)',
                            borderColor: 'rgba(255, 255, 255, 0.15)',
                            borderRadius: '0.5rem',
                            color: '#f8fafc',
                          }}
                        />
                        <Bar dataKey="count" name="Violations" fill="#f97316" />
                      </BarChart>
                    </ResponsiveContainer>
                  </div>
                </div>
              )}
            </div>
          </div>
        </>
      )}
    </div>
  );
}
