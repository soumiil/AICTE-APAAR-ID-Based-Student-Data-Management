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
import { ShieldAlert, Download, Radar, CheckCircle2, Building2, BarChart3 } from 'lucide-react';
import { analyticsApi } from '../api/analyticsApi';
import EmptyState from '../components/EmptyState';
import LoadingSkeleton from '../components/LoadingSkeleton';
import { DEFAULT_ACADEMIC_YEAR } from '../utils/constants';
import { downloadBlob } from '../utils/downloadBlob';

/**
 * AICTE Regulation Bureau dashboard showing national KPIs, state heatmaps,
 * statistical anomaly alerts, institution risk leaderboard, and policy exports.
 */
export default function BureauAnalyticsPage() {
  const [bureau, setBureau] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [scanning, setScanning] = useState(false);

  const loadBureau = async () => {
    setError('');
    setLoading(true);
    try {
      const response = await analyticsApi.getBureauDashboard(DEFAULT_ACADEMIC_YEAR);
      setBureau(response.data);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Failed to load AICTE Bureau dashboard');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadBureau();
  }, []);

  const handleAnomalyScan = async () => {
    setScanning(true);
    try {
      await analyticsApi.runAnomalyScan(DEFAULT_ACADEMIC_YEAR);
      await loadBureau();
    } finally {
      setScanning(false);
    }
  };

  const handleResolveAlert = async (alertId) => {
    await analyticsApi.resolveAlert(alertId);
    await loadBureau();
  };

  const handleExport = async (reportType, format) => {
    const blob = await analyticsApi.exportReport(reportType, format, DEFAULT_ACADEMIC_YEAR);
    downloadBlob(blob, `${reportType.toLowerCase()}-${DEFAULT_ACADEMIC_YEAR}.${format.toLowerCase()}`);
  };

  const heatColor = (fillPercentage) => {
    if (fillPercentage >= 80) return 'bg-emerald-500/15 border-emerald-400/30 text-emerald-200';
    if (fillPercentage >= 50) return 'bg-blue-500/15 border-blue-400/30 text-blue-200';
    if (fillPercentage >= 25) return 'bg-amber-500/15 border-amber-400/30 text-amber-200';
    return 'bg-white/[0.04] border-white/10 text-slate-300';
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-xl font-bold text-white">
            AICTE Regulation Bureau — National Monitoring & Policy Reporting
          </h1>
          <p className="text-sm text-slate-400">
            State & university intake heatmaps, Z-score enrollment spike detection, Risk Leaderboard, and regulatory exports.
          </p>
        </div>

        <button
          type="button"
          disabled={scanning}
          onClick={handleAnomalyScan}
          className="inline-flex items-center gap-2 rounded-lg bg-aicte-saffron px-4 py-2 text-xs font-semibold text-white shadow transition hover:bg-orange-600 disabled:opacity-60"
        >
          <Radar className="h-4 w-4" />
          {scanning ? 'Scanning Z-Scores...' : 'Run Z-Score Anomaly Scan'}
        </button>
      </div>

      {error && (
        <div className="rounded-lg bg-red-500/15 p-3 text-xs text-red-200 ring-1 ring-red-400/30">{error}</div>
      )}

      {loading && !bureau && (
        <div className="space-y-6">
          <LoadingSkeleton variant="cards" count={5} className="md:grid-cols-5" />
          <LoadingSkeleton variant="table" rows={5} columns={4} />
        </div>
      )}

      {!loading && !bureau && !error && (
        <EmptyState
          icon={BarChart3}
          title="No bureau analytics available"
          subtitle="National monitoring metrics will appear once AICTE institutions and admissions are synchronized."
        />
      )}

      {bureau && (
        <>
          {/* National KPIs */}
          <div className="grid gap-4 md:grid-cols-5">
            <div className="glass-card rounded-xl p-4">
              <p className="text-xs text-slate-400">Institutions / Programs</p>
              <p className="mt-1 text-xl font-bold text-white">
                {bureau.totalInstitutions} / {bureau.totalPrograms}
              </p>
            </div>
            <div className="glass-card rounded-xl p-4">
              <p className="text-xs text-slate-400">Verified / Sanctioned</p>
              <p className="mt-1 text-xl font-bold text-blue-300">
                {bureau.totalVerifiedAdmissions} / {bureau.totalSanctionedSeats}
              </p>
            </div>
            <div className="glass-card rounded-xl p-4">
              <p className="text-xs text-slate-400">National Fill Rate</p>
              <p className="mt-1 text-xl font-bold text-emerald-300">{bureau.nationalFillRatePercent}%</p>
            </div>
            <div className="glass-card rounded-xl p-4">
              <p className="text-xs text-slate-400">Pending / Quarantined</p>
              <p className="mt-1 text-xl font-bold text-amber-300">
                {bureau.pendingApprovals} / {bureau.quarantinedRecords}
              </p>
            </div>
            <div className="glass-card rounded-xl p-4">
              <p className="text-xs text-slate-400">Transferred / Dropped</p>
              <p className="mt-1 text-xl font-bold text-slate-200">
                {bureau.transferredCount} / {bureau.droppedOutCount}
              </p>
            </div>
          </div>

          {/* State Compliance Heatmap */}
          <div className="glass-card rounded-xl p-5">
            <h2 className="mb-3 text-sm font-bold text-white">
              State-Wise Intake vs. Verified Admissions Heatmap
            </h2>
            {bureau.stateHeatmap.length === 0 ? (
              <EmptyState
                icon={Building2}
                title="No state heatmap data"
                subtitle="State-wise intake and verified admission metrics will appear once institutions report admissions."
              />
            ) : (
              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
                {bureau.stateHeatmap.map((stateMetric) => (
                  <div
                    key={stateMetric.state}
                    className={`rounded-xl border p-4 ${heatColor(stateMetric.fillRatePercent)}`}
                  >
                    <div className="flex items-center justify-between">
                      <span className="text-sm font-bold">{stateMetric.state}</span>
                      <span className="font-mono text-xs font-bold">{stateMetric.fillRatePercent}%</span>
                    </div>
                    <p className="mt-1 text-xs">
                      Verified: <strong>{stateMetric.verifiedAdmissions}</strong> / Sanctioned:{' '}
                      <strong>{stateMetric.sanctionedSeats}</strong>
                    </p>
                    <p className="text-[11px] opacity-80">
                      {stateMetric.institutionCount} AICTE Institution(s)
                    </p>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Charts */}
          <div className="grid gap-6 lg:grid-cols-2">
            <div className="glass-card rounded-xl p-5">
              <h3 className="mb-4 text-sm font-bold text-white">State Intake vs Verified Admissions</h3>
              <div className="h-72">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={bureau.stateHeatmap}>
                    <CartesianGrid strokeDasharray="3 3" stroke="rgba(255,255,255,0.1)" />
                    <XAxis dataKey="state" tick={{ fill: '#cbd5e1', fontSize: 11 }} stroke="rgba(255,255,255,0.2)" />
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
                    <Bar dataKey="verifiedAdmissions" name="Verified" fill="#10b981" />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>

            <div className="glass-card rounded-xl p-5">
              <h3 className="mb-4 text-sm font-bold text-white">National Quota Utilization</h3>
              <div className="h-72">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={bureau.quotaUtilization}>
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
                    <Bar dataKey="filledSeats" name="Filled" fill="#f97316" />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>
          </div>

          {/* Anomaly Alerts & Risk Leaderboard */}
          <div className="grid gap-6 lg:grid-cols-2">
            <div className="glass-card rounded-xl p-5">
              <h3 className="mb-3 flex items-center gap-2 text-sm font-bold text-white">
                <ShieldAlert className="h-4 w-4 text-red-400" />
                Statistical Anomaly Alerts (Z-Score & Rejection Rate)
              </h3>
              <div className="space-y-2.5">
                {bureau.anomalyAlerts.length === 0 ? (
                  <EmptyState
                    icon={ShieldAlert}
                    title="No statistical anomalies detected"
                    subtitle="All institutions are currently operating within expected Z-score and rejection-rate thresholds."
                  />
                ) : (
                  bureau.anomalyAlerts.map((alert) => (
                    <div key={alert.id} className="rounded-lg border border-white/10 bg-white/[0.04] p-3 text-xs">
                      <div className="flex items-center justify-between">
                        <span className="font-bold text-white">{alert.institutionName}</span>
                        <span
                          className={`rounded px-2 py-0.5 text-[10px] font-bold ring-1 ${
                            alert.resolved
                              ? 'bg-emerald-500/15 text-emerald-300 ring-emerald-400/30'
                              : alert.severity === 'CRITICAL' || alert.severity === 'HIGH'
                              ? 'bg-red-500/15 text-red-300 ring-red-400/30'
                              : 'bg-amber-500/15 text-amber-300 ring-amber-400/30'
                          }`}
                        >
                          {alert.resolved ? 'RESOLVED' : alert.severity}
                        </span>
                      </div>
                      <p className="mt-1 text-slate-300">{alert.description}</p>
                      {!alert.resolved && (
                        <button
                          type="button"
                          onClick={() => handleResolveAlert(alert.id)}
                          className="mt-2 inline-flex items-center gap-1 text-[11px] font-semibold text-emerald-300 hover:underline"
                        >
                          <CheckCircle2 className="h-3.5 w-3.5" /> Mark Resolved
                        </button>
                      )}
                    </div>
                  ))
                )}
              </div>
            </div>

            <div className="glass-table-wrap rounded-xl p-5">
              <h3 className="mb-3 text-sm font-bold text-white">Institution Risk Score Leaderboard</h3>
              {bureau.institutionRiskLeaderboard.length === 0 ? (
                <EmptyState
                  icon={BarChart3}
                  title="No risk leaderboard entries"
                  subtitle="Institution risk scores will appear once admissions data is processed."
                />
              ) : (
                <div className="overflow-x-auto rounded-lg border border-white/10">
                  <table className="min-w-[540px] w-full divide-y divide-white/10 text-left text-xs">
                  <thead className="bg-white/[0.05] font-semibold text-slate-300">
                    <tr>
                      <th className="px-3 py-2.5">Institution</th>
                      <th className="px-3 py-2.5">Verified</th>
                      <th className="px-3 py-2.5">Z-Score</th>
                      <th className="px-3 py-2.5">Risk Score</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-white/10">
                    {bureau.institutionRiskLeaderboard.map((item) => (
                      <tr key={item.institutionId} className="hover:bg-white/[0.04]">
                        <td className="px-3 py-2.5">
                          <p className="font-semibold text-white">{item.institutionName}</p>
                          <p className="text-[11px] text-slate-400">{item.state}</p>
                        </td>
                        <td className="px-3 py-2.5 font-mono text-slate-200">{item.verifiedAdmissions}</td>
                        <td className="px-3 py-2.5 font-mono text-slate-200">{item.zScore}</td>
                        <td className="px-3 py-2.5 font-bold text-white">
                          {item.riskScore} ({item.riskBand})
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
                </div>
              )}
            </div>
          </div>

          {/* Regulatory Policy Report Export Bar */}
          <div className="glass-card rounded-xl p-5">
            <h3 className="mb-3 text-sm font-bold text-white">
              Parameterized Policy & Regulatory Reports (NBA / NAAC / MoE)
            </h3>
            <div className="grid gap-3 md:grid-cols-3">
              {[
                { type: 'INTAKE_COMPLIANCE', title: 'AICTE Intake vs. Admission Compliance' },
                { type: 'QUOTA_UTILIZATION', title: 'Supernumerary & Foreign Quota Utilization' },
                { type: 'ANOMALY_AUDIT', title: 'Validation Anomaly & Duplicate Audit' },
              ].map((report) => (
                <div key={report.type} className="rounded-lg bg-white/[0.04] p-3 ring-1 ring-white/10">
                  <p className="text-xs font-bold text-white">{report.title}</p>
                  <div className="mt-2.5 flex gap-2">
                    {['PDF', 'XLSX', 'CSV'].map((format) => (
                      <button
                        key={format}
                        type="button"
                        onClick={() => handleExport(report.type, format)}
                        className="inline-flex items-center gap-1 rounded border border-white/15 bg-white/10 px-2.5 py-1 text-[11px] font-semibold text-slate-200 transition hover:bg-white/20 hover:text-white"
                      >
                        <Download className="h-3 w-3" /> {format}
                      </button>
                    ))}
                  </div>
                </div>
              ))}
            </div>
          </div>
        </>
      )}
    </div>
  );
}
