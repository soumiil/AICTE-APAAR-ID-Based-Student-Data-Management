import { useEffect, useRef, useState } from 'react';
import {
  Shield,
  KeyRound,
  Lock,
  Fingerprint,
  RefreshCw,
  AlertCircle,
  CheckCircle2,
  Loader2,
  Copy,
  Check,
} from 'lucide-react';
import { authApi } from '../api/authApi';
import { useAuth } from '../context/AuthContext';

/**
 * Displays the authenticated user's decrypted identity metadata and active cryptographic controls.
 */
export default function SecurityProfilePage() {
  const { user } = useAuth();
  const [profile, setProfile] = useState(null);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState('');
  const [successMessage, setSuccessMessage] = useState('');
  const [copiedField, setCopiedField] = useState(null);
  const timerRef = useRef(null);

  const activeUser = profile || user;

  useEffect(() => {
    return () => {
      if (timerRef.current) {
        window.clearTimeout(timerRef.current);
      }
    };
  }, []);

  const handleCopy = async (field, value) => {
    if (!value || !navigator.clipboard?.writeText) {
      return;
    }
    try {
      await navigator.clipboard.writeText(value);
      setCopiedField(field);
      if (timerRef.current) {
        window.clearTimeout(timerRef.current);
      }
      timerRef.current = window.setTimeout(() => setCopiedField(null), 1500);
    } catch {
      setCopiedField(null);
    }
  };

  const handleRefreshProfile = async () => {
    setError('');
    setSuccessMessage('');
    setRefreshing(true);
    try {
      const response = await authApi.getProfile();
      if (response?.data) {
        setProfile(response.data);
        localStorage.setItem('apaar_user', JSON.stringify(response.data));
      }
      setSuccessMessage('Encrypted identity profile refreshed from server.');
    } catch (requestError) {
      setError(
        requestError.response?.data?.message || 'Failed to refresh encrypted security profile.'
      );
    } finally {
      setRefreshing(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-xl font-bold text-white">Security, Encryption & Identity Profile</h1>
          <p className="text-sm text-slate-400">
            Verified claims decoded from your stateless JWT and encrypted PostgreSQL profile
          </p>
        </div>

        <button
          type="button"
          disabled={refreshing}
          onClick={handleRefreshProfile}
          className="inline-flex items-center gap-2 rounded-lg border border-white/15 bg-white/10 px-3.5 py-2 text-xs font-semibold text-slate-200 shadow-sm transition hover:bg-white/15 hover:text-white disabled:cursor-not-allowed disabled:opacity-60"
        >
          {refreshing ? (
            <Loader2 className="h-3.5 w-3.5 animate-spin" />
          ) : (
            <RefreshCw className="h-3.5 w-3.5" />
          )}
          {refreshing ? 'Refreshing Profile...' : 'Refresh Profile'}
        </button>
      </div>

      {error && (
        <div className="flex items-start gap-2 rounded-lg bg-red-500/15 p-3 text-xs text-red-200 ring-1 ring-red-400/30">
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {successMessage && (
        <div className="flex items-start gap-2 rounded-lg bg-emerald-500/15 p-3 text-xs text-emerald-200 ring-1 ring-emerald-400/30">
          <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" />
          <span>{successMessage}</span>
        </div>
      )}

      <div className="grid gap-6 md:grid-cols-2">
        <div className="glass-card rounded-xl p-6">
          <div className="mb-4 flex items-center gap-2 border-b border-white/10 pb-3">
            <Fingerprint className="h-5 w-5 text-blue-400" />
            <h2 className="text-base font-bold text-white">Account & Tenant Metadata</h2>
          </div>
          <dl className="space-y-3 text-sm">
            <div className="flex items-start justify-between gap-3">
              <dt className="shrink-0 text-slate-400">User ID</dt>
              <dd className="flex min-w-0 items-center gap-2 text-right">
                <span className="break-all font-mono text-xs text-slate-200">{activeUser?.id}</span>
                {activeUser?.id && (
                  <button
                    type="button"
                    onClick={() => handleCopy('userId', activeUser.id)}
                    aria-label="Copy User ID"
                    className="inline-flex shrink-0 items-center gap-1 rounded border border-white/15 bg-white/10 px-1.5 py-0.5 text-[11px] font-medium text-slate-200 transition hover:bg-white/20 hover:text-white"
                  >
                    {copiedField === 'userId' ? (
                      <>
                        <Check className="h-3 w-3 text-emerald-400" />
                        Copied
                      </>
                    ) : (
                      <>
                        <Copy className="h-3 w-3" />
                        Copy
                      </>
                    )}
                  </button>
                )}
              </dd>
            </div>
            <div className="flex justify-between gap-4">
              <dt className="text-slate-400">Full Name</dt>
              <dd className="font-semibold text-white">{activeUser?.fullName}</dd>
            </div>
            <div className="flex justify-between gap-4">
              <dt className="text-slate-400">Email (Decrypted)</dt>
              <dd className="truncate font-medium text-slate-200">{activeUser?.email}</dd>
            </div>
            <div className="flex justify-between gap-4">
              <dt className="text-slate-400">Phone (Decrypted)</dt>
              <dd className="font-medium text-slate-200">{activeUser?.phone || 'Not provided'}</dd>
            </div>
            <div className="flex justify-between gap-4">
              <dt className="text-slate-400">Masked APAAR ID</dt>
              <dd className="font-mono text-xs text-slate-200">
                {activeUser?.apaarIdMasked || 'Not linked'}
              </dd>
            </div>
            <div className="flex justify-between gap-4">
              <dt className="text-slate-400">Assigned Role</dt>
              <dd className="rounded bg-blue-500/20 px-2 py-0.5 font-mono text-xs font-semibold text-blue-300 ring-1 ring-blue-400/30">
                {activeUser?.role}
              </dd>
            </div>
            <div className="flex items-start justify-between gap-3">
              <dt className="shrink-0 text-slate-400">Institution Tenant ID</dt>
              <dd className="flex min-w-0 items-center gap-2 text-right">
                <span className="break-all font-mono text-xs text-slate-200">
                  {activeUser?.institutionId || 'N/A'}
                </span>
                {activeUser?.institutionId && (
                  <button
                    type="button"
                    onClick={() => handleCopy('institutionId', activeUser.institutionId)}
                    aria-label="Copy Institution Tenant ID"
                    className="inline-flex shrink-0 items-center gap-1 rounded border border-white/15 bg-white/10 px-1.5 py-0.5 text-[11px] font-medium text-slate-200 transition hover:bg-white/20 hover:text-white"
                  >
                    {copiedField === 'institutionId' ? (
                      <>
                        <Check className="h-3 w-3 text-emerald-400" />
                        Copied
                      </>
                    ) : (
                      <>
                        <Copy className="h-3 w-3" />
                        Copy
                      </>
                    )}
                  </button>
                )}
              </dd>
            </div>
          </dl>
        </div>

        <div className="glass-card rounded-xl p-6">
          <div className="mb-4 flex items-center gap-2 border-b border-white/10 pb-3">
            <Shield className="h-5 w-5 text-emerald-400" />
            <h2 className="text-base font-bold text-white">Cryptographic Controls Active</h2>
          </div>
          <div className="space-y-4 text-sm">
            <div className="flex items-start gap-3 rounded-lg border border-white/10 bg-white/[0.04] p-3">
              <Lock className="mt-0.5 h-4 w-4 shrink-0 text-emerald-400" />
              <div>
                <p className="font-semibold text-white">AES-256-GCM Attribute Encryption</p>
                <p className="text-xs text-slate-300">
                  PII columns (email, phone, APAAR ID, MFA secret) are encrypted in PostgreSQL with per-row random 96-bit IVs and 128-bit GCM tags.
                </p>
              </div>
            </div>
            <div className="flex items-start gap-3 rounded-lg border border-white/10 bg-white/[0.04] p-3">
              <KeyRound className="mt-0.5 h-4 w-4 shrink-0 text-blue-400" />
              <div>
                <p className="font-semibold text-white">
                  MFA Enforcement: {activeUser?.mfaEnabled ? 'ENABLED' : 'OPTIONAL'}
                </p>
                <p className="text-xs text-slate-300">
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
