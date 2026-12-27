import { useEffect, useState } from 'react';
import {
  Upload,
  FileSpreadsheet,
  UserPlus,
  CheckCircle,
  XCircle,
  Download,
  AlertTriangle,
  Send,
  Users,
  Loader2,
} from 'lucide-react';
import { institutionApi } from '../api/institutionApi';
import { studentApi } from '../api/studentApi';
import { useAuth } from '../context/AuthContext';
import EmptyState from '../components/EmptyState';
import StatusBadge from '../components/StatusBadge';
import {
  DEFAULT_ACADEMIC_YEAR,
  ENROLLMENT_STATUS,
  ENROLLMENT_STATUS_LABELS,
  GENDER_OPTIONS,
  QUOTA_TYPES,
} from '../utils/constants';
import { downloadBlob } from '../utils/downloadBlob';

/**
 * Manages bulk CSV/XLSX student ingestion, manual admission entry,
 * institution approval queues, and idempotent ERP webhook synchronization.
 */
export default function StudentIngestionPage() {
  const { user } = useAuth();
  const [institutions, setInstitutions] = useState([]);
  const [selectedInstId, setSelectedInstId] = useState(user?.institutionId || '');
  const [programs, setPrograms] = useState([]);
  const [activeTab, setActiveTab] = useState('bulk'); // 'bulk' | 'manual' | 'queue' | 'erp'
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  // Bulk upload & batches
  const [file, setFile] = useState(null);
  const [uploading, setUploading] = useState(false);
  const [batches, setBatches] = useState([]);
  const [selectedBatchErrors, setSelectedBatchErrors] = useState([]);
  const [selectedBatchId, setSelectedBatchId] = useState(null);

  // Students list
  const [students, setStudents] = useState([]);

  // Manual form
  const [manualForm, setManualForm] = useState({
    programId: '',
    academicYear: DEFAULT_ACADEMIC_YEAR,
    quotaType: 'GENERAL',
    rollNumber: '',
    apaarId: '',
    fullName: '',
    dateOfBirth: '',
    gender: 'MALE',
    email: '',
    phone: '',
    domicileState: 'Maharashtra',
    nationality: 'INDIAN',
  });
  const [manualResult, setManualResult] = useState(null);

  // ERP Webhook tester
  const [erpKey, setErpKey] = useState('ERP-SYNC-2026-001');
  const [erpResult, setErpResult] = useState(null);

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

  const refreshInstitutionData = async (instId) => {
    if (!instId) return;
    try {
      const [programsResponse, batchesResponse, studentsResponse] = await Promise.all([
        institutionApi.listPrograms(instId),
        studentApi.listBatches(instId),
        studentApi.listStudents(instId),
      ]);
      const progList = programsResponse.data || [];
      setPrograms(progList);
      if (progList.length > 0 && !manualForm.programId) {
        setManualForm((previous) => ({ ...previous, programId: progList[0].id }));
      }
      setBatches(batchesResponse.data || []);
      setStudents(studentsResponse.data || []);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Failed to load student ingestion data');
    }
  };

  useEffect(() => {
    if (selectedInstId) refreshInstitutionData(selectedInstId);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selectedInstId]);

  const handleBulkSubmit = async (event) => {
    event.preventDefault();
    if (!file || !selectedInstId) return;
    setError('');
    setBanner('');
    setUploading(true);
    try {
      const response = await studentApi.bulkUpload(selectedInstId, file);
      const batch = response.data;
      setBanner(
        `Batch ${batch.fileName} processed: ${batch.validRows} valid, ${batch.invalidRows} invalid out of ${batch.totalRows} rows.`
      );
      setFile(null);
      await refreshInstitutionData(selectedInstId);
      if (batch.invalidRows > 0) {
        handleViewBatchErrors(batch.id);
      }
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Bulk upload failed');
    } finally {
      setUploading(false);
    }
  };

  const handleViewBatchErrors = async (batchId) => {
    setSelectedBatchId(batchId);
    const response = await studentApi.getBatchErrors(batchId);
    setSelectedBatchErrors(response.data || []);
  };

  const handleDownloadErrors = async (batchId, format) => {
    const blob = await studentApi.downloadBatchErrors(batchId, format);
    downloadBlob(blob, `batch-${batchId}-errors.${format}`);
  };

  const handleDownloadTemplate = async (format) => {
    const blob = await studentApi.downloadTemplate(format);
    downloadBlob(blob, `aicte-student-template.${format}`);
  };

  const handleManualSubmit = async (event) => {
    event.preventDefault();
    setError('');
    setManualResult(null);
    try {
      const response = await studentApi.ingestManual({
        ...manualForm,
        institutionId: selectedInstId,
      });
      setManualResult(response.data);
      await refreshInstitutionData(selectedInstId);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Manual ingestion failed');
    }
  };

  const handleApprove = async (studentId) => {
    setError('');
    try {
      const response = await studentApi.approveStudent(studentId);
      setBanner(
        response.data.enrollmentStatus === ENROLLMENT_STATUS.VERIFIED
          ? `Approved ${response.data.fullName} — all 6 validation rules passed.`
          : `${response.data.fullName} quarantined: ${response.data.validationSummary}`
      );
      await refreshInstitutionData(selectedInstId);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Approval failed');
    }
  };

  const handleReject = async (studentId) => {
    setError('');
    try {
      await studentApi.rejectStudent(studentId, 'Rejected during institution review');
      await refreshInstitutionData(selectedInstId);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Rejection failed');
    }
  };

  const handleErpSyncTest = async () => {
    setError('');
    setErpResult(null);
    const firstProg = programs[0];
    if (!firstProg) {
      setError('Select an institution with at least one program');
      return;
    }
    try {
      const response = await studentApi.sendErpBatch(
        {
          institutionId: selectedInstId,
          students: [
            {
              institutionId: selectedInstId,
              programCode: firstProg.programCode,
              academicYear: firstProg.academicYear,
              quotaType: 'GENERAL',
              rollNumber: 'ERP26-101',
              apaarId: '100000000081',
              fullName: 'Kavya Menon',
              dateOfBirth: '2005-12-03',
              gender: 'FEMALE',
              email: 'kavya.menon@student.edu',
              domicileState: 'Kerala',
              nationality: 'INDIAN',
            },
          ],
        },
        erpKey
      );
      setErpResult(response.data);
      await refreshInstitutionData(selectedInstId);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'ERP webhook failed');
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-xl font-bold text-white">
            Student Ingestion & 6-Rule Validation Engine
          </h1>
          <p className="text-sm text-slate-400">
            Bulk CSV/XLSX upload, manual entry, student self-service approval queue, and idempotent ERP sync.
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
              {institution.name} ({institution.aictePermanentId})
            </option>
          ))}
        </select>
      </div>

      {/* Tabs */}
      <div className="flex flex-wrap gap-2 border-b border-white/10 pb-3">
        {[
          { id: 'bulk', label: 'Bulk CSV/XLSX Upload', icon: FileSpreadsheet },
          { id: 'manual', label: 'Manual Entry', icon: UserPlus },
          { id: 'queue', label: `Approval & Records (${students.length})`, icon: CheckCircle },
          { id: 'erp', label: 'ERP Webhook Sync', icon: Send },
        ].map((t) => {
          const Icon = t.icon;
          return (
            <button
              key={t.id}
              type="button"
              onClick={() => setActiveTab(t.id)}
              className={`inline-flex items-center gap-1.5 rounded-lg px-3.5 py-2 text-xs font-semibold transition ${
                activeTab === t.id
                  ? 'bg-blue-600/90 text-white shadow ring-1 ring-white/20'
                  : 'bg-white/[0.06] text-slate-300 ring-1 ring-white/10 hover:bg-white/10 hover:text-white'
              }`}
            >
              <Icon className="h-4 w-4" />
              {t.label}
            </button>
          );
        })}
      </div>

      {error && (
        <div className="rounded-lg bg-red-500/15 p-3 text-xs text-red-200 ring-1 ring-red-400/30">{error}</div>
      )}
      {banner && (
        <div className="rounded-lg bg-emerald-500/15 p-3 text-xs text-emerald-200 ring-1 ring-emerald-400/30">
          {banner}
        </div>
      )}

      {activeTab === 'bulk' && (
        <div className="space-y-6">
          <div className="glass-card rounded-xl p-5">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <h3 className="text-sm font-bold text-slate-900">Upload Standardized CSV or Excel (.xlsx)</h3>
                <p className="text-xs text-slate-500">
                  Every row runs through APAAR checksum/registry, demographic match, quota caps, concurrent enrollment, fuzzy duplicate, and integrity rules.
                </p>
              </div>
              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={() => handleDownloadTemplate('csv')}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                >
                  <Download className="h-3.5 w-3.5" /> CSV Template
                </button>
                <button
                  type="button"
                  onClick={() => handleDownloadTemplate('xlsx')}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                >
                  <Download className="h-3.5 w-3.5" /> XLSX Template
                </button>
              </div>
            </div>

            <form onSubmit={handleBulkSubmit} className="mt-4 flex flex-wrap items-center gap-3">
              <input
                type="file"
                accept=".csv,.xlsx,.xls"
                aria-label="Select CSV or Excel student batch file"
                onChange={(e) => setFile(e.target.files?.[0] || null)}
                className="text-xs text-slate-700 file:mr-3 file:rounded-lg file:border-0 file:bg-blue-50 file:px-3 file:py-2 file:text-xs file:font-semibold file:text-aicte-blue"
              />
              {file && (
                <span className="rounded-md bg-slate-100 px-2.5 py-1 text-xs font-medium text-slate-700">
                  Selected: {file.name} ({Math.max(1, Math.round(file.size / 1024))} KB)
                </span>
              )}
              <button
                type="submit"
                disabled={!file || uploading}
                aria-label="Validate and ingest batch file"
                className="inline-flex items-center gap-1.5 rounded-lg bg-aicte-blue px-4 py-2 text-xs font-semibold text-white transition hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-50"
              >
                {uploading ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <Upload className="h-4 w-4" />
                )}
                {uploading ? 'Validating & Ingesting...' : 'Validate & Ingest Batch'}
              </button>
            </form>
          </div>

          <div className="glass-table-wrap rounded-xl p-5">
            <h3 className="mb-3 text-sm font-bold text-white">Batch Job History</h3>
            {batches.length === 0 ? (
              <EmptyState
                icon={FileSpreadsheet}
                title="No batch jobs yet"
                subtitle="Upload a CSV or Excel (.xlsx) file above to run 6-rule student validation."
              />
            ) : (
              <div className="overflow-x-auto rounded-lg border border-white/10">
                <table className="min-w-full divide-y divide-white/10 text-left text-xs">
                  <thead className="bg-white/[0.05] font-semibold text-slate-300">
                    <tr>
                      <th className="px-3 py-2.5">File / Source</th>
                      <th className="px-3 py-2.5">Status</th>
                      <th className="px-3 py-2.5">Total</th>
                      <th className="px-3 py-2.5">Valid</th>
                      <th className="px-3 py-2.5">Invalid</th>
                      <th className="px-3 py-2.5">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-white/10">
                    {batches.map((b) => (
                      <tr key={b.id} className="hover:bg-white/[0.04]">
                        <td className="px-3 py-2.5">
                          <p className="font-semibold text-white">{b.fileName}</p>
                          <p className="text-[11px] text-slate-400">{b.sourceType}</p>
                        </td>
                        <td className="px-3 py-2.5">
                          <StatusBadge status={b.status} />
                        </td>
                        <td className="px-3 py-2.5 font-mono text-slate-200">{b.totalRows}</td>
                        <td className="px-3 py-2.5 font-mono font-semibold text-emerald-300">{b.validRows}</td>
                        <td className="px-3 py-2.5 font-mono font-semibold text-red-300">{b.invalidRows}</td>
                        <td className="px-3 py-2.5">
                          {b.invalidRows > 0 && (
                            <div className="flex flex-wrap gap-2">
                              <button
                                type="button"
                                onClick={() => handleViewBatchErrors(b.id)}
                                className="font-semibold text-blue-300 hover:underline"
                              >
                                Inspect Errors
                              </button>
                              <button
                                type="button"
                                onClick={() => handleDownloadErrors(b.id, 'csv')}
                                className="font-semibold text-slate-300 hover:text-white hover:underline"
                              >
                                CSV
                              </button>
                              <button
                                type="button"
                                onClick={() => handleDownloadErrors(b.id, 'xlsx')}
                                className="font-semibold text-slate-300 hover:text-white hover:underline"
                              >
                                XLSX
                              </button>
                            </div>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>

          {selectedBatchErrors.length > 0 && (
            <div className="rounded-xl border border-red-400/30 bg-red-500/10 p-5 backdrop-blur-md shadow-xl">
              <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
                <h3 className="flex items-center gap-2 text-sm font-bold text-red-300">
                  <AlertTriangle className="h-4 w-4" />
                  Row-Level Validation Errors (Batch {selectedBatchId?.slice(0, 8)}…)
                </h3>
                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={() => handleDownloadErrors(selectedBatchId, 'csv')}
                    className="rounded border border-white/15 bg-white/10 px-2.5 py-1 text-xs font-semibold text-slate-200 hover:bg-white/20"
                  >
                    Download CSV
                  </button>
                  <button
                    type="button"
                    onClick={() => handleDownloadErrors(selectedBatchId, 'xlsx')}
                    className="rounded border border-white/15 bg-white/10 px-2.5 py-1 text-xs font-semibold text-slate-200 hover:bg-white/20"
                  >
                    Download XLSX
                  </button>
                </div>
              </div>
              <div className="overflow-x-auto rounded-lg border border-white/10">
                <table className="min-w-full divide-y divide-white/10 text-left text-xs">
                  <thead className="bg-red-500/15 text-red-200">
                    <tr>
                      <th className="px-3 py-2">Row</th>
                      <th className="px-3 py-2">Student / APAAR</th>
                      <th className="px-3 py-2">Rule Code</th>
                      <th className="px-3 py-2">Error Message</th>
                      <th className="px-3 py-2">Suggested Fix</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-white/10">
                    {selectedBatchErrors.map((batchError) => (
                      <tr key={batchError.id} className="hover:bg-white/[0.04]">
                        <td className="px-3 py-2 font-mono text-white">#{batchError.rowNumber}</td>
                        <td className="px-3 py-2">
                          <p className="font-semibold text-white">{batchError.studentName}</p>
                          <p className="font-mono text-[11px] text-slate-400">{batchError.apaarIdMasked}</p>
                        </td>
                        <td className="px-3 py-2 font-mono text-[11px] font-semibold text-red-300">
                          {batchError.ruleCode}
                        </td>
                        <td className="px-3 py-2 text-slate-200">{batchError.errorMessage}</td>
                        <td className="px-3 py-2 text-slate-300">{batchError.suggestedFix}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </div>
      )}

      {activeTab === 'manual' && (
        <div className="glass-panel rounded-xl p-6">
          <h3 className="mb-4 text-sm font-bold text-white">Manual Student Admission Entry</h3>
          <form onSubmit={handleManualSubmit} className="grid gap-3 md:grid-cols-3">
            <select
              required
              value={manualForm.programId}
              onChange={(e) => setManualForm({ ...manualForm, programId: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            >
              {programs.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.programCode} - {p.programName} ({p.academicYear})
                </option>
              ))}
            </select>
            <select
              value={manualForm.quotaType}
              onChange={(event) => setManualForm({ ...manualForm, quotaType: event.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            >
              {QUOTA_TYPES.map((quota) => (
                <option key={quota} value={quota}>
                  {quota}
                </option>
              ))}
            </select>
            <input
              placeholder="Roll Number (e.g. 26COEP045)"
              value={manualForm.rollNumber}
              onChange={(e) => setManualForm({ ...manualForm, rollNumber: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            />
            <input
              required
              maxLength={12}
              placeholder="12-Digit APAAR ID"
              value={manualForm.apaarId}
              onChange={(e) => setManualForm({ ...manualForm, apaarId: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 font-mono text-xs"
            />
            <input
              required
              placeholder="Full Name"
              value={manualForm.fullName}
              onChange={(e) => setManualForm({ ...manualForm, fullName: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            />
            <input
              required
              type="date"
              value={manualForm.dateOfBirth}
              onChange={(e) => setManualForm({ ...manualForm, dateOfBirth: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            />
            <select
              value={manualForm.gender}
              onChange={(event) => setManualForm({ ...manualForm, gender: event.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            >
              {GENDER_OPTIONS.map((genderOption) => (
                <option key={genderOption} value={genderOption}>
                  {genderOption}
                </option>
              ))}
            </select>
            <input
              placeholder="Domicile State (e.g. Maharashtra)"
              value={manualForm.domicileState}
              onChange={(e) => setManualForm({ ...manualForm, domicileState: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            />
            <input
              placeholder="Nationality (e.g. INDIAN)"
              value={manualForm.nationality}
              onChange={(e) => setManualForm({ ...manualForm, nationality: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            />
            <input
              type="email"
              placeholder="Email"
              value={manualForm.email}
              onChange={(e) => setManualForm({ ...manualForm, email: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            />
            <input
              placeholder="Phone"
              value={manualForm.phone}
              onChange={(e) => setManualForm({ ...manualForm, phone: e.target.value })}
              className="glass-input rounded-lg px-3 py-2 text-xs"
            />
            <button
              type="submit"
              className="rounded-lg bg-blue-600 px-4 py-2 text-xs font-semibold text-white transition hover:bg-blue-500"
            >
              Run 6-Rule Validation & Save
            </button>
          </form>

          {manualResult && (
            <div
              className={`mt-4 rounded-xl p-4 text-xs ring-1 ${
                manualResult.enrollmentStatus === ENROLLMENT_STATUS.VERIFIED
                  ? 'bg-emerald-500/15 text-emerald-200 ring-emerald-400/30'
                  : 'bg-red-500/15 text-red-200 ring-red-400/30'
              }`}
            >
              <p className="font-bold text-white">
                Outcome: {ENROLLMENT_STATUS_LABELS[manualResult.enrollmentStatus] || manualResult.enrollmentStatus} ({manualResult.fullName})
              </p>
              <p className="mt-1">{manualResult.validationSummary}</p>
            </div>
          )}
        </div>
      )}

      {activeTab === 'queue' && (
        <div className="glass-table-wrap overflow-hidden rounded-xl p-5">
          {students.length === 0 ? (
            <EmptyState
              icon={Users}
              title="No student records found"
              subtitle="Ingest students via bulk CSV/XLSX upload, manual entry, or ERP webhook sync."
            />
          ) : (
            <div className="overflow-x-auto rounded-lg border border-white/10">
              <table className="min-w-full divide-y divide-white/10 text-left text-xs">
                <thead className="bg-white/[0.05] font-semibold text-slate-300">
                  <tr>
                    <th className="px-4 py-3">Student</th>
                    <th className="px-4 py-3">Program / Quota</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3">Source</th>
                    <th className="px-4 py-3">Validation Summary</th>
                    <th className="px-4 py-3">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-white/10">
                  {students.map((student) => (
                    <tr key={student.id} className="hover:bg-white/[0.04]">
                      <td className="px-4 py-3">
                        <p className="font-bold text-white">{student.fullName}</p>
                        <p className="font-mono text-[11px] text-slate-400">
                          APAAR: {student.apaarIdMasked} • Roll: {student.rollNumber || 'N/A'}
                        </p>
                      </td>
                      <td className="px-4 py-3">
                        <p className="font-semibold text-slate-200">{student.programCode}</p>
                        <p className="text-[11px] text-slate-400">
                          {student.academicYear} • {student.quotaType}
                        </p>
                      </td>
                      <td className="px-4 py-3">
                        <StatusBadge
                          status={student.enrollmentStatus}
                          label={ENROLLMENT_STATUS_LABELS[student.enrollmentStatus] || student.enrollmentStatus}
                        />
                      </td>
                      <td className="px-4 py-3 text-[11px] text-slate-300">{student.ingestionSource}</td>
                      <td className="max-w-xs px-4 py-3 text-[11px] text-slate-300">{student.validationSummary}</td>
                      <td className="px-4 py-3">
                        <div className="flex flex-wrap gap-2">
                          {(student.enrollmentStatus === ENROLLMENT_STATUS.PENDING_INSTITUTION_APPROVAL ||
                            student.enrollmentStatus === ENROLLMENT_STATUS.QUARANTINED) && (
                            <>
                              <button
                                type="button"
                                onClick={() => handleApprove(student.id)}
                                className="inline-flex items-center gap-1 rounded bg-aicte-emerald px-2.5 py-1 text-[11px] font-semibold text-white transition hover:bg-emerald-600"
                              >
                                <CheckCircle className="h-3 w-3" /> Approve
                              </button>
                              <button
                                type="button"
                                onClick={() => handleReject(student.id)}
                                className="inline-flex items-center gap-1 rounded bg-red-600 px-2.5 py-1 text-[11px] font-semibold text-white transition hover:bg-red-500"
                              >
                                <XCircle className="h-3 w-3" /> Reject
                              </button>
                            </>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {activeTab === 'erp' && (
        <div className="glass-panel rounded-xl p-6 space-y-4">
          <h3 className="text-sm font-bold text-white">
            Idempotent ERP / SIS Webhook Sync (`POST /api/v1/integrations/erp/students/batch`)
          </h3>
          <p className="text-xs text-slate-300">
            Send a sample ERP batch payload with an <code className="rounded bg-white/10 px-1 text-blue-200">X-Idempotency-Key</code> header. Re-sending the same key safely returns the original batch job without duplicate ingestion.
          </p>
          <div className="flex flex-wrap items-center gap-3">
            <input
              value={erpKey}
              onChange={(e) => setErpKey(e.target.value)}
              placeholder="X-Idempotency-Key"
              className="glass-input rounded-lg px-3 py-2 font-mono text-xs"
            />
            <button
              type="button"
              onClick={handleErpSyncTest}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-4 py-2 text-xs font-semibold text-white transition hover:bg-blue-500"
            >
              <Send className="h-4 w-4" /> Trigger ERP Batch Webhook
            </button>
          </div>
          {erpResult && (
            <div className="rounded-lg bg-white/[0.05] p-3 text-xs text-slate-200 ring-1 ring-white/10">
              <p className="font-bold text-white">Batch ID: {erpResult.id}</p>
              <p>
                Status: {erpResult.status} | Total: {erpResult.totalRows} | Valid: {erpResult.validRows} | Invalid:{' '}
                {erpResult.invalidRows}
              </p>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
