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
} from 'lucide-react';
import { institutionApi } from '../api/institutionApi';
import { studentApi } from '../api/studentApi';
import { useAuth } from '../context/AuthContext';
import { downloadBlob } from '../utils/downloadBlob';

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
  const [batches, setBatches] = useState([]);
  const [selectedBatchErrors, setSelectedBatchErrors] = useState([]);
  const [selectedBatchId, setSelectedBatchId] = useState(null);

  // Students list
  const [students, setStudents] = useState([]);

  // Manual form
  const [manualForm, setManualForm] = useState({
    programId: '',
    academicYear: '2026-27',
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
    institutionApi.listInstitutions().then((res) => {
      const list = res.data || [];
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
      const [progRes, batchRes, studRes] = await Promise.all([
        institutionApi.listPrograms(instId),
        studentApi.listBatches(instId),
        studentApi.listStudents(instId),
      ]);
      const progList = progRes.data || [];
      setPrograms(progList);
      if (progList.length > 0 && !manualForm.programId) {
        setManualForm((prev) => ({ ...prev, programId: progList[0].id }));
      }
      setBatches(batchRes.data || []);
      setStudents(studRes.data || []);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load student ingestion data');
    }
  };

  useEffect(() => {
    if (selectedInstId) refreshInstitutionData(selectedInstId);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selectedInstId]);

  const handleBulkSubmit = async (e) => {
    e.preventDefault();
    if (!file || !selectedInstId) return;
    setError('');
    setBanner('');
    try {
      const res = await studentApi.bulkUpload(selectedInstId, file);
      const batch = res.data;
      setBanner(
        `Batch ${batch.fileName} processed: ${batch.validRows} valid, ${batch.invalidRows} invalid out of ${batch.totalRows} rows.`
      );
      setFile(null);
      await refreshInstitutionData(selectedInstId);
      if (batch.invalidRows > 0) {
        handleViewBatchErrors(batch.id);
      }
    } catch (err) {
      setError(err.response?.data?.message || 'Bulk upload failed');
    }
  };

  const handleViewBatchErrors = async (batchId) => {
    setSelectedBatchId(batchId);
    const res = await studentApi.getBatchErrors(batchId);
    setSelectedBatchErrors(res.data || []);
  };

  const handleDownloadErrors = async (batchId, format) => {
    const blob = await studentApi.downloadBatchErrors(batchId, format);
    downloadBlob(blob, `batch-${batchId}-errors.${format}`);
  };

  const handleDownloadTemplate = async (format) => {
    const blob = await studentApi.downloadTemplate(format);
    downloadBlob(blob, `aicte-student-template.${format}`);
  };

  const handleManualSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setManualResult(null);
    try {
      const res = await studentApi.ingestManual({
        ...manualForm,
        institutionId: selectedInstId,
      });
      setManualResult(res.data);
      await refreshInstitutionData(selectedInstId);
    } catch (err) {
      setError(err.response?.data?.message || 'Manual ingestion failed');
    }
  };

  const handleApprove = async (studentId) => {
    setError('');
    try {
      const res = await studentApi.approveStudent(studentId);
      setBanner(
        res.data.enrollmentStatus === 'VERIFIED'
          ? `Approved ${res.data.fullName} — all 6 validation rules passed.`
          : `${res.data.fullName} quarantined: ${res.data.validationSummary}`
      );
      await refreshInstitutionData(selectedInstId);
    } catch (err) {
      setError(err.response?.data?.message || 'Approval failed');
    }
  };

  const handleReject = async (studentId) => {
    setError('');
    try {
      await studentApi.rejectStudent(studentId, 'Rejected during institution review');
      await refreshInstitutionData(selectedInstId);
    } catch (err) {
      setError(err.response?.data?.message || 'Rejection failed');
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
      const res = await studentApi.sendErpBatch(
        {
          institutionId: selectedInstId,
          students: [
            {
              institutionId: selectedInstId,
              programCode: firstProg.programCode,
              academicYear: firstProg.academicYear,
              quotaType: 'GENERAL',
              rollNumber: 'ERP26-101',
              apaarId: '100000000083',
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
      setErpResult(res.data);
      await refreshInstitutionData(selectedInstId);
    } catch (err) {
      setError(err.response?.data?.message || 'ERP webhook failed');
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-xl font-bold text-slate-900">
            Student Ingestion & 6-Rule Validation Engine
          </h1>
          <p className="text-sm text-slate-500">
            Bulk CSV/XLSX upload, manual entry, student self-service approval queue, and idempotent ERP sync.
          </p>
        </div>

        <select
          disabled={user?.role === 'COLLEGE_ADMINISTRATION'}
          value={selectedInstId}
          onChange={(e) => setSelectedInstId(e.target.value)}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-800 disabled:bg-slate-100"
        >
          {institutions.map((i) => (
            <option key={i.id} value={i.id}>
              {i.name} ({i.aictePermanentId})
            </option>
          ))}
        </select>
      </div>

      {/* Tabs */}
      <div className="flex flex-wrap gap-2 border-b border-slate-200 pb-3">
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
                  ? 'bg-aicte-navy text-white shadow'
                  : 'bg-white text-slate-700 ring-1 ring-slate-200 hover:bg-slate-50'
              }`}
            >
              <Icon className="h-4 w-4" />
              {t.label}
            </button>
          );
        })}
      </div>

      {error && (
        <div className="rounded-lg bg-red-50 p-3 text-xs text-red-700 ring-1 ring-red-200">{error}</div>
      )}
      {banner && (
        <div className="rounded-lg bg-emerald-50 p-3 text-xs text-emerald-800 ring-1 ring-emerald-200">
          {banner}
        </div>
      )}

      {activeTab === 'bulk' && (
        <div className="space-y-6">
          <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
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
                onChange={(e) => setFile(e.target.files?.[0] || null)}
                className="text-xs text-slate-600 file:mr-3 file:rounded-lg file:border-0 file:bg-blue-50 file:px-3 file:py-2 file:text-xs file:font-semibold file:text-aicte-blue"
              />
              <button
                type="submit"
                disabled={!file}
                className="inline-flex items-center gap-1.5 rounded-lg bg-aicte-blue px-4 py-2 text-xs font-semibold text-white disabled:opacity-50"
              >
                <Upload className="h-4 w-4" />
                Validate & Ingest Batch
              </button>
            </form>
          </div>

          <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
            <h3 className="mb-3 text-sm font-bold text-slate-900">Batch Job History</h3>
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
                <thead className="bg-slate-50 font-semibold text-slate-600">
                  <tr>
                    <th className="px-3 py-2">File / Source</th>
                    <th className="px-3 py-2">Status</th>
                    <th className="px-3 py-2">Total</th>
                    <th className="px-3 py-2">Valid</th>
                    <th className="px-3 py-2">Invalid</th>
                    <th className="px-3 py-2">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {batches.map((b) => (
                    <tr key={b.id}>
                      <td className="px-3 py-2.5">
                        <p className="font-semibold text-slate-900">{b.fileName}</p>
                        <p className="text-[11px] text-slate-500">{b.sourceType}</p>
                      </td>
                      <td className="px-3 py-2.5">
                        <span
                          className={`rounded px-2 py-0.5 text-[11px] font-semibold ${
                            b.status === 'COMPLETED'
                              ? 'bg-emerald-50 text-emerald-700'
                              : 'bg-amber-50 text-amber-800'
                          }`}
                        >
                          {b.status}
                        </span>
                      </td>
                      <td className="px-3 py-2.5 font-mono">{b.totalRows}</td>
                      <td className="px-3 py-2.5 font-mono text-emerald-700">{b.validRows}</td>
                      <td className="px-3 py-2.5 font-mono text-red-600">{b.invalidRows}</td>
                      <td className="px-3 py-2.5">
                        {b.invalidRows > 0 && (
                          <div className="flex flex-wrap gap-2">
                            <button
                              type="button"
                              onClick={() => handleViewBatchErrors(b.id)}
                              className="text-aicte-blue font-semibold hover:underline"
                            >
                              Inspect Errors
                            </button>
                            <button
                              type="button"
                              onClick={() => handleDownloadErrors(b.id, 'csv')}
                              className="text-slate-700 font-semibold hover:underline"
                            >
                              CSV
                            </button>
                            <button
                              type="button"
                              onClick={() => handleDownloadErrors(b.id, 'xlsx')}
                              className="text-slate-700 font-semibold hover:underline"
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
          </div>

          {selectedBatchErrors.length > 0 && (
            <div className="rounded-xl border border-red-200 bg-white p-5 shadow-sm">
              <div className="mb-3 flex items-center justify-between">
                <h3 className="flex items-center gap-2 text-sm font-bold text-red-700">
                  <AlertTriangle className="h-4 w-4" />
                  Row-Level Validation Errors (Batch {selectedBatchId?.slice(0, 8)}…)
                </h3>
                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={() => handleDownloadErrors(selectedBatchId, 'csv')}
                    className="rounded border border-slate-300 px-2.5 py-1 text-xs font-semibold"
                  >
                    Download CSV
                  </button>
                  <button
                    type="button"
                    onClick={() => handleDownloadErrors(selectedBatchId, 'xlsx')}
                    className="rounded border border-slate-300 px-2.5 py-1 text-xs font-semibold"
                  >
                    Download XLSX
                  </button>
                </div>
              </div>
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
                  <thead className="bg-red-50 text-red-900">
                    <tr>
                      <th className="px-3 py-2">Row</th>
                      <th className="px-3 py-2">Student / APAAR</th>
                      <th className="px-3 py-2">Rule Code</th>
                      <th className="px-3 py-2">Error Message</th>
                      <th className="px-3 py-2">Suggested Fix</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {selectedBatchErrors.map((err) => (
                      <tr key={err.id}>
                        <td className="px-3 py-2 font-mono">#{err.rowNumber}</td>
                        <td className="px-3 py-2">
                          <p className="font-semibold">{err.studentName}</p>
                          <p className="font-mono text-[11px] text-slate-500">{err.apaarIdMasked}</p>
                        </td>
                        <td className="px-3 py-2 font-mono text-[11px] font-semibold text-red-700">
                          {err.ruleCode}
                        </td>
                        <td className="px-3 py-2 text-slate-800">{err.errorMessage}</td>
                        <td className="px-3 py-2 text-slate-600">{err.suggestedFix}</td>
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
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="mb-4 text-sm font-bold text-slate-900">Manual Student Admission Entry</h3>
          <form onSubmit={handleManualSubmit} className="grid gap-3 md:grid-cols-3">
            <select
              required
              value={manualForm.programId}
              onChange={(e) => setManualForm({ ...manualForm, programId: e.target.value })}
              className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
            >
              {programs.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.programCode} - {p.programName} ({p.academicYear})
                </option>
              ))}
            </select>
            <select
              value={manualForm.quotaType}
              onChange={(e) => setManualForm({ ...manualForm, quotaType: e.target.value })}
              className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
            >
              {['GENERAL', 'TFW', 'EWS', 'PMSSS', 'NRI', 'OCI', 'FN'].map((q) => (
                <option key={q} value={q}>
                  {q}
                </option>
              ))}
            </select>
            <input
              placeholder="Roll Number (e.g. 26COEP045)"
              value={manualForm.rollNumber}
              onChange={(e) => setManualForm({ ...manualForm, rollNumber: e.target.value })}
              className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
            />
            <input
              required
              maxLength={12}
              placeholder="12-Digit APAAR ID"
              value={manualForm.apaarId}
              onChange={(e) => setManualForm({ ...manualForm, apaarId: e.target.value })}
              className="rounded-lg border border-slate-300 px-3 py-2 font-mono text-xs"
            />
            <input
              required
              placeholder="Full Name"
              value={manualForm.fullName}
              onChange={(e) => setManualForm({ ...manualForm, fullName: e.target.value })}
              className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
            />
            <input
              required
              type="date"
              value={manualForm.dateOfBirth}
              onChange={(e) => setManualForm({ ...manualForm, dateOfBirth: e.target.value })}
              className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
            />
            <select
              value={manualForm.gender}
              onChange={(e) => setManualForm({ ...manualForm, gender: e.target.value })}
              className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
            >
              <option value="MALE">MALE</option>
              <option value="FEMALE">FEMALE</option>
              <option value="OTHER">OTHER</option>
            </select>
            <input
              placeholder="Domicile State (e.g. Maharashtra)"
              value={manualForm.domicileState}
              onChange={(e) => setManualForm({ ...manualForm, domicileState: e.target.value })}
              className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
            />
            <input
              placeholder="Nationality (e.g. INDIAN)"
              value={manualForm.nationality}
              onChange={(e) => setManualForm({ ...manualForm, nationality: e.target.value })}
              className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
            />
            <input
              type="email"
              placeholder="Email"
              value={manualForm.email}
              onChange={(e) => setManualForm({ ...manualForm, email: e.target.value })}
              className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
            />
            <input
              placeholder="Phone"
              value={manualForm.phone}
              onChange={(e) => setManualForm({ ...manualForm, phone: e.target.value })}
              className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
            />
            <button
              type="submit"
              className="rounded-lg bg-aicte-navy px-4 py-2 text-xs font-semibold text-white hover:bg-blue-900"
            >
              Run 6-Rule Validation & Save
            </button>
          </form>

          {manualResult && (
            <div
              className={`mt-4 rounded-xl p-4 text-xs ring-1 ${
                manualResult.enrollmentStatus === 'VERIFIED'
                  ? 'bg-emerald-50 text-emerald-900 ring-emerald-200'
                  : 'bg-red-50 text-red-900 ring-red-200'
              }`}
            >
              <p className="font-bold">
                Outcome: {manualResult.enrollmentStatus} ({manualResult.fullName})
              </p>
              <p className="mt-1">{manualResult.validationSummary}</p>
            </div>
          )}
        </div>
      )}

      {activeTab === 'queue' && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
              <thead className="bg-slate-50 font-semibold text-slate-600">
                <tr>
                  <th className="px-4 py-3">Student</th>
                  <th className="px-4 py-3">Program / Quota</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Source</th>
                  <th className="px-4 py-3">Validation Summary</th>
                  <th className="px-4 py-3">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {students.map((s) => (
                  <tr key={s.id}>
                    <td className="px-4 py-3">
                      <p className="font-bold text-slate-900">{s.fullName}</p>
                      <p className="font-mono text-[11px] text-slate-500">
                        APAAR: {s.apaarIdMasked} • Roll: {s.rollNumber || 'N/A'}
                      </p>
                    </td>
                    <td className="px-4 py-3">
                      <p className="font-semibold text-slate-800">{s.programCode}</p>
                      <p className="text-[11px] text-slate-500">
                        {s.academicYear} • {s.quotaType}
                      </p>
                    </td>
                    <td className="px-4 py-3">
                      <span
                        className={`rounded-full px-2.5 py-0.5 text-[11px] font-semibold ${
                          s.enrollmentStatus === 'VERIFIED'
                            ? 'bg-emerald-50 text-emerald-700'
                            : s.enrollmentStatus === 'PENDING_INSTITUTION_APPROVAL'
                            ? 'bg-amber-50 text-amber-800'
                            : 'bg-red-50 text-red-700'
                        }`}
                      >
                        {s.enrollmentStatus}
                      </span>
                    </td>
                    <td className="px-4 py-3 text-[11px] text-slate-600">{s.ingestionSource}</td>
                    <td className="max-w-xs px-4 py-3 text-[11px] text-slate-600">{s.validationSummary}</td>
                    <td className="px-4 py-3">
                      <div className="flex flex-wrap gap-2">
                        {(s.enrollmentStatus === 'PENDING_INSTITUTION_APPROVAL' ||
                          s.enrollmentStatus === 'QUARANTINED') && (
                          <>
                            <button
                              type="button"
                              onClick={() => handleApprove(s.id)}
                              className="inline-flex items-center gap-1 rounded bg-aicte-emerald px-2.5 py-1 text-[11px] font-semibold text-white"
                            >
                              <CheckCircle className="h-3 w-3" /> Approve
                            </button>
                            <button
                              type="button"
                              onClick={() => handleReject(s.id)}
                              className="inline-flex items-center gap-1 rounded bg-red-600 px-2.5 py-1 text-[11px] font-semibold text-white"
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
        </div>
      )}

      {activeTab === 'erp' && (
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm space-y-4">
          <h3 className="text-sm font-bold text-slate-900">
            Idempotent ERP / SIS Webhook Sync (`POST /api/v1/integrations/erp/students/batch`)
          </h3>
          <p className="text-xs text-slate-600">
            Send a sample ERP batch payload with an <code className="rounded bg-slate-100 px-1">X-Idempotency-Key</code> header. Re-sending the same key safely returns the original batch job without duplicate ingestion.
          </p>
          <div className="flex flex-wrap items-center gap-3">
            <input
              value={erpKey}
              onChange={(e) => setErpKey(e.target.value)}
              placeholder="X-Idempotency-Key"
              className="rounded-lg border border-slate-300 px-3 py-2 font-mono text-xs"
            />
            <button
              type="button"
              onClick={handleErpSyncTest}
              className="inline-flex items-center gap-1.5 rounded-lg bg-aicte-navy px-4 py-2 text-xs font-semibold text-white"
            >
              <Send className="h-4 w-4" /> Trigger ERP Batch Webhook
            </button>
          </div>
          {erpResult && (
            <div className="rounded-lg bg-slate-50 p-3 text-xs ring-1 ring-slate-200">
              <p className="font-bold">Batch ID: {erpResult.id}</p>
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
