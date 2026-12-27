import { Shield, KeyRound, Lock, Fingerprint } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

/**
 * Displays the authenticated user's decrypted identity metadata and active cryptographic controls.
 */
export default function SecurityProfilePage() {
  const { user } = useAuth();

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold text-slate-900">Security, Encryption & Identity Profile</h1>
        <p className="text-sm text-slate-500">
          Verified claims decoded from your stateless JWT and encrypted PostgreSQL profile
        </p>
      </div>

      <div className="grid gap-6 md:grid-cols-2">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center gap-2 border-b border-slate-100 pb-3">
            <Fingerprint className="h-5 w-5 text-aicte-blue" />
            <h2 className="text-base font-bold text-slate-900">Account & Tenant Metadata</h2>
          </div>
          <dl className="space-y-3 text-sm">
            <div className="flex justify-between">
              <dt className="text-slate-500">User ID</dt>
              <dd className="font-mono text-xs text-slate-800">{user?.id}</dd>
            </div>
            <div className="flex justify-between">
              <dt className="text-slate-500">Full Name</dt>
              <dd className="font-semibold text-slate-900">{user?.fullName}</dd>
            </div>
            <div className="flex justify-between">
              <dt className="text-slate-500">Email (Decrypted)</dt>
              <dd className="font-medium text-slate-800">{user?.email}</dd>
            </div>
            <div className="flex justify-between">
              <dt className="text-slate-500">Phone (Decrypted)</dt>
              <dd className="font-medium text-slate-800">{user?.phone || 'Not provided'}</dd>
            </div>
            <div className="flex justify-between">
              <dt className="text-slate-500">Masked APAAR ID</dt>
              <dd className="font-mono text-xs text-slate-800">
                {user?.apaarIdMasked || 'Not linked'}
              </dd>
            </div>
            <div className="flex justify-between">
              <dt className="text-slate-500">Assigned Role</dt>
              <dd className="rounded bg-blue-50 px-2 py-0.5 font-mono text-xs font-semibold text-aicte-blue">
                {user?.role}
              </dd>
            </div>
            <div className="flex justify-between">
              <dt className="text-slate-500">Institution Tenant ID</dt>
              <dd className="font-mono text-xs text-slate-800">
                {user?.institutionId || 'N/A'}
              </dd>
            </div>
          </dl>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center gap-2 border-b border-slate-100 pb-3">
            <Shield className="h-5 w-5 text-aicte-emerald" />
            <h2 className="text-base font-bold text-slate-900">Cryptographic Controls Active</h2>
          </div>
          <div className="space-y-4 text-sm">
            <div className="flex items-start gap-3 rounded-lg bg-slate-50 p-3">
              <Lock className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
              <div>
                <p className="font-semibold text-slate-800">AES-256-GCM Attribute Encryption</p>
                <p className="text-xs text-slate-600">
                  PII columns (email, phone, APAAR ID, MFA secret) are encrypted in PostgreSQL with per-row random 96-bit IVs and 128-bit GCM tags.
                </p>
              </div>
            </div>
            <div className="flex items-start gap-3 rounded-lg bg-slate-50 p-3">
              <KeyRound className="mt-0.5 h-4 w-4 shrink-0 text-aicte-blue" />
              <div>
                <p className="font-semibold text-slate-800">
                  MFA Enforcement: {user?.mfaEnabled ? 'ENABLED' : 'OPTIONAL'}
                </p>
                <p className="text-xs text-slate-600">
                  SUPER_ADMIN and COLLEGE_ADMINISTRATION sessions require 6-digit OTP verification before JWT issuance.
                </p>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
