import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ShieldCheck, ShieldX, Search, Zap, ArrowLeft, RotateCcw } from 'lucide-react';
import { verificationApi } from '../api/verificationApi';
import { useAuth } from '../context/AuthContext';
import EmptyState from '../components/EmptyState';
import LoadingSkeleton from '../components/LoadingSkeleton';
import StatusBadge from '../components/StatusBadge';
import { ROUTES, VERIFICATION_ATTRIBUTE_LABELS } from '../utils/constants';

function formatAttributeLabel(key) {
  return (
    VERIFICATION_ATTRIBUTE_LABELS[key] ||
    key.replace(/([A-Z])/g, ' $1').replace(/^./, (character) => character.toUpperCase())
  );
}

/**
 * External credential verification portal supporting APAAR ID,
 * SHA-256 credential hash, and QR payload lookups with DPDP consent checks.
 */
export default function VerificationPortalPage() {
  const { isAuthenticated } = useAuth();
  const [lookupKey, setLookupKey] = useState('100000000016');
  const [consentToken, setConsentToken] = useState('');
  const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const handleVerify = async (event) => {
    event.preventDefault();
    const trimmedKey = lookupKey.trim();
    if (!trimmedKey) {
      setError('Please enter an APAAR ID, credential hash, or QR payload.');
      return;
    }
    if (trimmedKey.length > 128) {
      setError('Lookup key must not exceed 128 characters.');
      return;
    }
    setLoading(true);
    setError('');
    try {
      const response = await verificationApi.verifyLookup(trimmedKey, consentToken.trim());
      setResult(response.data);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Verification lookup failed');
    } finally {
      setLoading(false);
    }
  };

  const handleReset = () => {
    setLookupKey('');
    setConsentToken('');
    setResult(null);
    setError('');
  };

  return (
    <div className="mx-auto max-w-4xl space-y-6 p-4">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <span className="inline-flex items-center gap-1.5 rounded-full bg-blue-500/15 px-3 py-1 text-xs font-semibold text-blue-300 ring-1 ring-blue-400/30">
            <Zap className="h-3.5 w-3.5" />
            Sub-500ms Consent-Gated Verification API
          </span>
          <h1 className="mt-2 text-2xl font-bold text-white">
            AICTE External Credential Verification Portal
          </h1>
          <p className="text-sm text-slate-400">
            Verify student records using 12-digit APAAR ID, SHA-256 Credential Hash, or scanned QR payload.
          </p>
        </div>
        {!isAuthenticated && (
          <Link
            to={ROUTES.LOGIN}
            className="inline-flex items-center gap-1.5 rounded-lg border border-white/15 bg-white/10 px-3.5 py-2 text-xs font-semibold text-slate-200 transition hover:bg-white/15 hover:text-white"
          >
            <ArrowLeft className="h-4 w-4" /> Portal Sign In
          </Link>
        )}
      </div>

      <form onSubmit={handleVerify} className="glass-panel rounded-2xl p-6 space-y-4">
        <div className="grid gap-3 md:grid-cols-3">
          <div className="md:col-span-2">
            <label className="mb-1 block text-xs font-semibold text-slate-300">
              APAAR ID / Credential Hash / QR Payload
            </label>
            <input
              required
              value={lookupKey}
              onChange={(e) => setLookupKey(e.target.value)}
              placeholder="e.g. 100000000016 or AICTE-APAAR|HASH:..."
              className="glass-input w-full rounded-lg px-3.5 py-2.5 font-mono text-xs"
            />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-300">
              DPDP Consent Token (Optional)
            </label>
            <input
              value={consentToken}
              onChange={(e) => setConsentToken(e.target.value)}
              placeholder="DPDP-..."
              className="glass-input w-full rounded-lg px-3.5 py-2.5 font-mono text-xs"
            />
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <button
            type="submit"
            disabled={loading || !lookupKey.trim()}
            className="inline-flex items-center gap-2 rounded-lg bg-blue-600 px-5 py-2.5 text-sm font-semibold text-white transition hover:bg-blue-500 disabled:opacity-60"
          >
            <Search className="h-4 w-4" />
            {loading ? 'Verifying JWS & Consent...' : 'Verify Academic Credential'}
          </button>
          <button
            type="button"
            onClick={handleReset}
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded-lg border border-white/15 bg-white/10 px-4 py-2.5 text-sm font-semibold text-slate-200 transition hover:bg-white/15 hover:text-white disabled:opacity-60"
          >
            <RotateCcw className="h-4 w-4" />
            Clear
          </button>
        </div>
      </form>

      {error && (
        <div className="rounded-lg bg-red-500/15 p-3 text-xs text-red-200 ring-1 ring-red-400/30">{error}</div>
      )}

      {loading && <LoadingSkeleton variant="cards" count={3} />}

      {!loading && !result && !error && (
        <EmptyState
          icon={Search}
          title="Ready to verify an academic credential"
          subtitle="Enter a 12-digit APAAR ID, SHA-256 credential hash, or scanned QR payload above to verify its RS256 JWS signature and DPDP consent."
        />
      )}

      {!loading && result && (
        <div
          className={`rounded-2xl border p-4 backdrop-blur-md shadow-xl sm:p-6 ${
            result.verified
              ? 'border-emerald-400/30 bg-emerald-500/10'
              : 'border-red-400/30 bg-red-500/10'
          }`}
        >
          <div className="flex flex-col gap-3 border-b border-white/10 pb-4 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-start gap-3 sm:items-center">
              {result.verified ? (
                <ShieldCheck className="h-8 w-8 shrink-0 text-emerald-400" />
              ) : (
                <ShieldX className="h-8 w-8 shrink-0 text-red-400" />
              )}
              <div className="min-w-0">
                <div className="flex flex-wrap items-center gap-2">
                  <h2 className="text-lg font-bold text-white">{result.status}</h2>
                  <StatusBadge
                    status={result.verified ? 'verified' : 'failed'}
                    label={result.verified ? 'Verified' : 'Verification Failed'}
                  />
                </div>
                <p className="mt-0.5 text-xs text-slate-300">{result.message}</p>
              </div>
            </div>
            <div className="flex flex-wrap gap-2 text-xs font-mono">
              <span className="rounded-md bg-white/10 px-2.5 py-1 font-bold text-white ring-1 ring-white/15">
                Latency: {result.responseTimeMs} ms
              </span>
              <span className="rounded-md bg-white/10 px-2.5 py-1 font-semibold text-slate-200 ring-1 ring-white/15">
                {result.cacheHit ? 'CACHE HIT' : result.jwsSignatureValid ? 'DB + RS256 VERIFIED' : 'DB CHECKED'}
              </span>
            </div>
          </div>

          <div className="mt-4 grid gap-3 text-xs md:grid-cols-3">
            <div className="rounded-lg bg-white/[0.06] p-3.5 ring-1 ring-white/10">
              <p className="text-slate-400">RS256 JWS Signature</p>
              <p className={`mt-1 font-bold ${result.jwsSignatureValid ? 'text-emerald-300' : 'text-red-300'}`}>
                {result.jwsSignatureValid ? 'CRYPTOGRAPHICALLY VALID' : 'INVALID / NOT VERIFIED'}
              </p>
            </div>
            <div className="rounded-lg bg-white/[0.06] p-3.5 ring-1 ring-white/10">
              <p className="text-slate-400">DPDP Student Consent</p>
              <p className={`mt-1 font-bold ${result.consentValid ? 'text-emerald-300' : 'text-red-300'}`}>
                {result.consentValid ? `ACTIVE (${result.verifierScope})` : 'REVOKED OR MISSING'}
              </p>
            </div>
            <div className="rounded-lg bg-white/[0.06] p-3.5 ring-1 ring-white/10">
              <p className="text-slate-400">Credential Hash</p>
              <p className="mt-1 truncate font-mono text-[11px] text-slate-200">
                {result.credentialHash || 'N/A'}
              </p>
            </div>
          </div>

          {result.disclosedAttributes ? (
            <div className="mt-4 rounded-xl bg-white/[0.05] p-4 ring-1 ring-white/10">
              <h3 className="mb-2.5 text-xs font-bold uppercase tracking-wider text-slate-300">
                Consented Student & Academic Attributes
              </h3>
              <dl className="grid gap-2 text-xs sm:grid-cols-2">
                {Object.entries(result.disclosedAttributes).map(([attributeKey, attributeValue]) => (
                  <div
                    key={attributeKey}
                    className="flex flex-col gap-0.5 rounded bg-white/[0.04] px-3 py-2 ring-1 ring-white/10 sm:flex-row sm:items-center sm:justify-between sm:gap-2"
                  >
                    <dt className="font-semibold text-slate-400">{formatAttributeLabel(attributeKey)}</dt>
                    <dd className="break-words font-bold text-white">{String(attributeValue)}</dd>
                  </div>
                ))}
              </dl>
            </div>
          ) : (
            <EmptyState
              className="mt-4"
              icon={ShieldX}
              title="No disclosed attributes available"
              subtitle="Student attributes are only disclosed when the record is verified and active DPDP consent is present."
            />
          )}
        </div>
      )}
    </div>
  );
}
