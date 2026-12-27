import { Link } from 'react-router-dom';
import { Shield, Lock, FileSearch, Building2, UserCheck, Key } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { ROUTES } from '../utils/constants';

const ROLE_CAPABILITIES = {
  SUPER_ADMIN: [
    'Platform-wide oversight across all AICTE approved institutions, programs, and quotas',
    'Inspect full SHA-256 hash-chained audit logs and execute cryptographic chain integrity verification',
    'National, state, and university admission compliance monitoring & Z-score anomaly detection',
    'Generate parameterized PDF, XLSX, and CSV regulatory policy reports',
  ],
  COLLEGE_ADMINISTRATION: [
    'Strict tenant-scoped access bound to assigned institution_id',
    'Manage approved programs, intake limits, and General/TFW/EWS/PMSSS/NRI/OCI/FN quotas',
    'Ingest bulk CSV/XLSX student records, manual entries, and approve student self-submissions',
    'Inspect tenant-scoped audit trail events and download row-level validation error reports',
  ],
  STUDENT: [
    'Submit and update APAAR-linked demographic and enrollment details for institution approval',
    'View JWS-signed verifiable academic credentials and ZXing QR codes',
    'Explicitly grant, time-bound, or immediately revoke DPDP consent for external verifiers',
  ],
  EXTERNAL_VERIFIER: [
    'Consent-gated read-only verification via APAAR ID, credential hash, or scanned QR payload',
    'Verify RS256 JWS cryptographic signature validity in under 500 ms',
    'Every verification lookup is immutably recorded in the platform audit ledger',
  ],
};

/**
 * Role-specific landing workspace displaying quick navigation actions,
 * security posture cards, and authorized RBAC capabilities.
 */
export default function RoleWorkspacePage() {
  const { user } = useAuth();
  const capabilities = ROLE_CAPABILITIES[user?.role] || [];

  return (
    <div className="space-y-6">
      <div className="rounded-2xl bg-gradient-to-r from-aicte-navy to-blue-900 p-6 text-white shadow-lg">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-white/10 px-3 py-1 text-xs font-semibold text-orange-300">
              <UserCheck className="h-3.5 w-3.5" />
              Active Session: {user?.role}
            </span>
            <h1 className="mt-2 text-2xl font-bold">Welcome, {user?.fullName}</h1>
            <p className="mt-1 text-sm text-slate-300">
              Your identity, RBAC claims, and tenant boundary are cryptographically verified.
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            {user?.role === 'SUPER_ADMIN' && (
              <Link
                to={ROUTES.BUREAU_ANALYTICS}
                className="inline-flex items-center gap-2 rounded-xl bg-aicte-blue px-4 py-2.5 text-sm font-semibold text-white shadow transition hover:bg-blue-700"
              >
                Bureau Dashboard
              </Link>
            )}
            {user?.role === 'COLLEGE_ADMINISTRATION' && (
              <Link
                to={ROUTES.STUDENTS_INGESTION}
                className="inline-flex items-center gap-2 rounded-xl bg-aicte-blue px-4 py-2.5 text-sm font-semibold text-white shadow transition hover:bg-blue-700"
              >
                Student Ingestion & Validation
              </Link>
            )}
            {user?.role === 'STUDENT' && (
              <Link
                to={ROUTES.STUDENT_PORTAL}
                className="inline-flex items-center gap-2 rounded-xl bg-aicte-emerald px-4 py-2.5 text-sm font-semibold text-white shadow transition hover:bg-emerald-700"
              >
                My Credentials & DPDP Consent
              </Link>
            )}
            {user?.role === 'EXTERNAL_VERIFIER' && (
              <Link
                to={ROUTES.VERIFY}
                className="inline-flex items-center gap-2 rounded-xl bg-aicte-emerald px-4 py-2.5 text-sm font-semibold text-white shadow transition hover:bg-emerald-700"
              >
                Open Verification Portal
              </Link>
            )}
            {(user?.role === 'SUPER_ADMIN' || user?.role === 'COLLEGE_ADMINISTRATION') && (
              <Link
                to={ROUTES.AUDIT_TRAIL}
                className="inline-flex items-center gap-2 rounded-xl bg-aicte-saffron px-4 py-2.5 text-sm font-semibold text-white shadow transition hover:bg-orange-700"
              >
                <FileSearch className="h-4 w-4" />
                Inspect Audit Trail
              </Link>
            )}
          </div>
        </div>
      </div>

      <div className="grid gap-5 md:grid-cols-3">
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-emerald-50 text-emerald-600">
              <Lock className="h-5 w-5" />
            </div>
            <div>
              <p className="text-xs font-medium text-slate-500">PII Encryption at Rest</p>
              <p className="text-base font-bold text-slate-900">AES-256-GCM</p>
            </div>
          </div>
          <p className="mt-3 text-xs text-slate-600">
            Email, phone, and APAAR ID are encrypted with unique 96-bit IVs and indexed via deterministic HMAC-SHA256 blind hashes.
          </p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-blue-50 text-aicte-blue">
              <Key className="h-5 w-5" />
            </div>
            <div>
              <p className="text-xs font-medium text-slate-500">Authentication Posture</p>
              <p className="text-base font-bold text-slate-900">
                {user?.mfaEnabled ? 'JWT + 6-Digit MFA' : 'Stateless JWT'}
              </p>
            </div>
          </div>
          <p className="mt-3 text-xs text-slate-600">
            Stateless Bearer access tokens paired with DB-backed revocable refresh tokens.
          </p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-orange-50 text-aicte-saffron">
              <Building2 className="h-5 w-5" />
            </div>
            <div>
              <p className="text-xs font-medium text-slate-500">Tenant Scope</p>
              <p className="truncate font-mono text-xs font-bold text-slate-900">
                {user?.institutionId || (user?.role === 'SUPER_ADMIN' ? 'GLOBAL_AICTE_SCOPE' : 'USER_OWNED_SCOPE')}
              </p>
            </div>
          </div>
          <p className="mt-3 text-xs text-slate-600">
            Enforced via Spring Security @PreAuthorize guards and TenantSecurityService.
          </p>
        </div>
      </div>

      <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
          <Shield className="h-5 w-5 text-aicte-blue" />
          <h3 className="text-base font-bold text-slate-900">
            Authorized Capabilities for {user?.role}
          </h3>
        </div>
        <ul className="mt-4 space-y-2.5">
          {capabilities.map((capability, index) => (
            <li key={index} className="flex items-start gap-2.5 text-sm text-slate-700">
              <span className="mt-1.5 h-2 w-2 shrink-0 rounded-full bg-aicte-emerald" />
              <span>{capability}</span>
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}
