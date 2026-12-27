import { useEffect, useState } from 'react';
import { QrCode, FileDown, ShieldCheck, ShieldOff, Send, Award, GraduationCap } from 'lucide-react';
import { institutionApi } from '../api/institutionApi';
import { studentApi } from '../api/studentApi';
import { verificationApi } from '../api/verificationApi';
import { useAuth } from '../context/AuthContext';
import EmptyState from '../components/EmptyState';
import LoadingSkeleton from '../components/LoadingSkeleton';
import StatusBadge from '../components/StatusBadge';
import {
  CONSENT_STATUS_LABELS,
  DEFAULT_ACADEMIC_YEAR,
  ENROLLMENT_STATUS,
  ENROLLMENT_STATUS_LABELS,
  GENDER_OPTIONS,
  QUOTA_TYPES,
} from '../utils/constants';
import { downloadBlob } from '../utils/downloadBlob';

/**
 * Student self-service portal for submitting APAAR-linked enrollment profiles,
 * viewing verifiable JWS credentials and QR codes, and managing DPDP consents.
 */
export default function StudentPortalPage() {
  const { user } = useAuth();
  const [institutions, setInstitutions] = useState([]);
  const [programs, setPrograms] = useState([]);
  const [submissions, setSubmissions] = useState([]);
  const [consents, setConsents] = useState([]);

  const [credential, setCredential] = useState(null);
  const [qrUrl, setQrUrl] = useState('');
  const [loadingData, setLoadingData] = useState(true);
  const [error, setError] = useState('');
  const [banner, setBanner] = useState('');

  const [form, setForm] = useState({
    institutionId: '',
    programId: '',
    academicYear: DEFAULT_ACADEMIC_YEAR,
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
    setLoadingData(true);
    try {
      const [institutionsResponse, submissionsResponse, consentsResponse] = await Promise.all([
        institutionApi.listInstitutions(),
        studentApi.mySubmissions(),
        verificationApi.listMyConsents(),
      ]);
      const instList = institutionsResponse.data || [];
      setInstitutions(instList);
      if (instList.length > 0 && !form.institutionId) {
        setForm((previous) => ({ ...previous, institutionId: instList[0].id }));
      }
      setSubmissions(submissionsResponse.data || []);
      setConsents(consentsResponse.data || []);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Failed to load student portal');
    } finally {
      setLoadingData(false);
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
        .then((response) => {
          const list = response.data || [];
          setPrograms(list);
          if (list.length > 0) {
            setForm((previous) => ({ ...previous, programId: list[0].id }));
          }
        })
        .catch((requestError) => {
          setError(requestError.response?.data?.message || 'Failed to load programs for institution');
        });
    }
  }, [form.institutionId]);

  const handleSubmitProfile = async (event) => {
    event.preventDefault();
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
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Submission failed');
    }
  };

  const handleLoadCredential = async (studentRecordId) => {
    setError('');
    try {
      const credentialResponse = await verificationApi.issueCredential(studentRecordId);
      setCredential(credentialResponse.data);
      const qrBlob = await verificationApi.fetchQrBlob(studentRecordId);
      if (qrUrl) URL.revokeObjectURL(qrUrl);
      setQrUrl(URL.createObjectURL(qrBlob));
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Failed to load credential');
    }
  };

  const handleDownloadCertificate = async (studentRecordId) => {
    setError('');
    try {
      const blob = await verificationApi.downloadCertificatePdf(studentRecordId);
      downloadBlob(blob, `aicte-apaar-certificate-${studentRecordId}.pdf`);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Failed to download certificate PDF');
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
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Failed to grant consent');
    }
  };

  const handleRevokeConsent = async (consentId) => {
    setError('');
    setBanner('');
    try {
      await verificationApi.revokeConsent(consentId);
      setBanner('DPDP consent immediately revoked and verification cache cleared.');
      await loadData();
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Failed to revoke consent');
    }
  };

  const verifiedRecord = submissions.find(
    (submission) => submission.enrollmentStatus === ENROLLMENT_STATUS.VERIFIED
  );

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
        <div className="glass-card rounded-xl p-5 space-y-4">
          <div className="flex items-center justify-between border-b border-slate-100 pb-3">
            <h2 className="flex items-center gap-2 text-sm font-bold text-slate-900">
              <Award className="h-4 w-4 text-aicte-saffron" />
              My Verified Enrollment & Credentials
            </h2>
          </div>

          {loadingData ? (
            <LoadingSkeleton variant="cards" count={2} className="md:grid-cols-1" />
          ) : submissions.length === 0 ? (
            <EmptyState
              icon={GraduationCap}
              title="No enrollment records linked yet"
              subtitle="Submit your APAAR-linked enrollment profile below to queue it for Institution Nodal Officer approval."
            />
          ) : (
            <div className="space-y-3">
              {submissions.map((submission) => (
                <div key={submission.id} className="rounded-lg border border-slate-200 bg-white/95 p-3.5 text-xs">
                  <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
                    <span className="font-bold text-slate-900">{submission.institutionName}</span>
                    <StatusBadge
                      status={submission.enrollmentStatus}
                      label={ENROLLMENT_STATUS_LABELS[submission.enrollmentStatus] || submission.enrollmentStatus}
                    />
                  </div>
                  <p className="mt-1.5 leading-relaxed text-slate-600">
                    {submission.programCode} ({submission.academicYear}) • Quota: {submission.quotaType} • Roll:{' '}
                    {submission.rollNumber || 'Pending'}
                  </p>
                  {submission.enrollmentStatus === ENROLLMENT_STATUS.VERIFIED && (
                    <div className="mt-3 flex flex-col gap-2 sm:flex-row sm:flex-wrap">
                      <button
                        type="button"
                        onClick={() => handleLoadCredential(submission.id)}
                        className="inline-flex items-center justify-center gap-1.5 rounded-lg bg-aicte-navy px-3 py-2 font-semibold text-white transition hover:bg-blue-900"
                      >
                        <QrCode className="h-3.5 w-3.5" /> View JWS & QR
                      </button>
                      <button
                        type="button"
                        onClick={() => handleDownloadCertificate(submission.id)}
                        className="inline-flex items-center justify-center gap-1.5 rounded-lg bg-aicte-emerald px-3 py-2 font-semibold text-white transition hover:bg-emerald-700"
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
        <div className="glass-card rounded-xl p-5 space-y-4">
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

          <div className="space-y-2.5">
            {loadingData ? (
              <LoadingSkeleton variant="cards" count={2} className="md:grid-cols-1" />
            ) : consents.length === 0 ? (
              <EmptyState
                icon={ShieldCheck}
                title="No DPDP consents configured"
                subtitle="Grant consent for a verified enrollment record to allow external verifiers to inspect your credential."
              />
            ) : (
              consents.map((consent) => (
                <div
                  key={consent.id}
                  className="flex flex-col gap-3 rounded-lg border border-slate-200 bg-white/95 p-3.5 text-xs sm:flex-row sm:items-center sm:justify-between"
                >
                  <div className="min-w-0 space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <p className="font-bold text-slate-900">Scope: {consent.verifierScope}</p>
                      <StatusBadge
                        status={consent.active ? 'active' : 'revoked'}
                        label={consent.active ? CONSENT_STATUS_LABELS.ACTIVE : CONSENT_STATUS_LABELS.REVOKED}
                      />
                    </div>
                    <p className="break-all font-mono text-[11px] text-slate-500">Token: {consent.consentToken}</p>
                  </div>
                  {consent.active && (
                    <button
                      type="button"
                      onClick={() => handleRevokeConsent(consent.id)}
                      className="inline-flex shrink-0 items-center justify-center gap-1.5 rounded-lg bg-red-600 px-3 py-2 font-semibold text-white transition hover:bg-red-700"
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
      <div className="glass-panel rounded-xl p-6">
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
            onChange={(event) => setForm({ ...form, quotaType: event.target.value })}
            className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
          >
            {QUOTA_TYPES.map((quota) => (
              <option key={quota} value={quota}>
                {quota}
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
            onChange={(event) => setForm({ ...form, gender: event.target.value })}
            className="rounded-lg border border-slate-300 px-3 py-2 text-xs"
          >
            {GENDER_OPTIONS.map((genderOption) => (
              <option key={genderOption} value={genderOption}>
                {genderOption}
              </option>
            ))}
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
