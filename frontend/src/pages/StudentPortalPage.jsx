import { useEffect, useState } from 'react';
import { QrCode, FileDown, ShieldCheck, ShieldOff, Send, Award } from 'lucide-react';
import { institutionApi } from '../api/institutionApi';
import { studentApi } from '../api/studentApi';
import { verificationApi } from '../api/verificationApi';
import { useAuth } from '../context/AuthContext';
import { downloadBlob } from '../utils/downloadBlob';

export default function StudentPortalPage() {
  const { user } = useAuth();
  const [institutions, setInstitutions] = useState([]);
  const [programs, setPrograms] = useState([]);
  const [submissions, setSubmissions] = useState([]);
  const [consents, setConsents] = useState([]);

  const [credential, setCredential] = useState(null);
  const [qrUrl, setQrUrl] = useState('');
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [form, setForm] = useState({
    institutionId: '',
    programId: '',
    academicYear: '2026-27',
    quotaType: 'GENERAL',
    rollNumber: '',
    apaarId: '',
    fullName: user?.fullName || '',
    dateOfBirth: '',
    gender: 'MALE',
    email: user?.email || '',
    phone: user?.phone || '',
    domicileState: 'Maharashtra',
    nationality: 'INDIAN',
  });

  const [consentForm, setConsentForm] = useState({
    verifierScope: 'PUBLIC_QR',
    expiresInDays: 30,
  });

  const loadData = async () => {
    try {
      const [instRes, subRes, conRes] = await Promise.all([
        institutionApi.listInstitutions(),
        studentApi.mySubmissions(),
        verificationApi.listMyConsents(),
      ]);
      const instList = instRes.data || [];
      setInstitutions(instList);
      if (instList.length > 0 && !form.institutionId) {
        setForm((p) => ({ ...p, institutionId: instList[0].id }));
      }
      setSubmissions(subRes.data || []);
      setConsents(conRes.data || []);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load student portal');
    }
  };

  useEffect(() => {
    loadData();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    return () => {
      if (qrUrl) URL.revokeObjectURL(qrUrl);
    };
  }, [qrUrl]);

  useEffect(() => {
    if (form.institutionId) {
      institutionApi
        .listPrograms(form.institutionId)
        .then((res) => {
          const list = res.data || [];
          setPrograms(list);
          if (list.length > 0) {
            setForm((p) => ({ ...p, programId: list[0].id }));
          }
        })
        .catch((err) => {
          setError(err.response?.data?.message || 'Failed to load programs for institution');
        });
    }
  }, [form.institutionId]);

  const handleSubmitProfile = async (e) => {
    e.preventDefault();
    setError('');
    setBanner('');
    const trimmedApaar = form.apaarId.trim();
    if (!/^\d{12}$/.test(trimmedApaar)) {
      setError('APAAR ID must be exactly 12 digits.');
      return;
    }
    const payload = {
      ...form,
      apaarId: trimmedApaar,
      rollNumber: form.rollNumber.trim(),
      fullName: form.fullName.trim(),
      email: form.email.trim(),
      phone: form.phone.trim(),
    };
    try {
      await studentApi.submitSelfService(payload);
      setBanner('APAAR profile submitted and queued for Institution Nodal Officer approval.');
      await loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Submission failed');
    }
  };

  const handleLoadCredential = async (studentRecordId) => {
    setError('');
    try {
      const credRes = await verificationApi.issueCredential(studentRecordId);
      setCredential(credRes.data);
      const qrBlob = await verificationApi.fetchQrBlob(studentRecordId);
      if (qrUrl) URL.revokeObjectURL(qrUrl);
      setQrUrl(URL.createObjectURL(qrBlob));
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load credential');
    }
  };

  const handleDownloadCertificate = async (studentRecordId) => {
    setError('');
    try {
      const blob = await verificationApi.downloadCertificatePdf(studentRecordId);
      downloadBlob(blob, `aicte-apaar-certificate-${studentRecordId}.pdf`);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to download certificate PDF');
    }
  };

  const handleGrantConsent = async (studentRecordId) => {
    setError('');
    setBanner('');
    try {
      await verificationApi.grantConsent({
        studentRecordId,
        verifierScope: consentForm.verifierScope,
        expiresInDays: Number(consentForm.expiresInDays),
      });
      setBanner('DPDP consent granted. External verifiers can now verify your JWS credential.');
      await loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to grant consent');
    }
  };

  const handleRevokeConsent = async (consentId) => {
    setError('');
    setBanner('');
    try {
      await verificationApi.revokeConsent(consentId);
      setBanner('DPDP consent immediately revoked and verification cache cleared.');
      await loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to revoke consent');
    }
  };

  const verifiedRecord = submissions.find((s) => s.enrollmentStatus === 'VERIFIED');

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold text-slate-900">
          Student Self-Service, Verifiable Credentials & DPDP Consent
        </h1>
        <p className="text-sm text-slate-500">
          Submit your APAAR-linked enrollment profile, download RS256 JWS QR certificates, and control DPDP verifier consent.
        </p>
      </div>

      {error && (
        <div className="rounded-lg bg-red-50 p-3 text-xs text-red-700 ring-1 ring-red-200">{error}</div>
      )}
      {banner && (
        <div className="rounded-lg bg-emerald-50 p-3 text-xs text-emerald-800 ring-1 ring-emerald-200">
          {banner}
        </div>
      )}

      <div className="grid gap-6 lg:grid-cols-2">
        {/* Verifiable Credential & QR Card */}
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm space-y-4">
          <div className="flex items-center justify-between border-b border-slate-100 pb-3">
            <h2 className="flex items-center gap-2 text-sm font-bold text-slate-900">
              <Award className="h-4 w-4 text-aicte-saffron" />
              My Verified Enrollment & Credentials
            </h2>
          </div>

          {submissions.length === 0 ? (
            <p className="text-xs text-slate-500">No enrollment records linked yet. Submit your profile below.</p>
          ) : (
            <div className="space-y-3">
              {submissions.map((sub) => (
                <div key={sub.id} className="rounded-lg border border-slate-200 p-3 text-xs">
                  <div className="flex items-center justify-between">
                    <span className="font-bold text-slate-900">{sub.institutionName}</span>
                    <span
                      className={`rounded-full px-2 py-0.5 text-[11px] font-semibold ${
                        sub.enrollmentStatus === 'VERIFIED'
                          ? 'bg-emerald-50 text-emerald-700'
                          : 'bg-amber-50 text-amber-800'
                      }`}
                    >
                      {sub.enrollmentStatus}
                    </span>
                  </div>
                  <p className="mt-1 text-slate-600">
                    {sub.programCode} ({sub.academicYear}) • Quota: {sub.quotaType} • Roll: {sub.rollNumber || 'Pending'}
                  </p>
                  {sub.enrollmentStatus === 'VERIFIED' && (
                    <div className="mt-3 flex flex-wrap gap-2">
                      <button
                        type="button"
                        onClick={() => handleLoadCredential(sub.id)}
                        className="inline-flex items-center gap-1 rounded-lg bg-aicte-navy px-3 py-1.5 font-semibold text-white"
                      >
                        <QrCode className="h-3.5 w-3.5" /> View JWS & QR
                      </button>
                      <button
                        type="button"
                        onClick={() => handleDownloadCertificate(sub.id)}
                        className="inline-flex items-center gap-1 rounded-lg bg-aicte-emerald px-3 py-1.5 font-semibold text-white"
                      >
                        <FileDown className="h-3.5 w-3.5" /> Download PDF Certificate
                      </button>
                    </div>
                  )}
                </div>
              ))}
            </div>
          )}

          {credential && (
            <div className="rounded-xl bg-slate-50 p-4 ring-1 ring-slate-200 space-y-3">
              <div className="flex flex-wrap items-center gap-4">
                {qrUrl && <img src={qrUrl} alt="Credential QR" className="h-32 w-32 rounded-lg bg-white p-1 shadow" />}
                <div className="flex-1 text-xs space-y-1">
                  <p className="font-bold text-slate-900">RS256 JWS Verifiable Credential</p>
                  <p className="break-all font-mono text-[11px] text-slate-600">
                    Hash: {credential.credentialHash}
                  </p>
                  <p className="font-mono text-[11px] text-aicte-blue">{credential.qrPayload}</p>
                </div>
              </div>
            </div>
          )}
        </div>

        {/* DPDP Consent Manager */}
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm space-y-4">
          <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
            <ShieldCheck className="h-4 w-4 text-aicte-emerald" />
            <h2 className="text-sm font-bold text-slate-900">DPDP Consent Control Center</h2>
          </div>

          {verifiedRecord && (
            <div className="flex flex-wrap items-center gap-2 rounded-lg bg-slate-50 p-3">
              <input
                value={consentForm.verifierScope}
                onChange={(e) => setConsentForm({ ...consentForm, verifierScope: e.target.value })}
                placeholder="Verifier Scope (e.g. PUBLIC_QR or Infosys BGV)"
                className="flex-1 rounded border border-slate-300 bg-white px-2.5 py-1.5 text-xs"
              />
              <input
                type="number"
                min={1}
                value={consentForm.expiresInDays}
                onChange={(e) => setConsentForm({ ...consentForm, expiresInDays: e.target.value })}
                className="w-20 rounded border border-slate-300 bg-white px-2 py-1.5 text-xs"
              />
              <button
                type="button"
                onClick={() => handleGrantConsent(verifiedRecord.id)}
                className="rounded-lg bg-aicte-emerald px-3 py-1.5 text-xs font-semibold text-white"
              >
                Grant Consent
              </button>
            </div>
          )}

          <div className="space-y-2">
            {consents.length === 0 ? (
              <p className="text-xs text-slate-500">No DPDP consents configured.</p>
            ) : (
              consents.map((c) => (
                <div key={c.id} className="flex items-center justify-between rounded-lg border border-slate-200 p-3 text-xs">
                  <div>
                    <p className="font-bold text-slate-900">Scope: {c.verifierScope}</p>
                    <p className="font-mono text-[11px] text-slate-500">Token: {c.consentToken}</p>
                    <p className="text-[11px] text-slate-500">
                      Status:{' '}
                      <span className={c.active ? 'font-semibold text-emerald-700' : 'font-semibold text-red-600'}>
                        {c.active ? 'ACTIVE' : 'REVOKED'}
                      </span>
                    </p>
                  </div>
                  {c.active && (
                    <button
                      type="button"
                      onClick={() => handleRevokeConsent(c.id)}
                      className="inline-flex items-center gap-1 rounded-lg bg-red-600 px-3 py-1.5 font-semibold text-white hover:bg-red-700"
                    >
                      <ShieldOff className="h-3.5 w-3.5" /> Revoke Now
                    </button>
                  )}
                </div>
              ))
            )}
          </div>
        </div>
      </div>

      {/* Self-Service Submission Form */}
      <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <h2 className="mb-4 text-sm font-bold text-slate-900">Submit / Update APAAR Self-Service Profile</h2>
        <form onSubmit={handleSubmitProfile} className="grid gap-3 md:grid-cols-3">
          <select
            value={form.institutionId}
            onChange={(e) => setForm({ ...form, institutionId: e.target.value })}
            className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
          >
            {institutions.map((i) => (
              <option key={i.id} value={i.id}>
                {i.name}
              </option>
            ))}
          </select>
          <select
            value={form.programId}
            onChange={(e) => setForm({ ...form, programId: e.target.value })}
            className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
          >
            {programs.map((p) => (
              <option key={p.id} value={p.id}>
                {p.programCode} - {p.programName}
              </option>
            ))}
          </select>
          <select
            value={form.quotaType}
            onChange={(e) => setForm({ ...form, quotaType: e.target.value })}
            className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
          >
            {['GENERAL', 'TFW', 'EWS', 'PMSSS', 'NRI', 'OCI', 'FN'].map((q) => (
              <option key={q} value={q}>
                {q}
              </option>
            ))}
          </select>
          <input
            required
            maxLength={12}
            placeholder="12-Digit APAAR ID"
            value={form.apaarId}
            onChange={(e) => setForm({ ...form, apaarId: e.target.value })}
            className="rounded-lg border border-slate-300 px-3 py-2 font-mono text-xs"
          />
          <input
            required
            placeholder="Full Legal Name"
            value={form.fullName}
            onChange={(e) => setForm({ ...form, fullName: e.target.value })}
            className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
          />
          <input
            required
            type="date"
            value={form.dateOfBirth}
            onChange={(e) => setForm({ ...form, dateOfBirth: e.target.value })}
            className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
          />
          <select
            value={form.gender}
            onChange={(e) => setForm({ ...form, gender: e.target.value })}
            className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
          >
            <option value="MALE">MALE</option>
            <option value="FEMALE">FEMALE</option>
            <option value="OTHER">OTHER</option>
          </select>
          <input
            placeholder="Domicile State"
            value={form.domicileState}
            onChange={(e) => setForm({ ...form, domicileState: e.target.value })}
            className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
          />
          <button
            type="submit"
            className="inline-flex items-center justify-center gap-1.5 rounded-lg bg-aicte-blue px-4 py-2 text-xs font-semibold text-white"
          >
            <Send className="h-3.5 w-3.5" /> Submit for Institution Approval
          </button>
        </form>
      </div>
    </div>
  );
}
