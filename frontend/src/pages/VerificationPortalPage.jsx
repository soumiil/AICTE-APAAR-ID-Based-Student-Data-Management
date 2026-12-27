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
          <span className="inline-flex items-center gap-1.5 rounded-full bg-blue-50 px-3 py-1 text-xs font-semibold text-aicte-blue">
            <Zap className="h-3.5 w-3.5" />
            Sub-500ms Consent-Gated Verification API
          </span>
          <h1 className="mt-2 text-2xl font-bold text-slate-900">
            AICTE External Credential Verification Portal
          </h1>
          <p className="text-sm text-slate-500">
            Verify student records using 12-digit APAAR ID, SHA-256 Credential Hash, or scanned QR payload.
          </p>
        </div>
        {!isAuthenticated && (
          <Link
            to={ROUTES.LOGIN}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
          >
            <ArrowLeft className="h-4 w-4" /> Portal Sign In
          </Link>
        )}
      </div>

      <form onSubmit={handleVerify} className="glass-panel rounded-2xl p-6 space-y-4">
        <div className="grid gap-3 md:grid-cols-3">
          <div className="md:col-span-2">
            <label className="mb-1 block text-xs font-semibold text-slate-700">
              APAAR ID / Credential Hash / QR Payload
            </label>
            <input
              required
              value={lookupKey}
              onChange={(e) => setLookupKey(e.target.value)}
              placeholder="e.g. 100000000016 or AICTE-APAAR|HASH:..."
              className="w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 font-mono text-xs focus:border-aicte-blue focus:outline-none"
            />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">
              DPDP Consent Token (Optional)
            </label>
            <input
              value={consentToken}
              onChange={(e) => setConsentToken(e.target.value)}
              placeholder="DPDP-..."
              className="w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 font-mono text-xs focus:border-aicte-blue focus:outline-none"
            />
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <button
            type="submit"
            disabled={loading || !lookupKey.trim()}
            className="inline-flex items-center gap-2 rounded-lg bg-aicte-navy px-5 py-2.5 text-sm font-semibold text-white hover:bg-blue-900 disabled:opacity-60"
          >
            <Search className="h-4 w-4" />
            {loading ? 'Verifying JWS & Consent...' : 'Verify Academic Credential'}
          </button>
          <button
            type="button"
            onClick={handleReset}
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-4 py-2.5 text-sm font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-60"
          >
            <RotateCcw className="h-4 w-4" />
            Clear
          </button>
        </div>
      </form>

      {error && (
        <div className="rounded-lg bg-red-50 p-3 text-xs text-red-700 ring-1 ring-red-200">{error}</div>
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
          className={`rounded-2xl border p-4 shadow-sm sm:p-6 ${
            result.verified ? 'border-emerald-300 bg-emerald-50/75' : 'border-red-300 bg-red-50/75'
          }`}
        >
          <div className="flex flex-col gap-3 border-b border-black/10 pb-4 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-start gap-3 sm:items-center">
              {result.verified ? (
                <ShieldCheck className="h-8 w-8 shrink-0 text-emerald-600" />
              ) : (
                <ShieldX className="h-8 w-8 shrink-0 text-red-600" />
              )}
              <div className="min-w-0">
                <div className="flex flex-wrap items-center gap-2">
                  <h2 className="text-lg font-bold text-slate-900">{result.status}</h2>
                  <StatusBadge
                    status={result.verified ? 'verified' : 'failed'}
                    label={result.verified ? 'Verified' : 'Verification Failed'}
                  />
                </div>
                <p className="mt-0.5 text-xs text-slate-700">{result.message}</p>
              </div>
            </div>
            <div className="flex flex-wrap gap-2 text-xs font-mono">
              <span className="rounded-md bg-white px-2.5 py-1 font-bold text-slate-800 ring-1 ring-slate-200">
                Latency: {result.responseTimeMs} ms
              </span>
              <span className="rounded-md bg-white px-2.5 py-1 font-semibold text-slate-700 ring-1 ring-slate-200">
                {result.cacheHit ? 'CACHE HIT' : 'DB + RS256 VERIFIED'}
              </span>
            </div>
          </div>

          <div className="mt-4 grid gap-3 text-xs md:grid-cols-3">
            <div className="rounded-lg bg-white p-3.5 ring-1 ring-black/5">
              <p className="text-slate-500">RS256 JWS Signature</p>
              <p className={`mt-1 font-bold ${result.jwsSignatureValid ? 'text-emerald-700' : 'text-red-700'}`}>
                {result.jwsSignatureValid ? 'CRYPTOGRAPHICALLY VALID' : 'INVALID / NOT VERIFIED'}
              </p>
            </div>
            <div className="rounded-lg bg-white p-3.5 ring-1 ring-black/5">
              <p className="text-slate-500">DPDP Student Consent</p>
              <p className={`mt-1 font-bold ${result.consentValid ? 'text-emerald-700' : 'text-red-700'}`}>
                {result.consentValid ? `ACTIVE (${result.verifierScope})` : 'REVOKED OR MISSING'}
              </p>
            </div>
            <div className="rounded-lg bg-white p-3.5 ring-1 ring-black/5">
              <p className="text-slate-500">Credential Hash</p>
              <p className="mt-1 truncate font-mono text-[11px] text-slate-800">
                {result.credentialHash || 'N/A'}
              </p>
            </div>
          </div>

          {result.disclosedAttributes ? (
            <div className="mt-4 rounded-xl bg-white p-4 ring-1 ring-black/5">
              <h3 className="mb-2.5 text-xs font-bold uppercase tracking-wider text-slate-600">
                Consented Student & Academic Attributes
              </h3>
              <dl className="grid gap-2 text-xs sm:grid-cols-2">
                {Object.entries(result.disclosedAttributes).map(([attributeKey, attributeValue]) => (
                  <div
                    key={attributeKey}
                    className="flex flex-col gap-0.5 rounded bg-slate-50 px-3 py-2 sm:flex-row sm:items-center sm:justify-between sm:gap-2"
                  >
                    <dt className="font-semibold text-slate-500">{formatAttributeLabel(attributeKey)}</dt>
                    <dd className="break-words font-bold text-slate-900">{String(attributeValue)}</dd>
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
