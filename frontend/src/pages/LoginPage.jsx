import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  ShieldCheck,
  KeyRound,
  Lock,
  UserPlus,
  LogIn,
  CheckCircle2,
  AlertCircle,
  Zap,
  Eye,
  EyeOff,
  Loader2,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { ROUTES } from '../utils/constants';

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/**
 * Handles user sign-in, multi-factor OTP verification, and new account registration.
 */
export default function LoginPage() {
  const { login, verifyMfa, register } = useAuth();
  const navigate = useNavigate();

  const [mode, setMode] = useState('login'); // 'login' | 'register' | 'mfa'
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  // Login form
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [selectedDemo, setSelectedDemo] = useState('');

  // MFA challenge state
  const [challengeToken, setChallengeToken] = useState('');
  const [simulatedOtp, setSimulatedOtp] = useState('');
  const [otpInput, setOtpInput] = useState('');

  // Register form
  const [showRegPassword, setShowRegPassword] = useState(false);
  const [regForm, setRegForm] = useState({
    fullName: '',
    email: '',
    password: '',
    phone: '',
    role: 'STUDENT',
    institutionId: '',
    apaarId: '',
    organizationName: '',
  });

  const clearFieldError = (field) => {
    setFieldErrors((previous) => {
      if (!previous[field]) return previous;
      const next = { ...previous };
      delete next[field];
      return next;
    });
  };

  const validateLogin = () => {
    const nextErrors = {};
    if (!EMAIL_REGEX.test(email.trim())) {
      nextErrors.loginEmail = 'Enter a valid official email address.';
    }
    if (!password) {
      nextErrors.loginPassword = 'Password is required.';
    }
    setFieldErrors(nextErrors);
    return Object.keys(nextErrors).length === 0;
  };

  const validateMfa = () => {
    const nextErrors = {};
    if (!/^\d{6}$/.test(otpInput.trim())) {
      nextErrors.otpInput = 'Enter a valid 6-digit numeric OTP code.';
    }
    setFieldErrors(nextErrors);
    return Object.keys(nextErrors).length === 0;
  };

  const validateRegister = () => {
    const nextErrors = {};
    if (regForm.fullName.trim().length < 2) {
      nextErrors.regFullName = 'Full name must be at least 2 characters.';
    }
    if (!EMAIL_REGEX.test(regForm.email.trim())) {
      nextErrors.regEmail = 'Enter a valid email address.';
    }
    if (regForm.password.length < 8) {
      nextErrors.regPassword = 'Password must be at least 8 characters long.';
    }
    if (regForm.phone.trim() && !/^\+?[\d\s-]{8,15}$/.test(regForm.phone.trim())) {
      nextErrors.regPhone = 'Enter a valid phone number (8–15 digits).';
    }
    if (regForm.role === 'COLLEGE_ADMINISTRATION') {
      if (!regForm.institutionId.trim()) {
        nextErrors.regInstitutionId = 'Institution Tenant UUID is required for college admins.';
      } else if (!UUID_REGEX.test(regForm.institutionId.trim())) {
        nextErrors.regInstitutionId = 'Enter a valid UUID (e.g. 550e8400-e29b-41d4-a716-446655440000).';
      }
    }
    if (regForm.role === 'STUDENT' && regForm.apaarId.trim() && !/^\d{12}$/.test(regForm.apaarId.trim())) {
      nextErrors.regApaarId = 'APAAR ID must be exactly 12 digits.';
    }
    setFieldErrors(nextErrors);
    return Object.keys(nextErrors).length === 0;
  };

  const handleLoginSubmit = async (event) => {
    event.preventDefault();
    setError('');
    setSuccessMsg('');
    if (!validateLogin()) return;

    setLoading(true);
    try {
      const result = await login(email.trim(), password);
      if (result.mfaRequired) {
        setChallengeToken(result.challengeToken);
        setSimulatedOtp(result.simulatedOtp || '');
        setOtpInput(result.simulatedOtp || '');
        setFieldErrors({});
        setMode('mfa');
      } else {
        navigate(ROUTES.WORKSPACE);
      }
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Authentication failed. Check your credentials.');
    } finally {
      setLoading(false);
    }
  };

  const handleMfaSubmit = async (event) => {
    event.preventDefault();
    setError('');
    if (!validateMfa()) return;

    setLoading(true);
    try {
      await verifyMfa(challengeToken, otpInput.trim());
      navigate(ROUTES.WORKSPACE);
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'OTP verification failed.');
    } finally {
      setLoading(false);
    }
  };

  const handleRegisterSubmit = async (event) => {
    event.preventDefault();
    setError('');
    setSuccessMsg('');
    if (!validateRegister()) return;

    setLoading(true);
    try {
      const payload = {
        fullName: regForm.fullName.trim(),
        email: regForm.email.trim(),
        password: regForm.password,
        phone: regForm.phone ? regForm.phone.trim() : null,
        role: regForm.role,
        institutionId:
          regForm.role === 'COLLEGE_ADMINISTRATION' && regForm.institutionId
            ? regForm.institutionId.trim()
            : null,
        apaarId: regForm.apaarId ? regForm.apaarId.trim() : null,
        organizationName: regForm.organizationName ? regForm.organizationName.trim() : null,
      };
      await register(payload);
      setSuccessMsg('Account registered with AES-256-GCM encrypted PII. You can now sign in.');
      setEmail(regForm.email);
      setPassword(regForm.password);
      setFieldErrors({});
      setMode('login');
    } catch (requestError) {
      setError(requestError.response?.data?.message || 'Registration failed.');
    } finally {
      setLoading(false);
    }
  };

  const generateSampleUuid = () => {
    if (crypto.randomUUID) {
      setRegForm((previous) => ({ ...previous, institutionId: crypto.randomUUID() }));
      clearFieldError('regInstitutionId');
    }
  };

  return (
    <div className="relative flex min-h-screen overflow-hidden bg-slate-950">
      {/* Animated aurora mesh background + subtle masked grid */}
      <div aria-hidden="true" className="pointer-events-none absolute inset-0 z-0 overflow-hidden">
        <div className="login-orb-1 absolute -left-24 -top-24 h-[34rem] w-[34rem] rounded-full bg-aicte-navy/85 blur-[110px]" />
        <div className="login-orb-2 absolute -bottom-32 right-[-6rem] h-[36rem] w-[36rem] rounded-full bg-indigo-800/45 blur-[120px]" />
        <div className="login-orb-3 absolute left-1/3 top-1/3 h-[26rem] w-[26rem] rounded-full bg-teal-600/20 blur-[120px]" />
        <div className="login-grid-overlay absolute inset-0" />
      </div>

      {/* Left branding panel */}
      <div className="relative z-10 hidden w-1/2 flex-col justify-between p-12 text-white lg:flex">
        <div className="login-fade-rise">
          <div className="inline-flex items-center gap-2 rounded-full bg-white/10 px-4 py-1.5 text-xs font-semibold uppercase tracking-wider text-orange-300 ring-1 ring-white/20 backdrop-blur-sm">
            <ShieldCheck className="h-4 w-4" />
            AICTE Problem Statement 26263
          </div>
          <h1 className="mt-6 text-4xl font-extrabold leading-tight">
            APAAR ID-Based Student Data Management & Verification Platform
          </h1>
          <p className="mt-4 max-w-xl text-base text-slate-300">
            Unified regulatory infrastructure for AICTE institutions, students, and employers.
            Protected by AES-256-GCM field-level encryption, deterministic blind indexing,
            multi-factor authentication, and a tamper-evident SHA-256 hash-chained audit ledger.
          </p>
        </div>

        <div className="login-fade-rise-delay-1 grid grid-cols-2 gap-4">
          <div className="glass-card-dark rounded-xl p-4 transition duration-200 hover:-translate-y-0.5 hover:border-white/20 hover:bg-white/10">
            <p className="text-xs font-semibold uppercase tracking-wider text-emerald-300">
              PII Protection
            </p>
            <p className="mt-1 text-sm font-medium text-white">
              AES-256-GCM + HMAC-SHA256 Blind Indexes
            </p>
          </div>
          <div className="glass-card-dark rounded-xl p-4 transition duration-200 hover:-translate-y-0.5 hover:border-white/20 hover:bg-white/10">
            <p className="text-xs font-semibold uppercase tracking-wider text-orange-300">
              Auditability
            </p>
            <p className="mt-1 text-sm font-medium text-white">
              Append-Only SHA-256 Hash-Chained Logs
            </p>
          </div>
        </div>
      </div>

      {/* Right auth card */}
      <div className="relative z-10 flex w-full items-center justify-center p-6 lg:w-1/2">
        <div className="login-fade-rise-delay-2 w-full max-w-md rounded-2xl border border-white/40 bg-white/95 p-8 shadow-2xl backdrop-blur-xl">
          <div className="mb-6 flex items-center justify-between border-b border-slate-200 pb-4">
            <div>
              <h2 className="text-xl font-bold text-slate-900">
                {mode === 'login' && 'Platform Sign In'}
                {mode === 'mfa' && 'Multi-Factor Verification'}
                {mode === 'register' && 'Register Account'}
              </h2>
              <p className="text-xs text-slate-500">
                {mode === 'mfa'
                  ? 'Enter the 6-digit OTP issued for your administrative role'
                  : 'Role-Based Access Control (RBAC) & Tenant Isolation'}
              </p>
            </div>
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-blue-50 text-aicte-blue">
              {mode === 'mfa' ? <KeyRound className="h-5 w-5" /> : <Lock className="h-5 w-5" />}
            </div>
          </div>

          {mode !== 'mfa' && (
            <div className="relative mb-6 grid grid-cols-2 rounded-xl bg-slate-100 p-1">
              <span
                aria-hidden="true"
                className={`pointer-events-none absolute bottom-1 left-1 top-1 w-[calc(50%-0.25rem)] rounded-lg bg-white shadow-sm transition-transform duration-200 ease-out ${
                  mode === 'register' ? 'translate-x-full' : 'translate-x-0'
                }`}
              />
              <button
                type="button"
                onClick={() => {
                  setMode('login');
                  setError('');
                  setFieldErrors({});
                }}
                className={`relative z-10 flex items-center justify-center gap-1.5 rounded-lg py-2 text-xs font-semibold transition-colors duration-200 ${
                  mode === 'login' ? 'text-slate-900' : 'text-slate-600 hover:text-slate-800'
                }`}
              >
                <LogIn className="h-3.5 w-3.5" />
                Sign In
              </button>
              <button
                type="button"
                onClick={() => {
                  setMode('register');
                  setError('');
                  setFieldErrors({});
                }}
                className={`relative z-10 flex items-center justify-center gap-1.5 rounded-lg py-2 text-xs font-semibold transition-colors duration-200 ${
                  mode === 'register' ? 'text-slate-900' : 'text-slate-600 hover:text-slate-800'
                }`}
              >
                <UserPlus className="h-3.5 w-3.5" />
                Register
              </button>
            </div>
          )}

          {error && (
            <div className="mb-4 flex items-start gap-2 rounded-lg bg-red-50 p-3 text-xs text-red-700 ring-1 ring-red-200">
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
              <span>{error}</span>
            </div>
          )}

          {successMsg && (
            <div className="mb-4 flex items-start gap-2 rounded-lg bg-emerald-50 p-3 text-xs text-emerald-700 ring-1 ring-emerald-200">
              <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" />
              <span>{successMsg}</span>
            </div>
          )}

          {mode === 'login' && (
            <form onSubmit={handleLoginSubmit} noValidate className="space-y-4">
              <div>
                <label className="mb-1 block text-xs font-semibold text-slate-700">
                  Official Email Address
                </label>
                <input
                  type="email"
                  value={email}
                  onChange={(event) => {
                    setEmail(event.target.value);
                    clearFieldError('loginEmail');
                  }}
                  placeholder="admin@aicte-india.org"
                  className={`w-full rounded-lg border px-3.5 py-2.5 text-sm focus:outline-none focus:ring-2 ${
                    fieldErrors.loginEmail
                      ? 'border-red-400 focus:border-red-500 focus:ring-red-100'
                      : 'border-slate-300 focus:border-aicte-blue focus:ring-blue-100'
                  }`}
                />
                {fieldErrors.loginEmail && (
                  <p className="mt-1 text-xs font-medium text-red-600">{fieldErrors.loginEmail}</p>
                )}
              </div>

              <div>
                <label className="mb-1 block text-xs font-semibold text-slate-700">
                  Password
                </label>
                <div className="relative">
                  <input
                    type={showPassword ? 'text' : 'password'}
                    value={password}
                    onChange={(event) => {
                      setPassword(event.target.value);
                      clearFieldError('loginPassword');
                    }}
                    placeholder="••••••••"
                    className={`w-full rounded-lg border py-2.5 pl-3.5 pr-10 text-sm focus:outline-none focus:ring-2 ${
                      fieldErrors.loginPassword
                        ? 'border-red-400 focus:border-red-500 focus:ring-red-100'
                        : 'border-slate-300 focus:border-aicte-blue focus:ring-blue-100'
                    }`}
                  />
                  <button
                    type="button"
                    onClick={() => setShowPassword(!showPassword)}
                    aria-label={showPassword ? 'Hide password' : 'Show password'}
                    className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded p-1 text-slate-400 transition hover:text-slate-700"
                  >
                    {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
                {fieldErrors.loginPassword && (
                  <p className="mt-1 text-xs font-medium text-red-600">{fieldErrors.loginPassword}</p>
                )}
              </div>

              <button
                type="submit"
                disabled={loading}
                className="flex w-full items-center justify-center gap-2 rounded-lg bg-aicte-navy py-2.5 text-sm font-semibold text-white transition hover:bg-blue-900 disabled:cursor-not-allowed disabled:opacity-60"
              >
                {loading && <Loader2 className="h-4 w-4 animate-spin" />}
                {loading ? 'Authenticating...' : 'Continue to Portal'}
              </button>

              <div className="mt-4 rounded-xl bg-slate-50 p-3 ring-1 ring-slate-200">
                <p className="mb-2 text-[11px] font-bold uppercase tracking-wider text-slate-500">
                  Demo Seeded Accounts (Click to Fill)
                </p>
                <div className="grid grid-cols-2 gap-2">
                  {[
                    { label: 'SUPER_ADMIN', email: 'bureau@aicte-india.org', pass: 'Admin@1234' },
                    { label: 'COLLEGE (COEP)', email: 'nodal.coep@aicte-india.org', pass: 'College@1234' },
                    { label: 'STUDENT (Aarav)', email: 'aarav.sharma@student.edu', pass: 'Student@1234' },
                    { label: 'VERIFIER (Infosys)', email: 'verifier@infosys-bgv.com', pass: 'Verifier@1234' },
                  ].map((demo) => {
                    const isSelected = selectedDemo === demo.label;
                    return (
                      <button
                        key={demo.label}
                        type="button"
                        onClick={() => {
                          setEmail(demo.email);
                          setPassword(demo.pass);
                          setSelectedDemo(demo.label);
                          setTimeout(() => {
                            setSelectedDemo((prev) => (prev === demo.label ? '' : prev));
                          }, 1200);
                        }}
                        className={`rounded-md border px-2.5 py-1.5 text-left text-[11px] font-semibold transition ${
                          isSelected
                            ? 'border-aicte-blue bg-blue-50 text-aicte-navy ring-1 ring-blue-200'
                            : 'border-slate-200 bg-white text-slate-700 hover:border-blue-300 hover:bg-blue-50/70'
                        }`}
                      >
                        {demo.label}
                      </button>
                    );
                  })}
                </div>
                <Link
                  to={ROUTES.VERIFY}
                  className="mt-2.5 flex items-center justify-center gap-1.5 rounded-lg bg-emerald-50 py-1.5 text-xs font-semibold text-emerald-700 ring-1 ring-emerald-200 hover:bg-emerald-100"
                >
                  <Zap className="h-3.5 w-3.5" /> Open Public Verification Portal (/verify)
                </Link>
              </div>
            </form>
          )}

          {mode === 'mfa' && (
            <form onSubmit={handleMfaSubmit} noValidate className="space-y-4">
              {simulatedOtp && (
                <div className="rounded-lg bg-amber-50 p-3 text-xs text-amber-800 ring-1 ring-amber-200">
                  <p className="font-semibold">Simulated Local Dev MFA OTP:</p>
                  <p className="mt-1 font-mono text-lg font-bold tracking-widest text-amber-900">
                    {simulatedOtp}
                  </p>
                </div>
              )}

              <div>
                <label className="mb-1 block text-xs font-semibold text-slate-700">
                  6-Digit MFA OTP Code
                </label>
                <input
                  type="text"
                  maxLength={6}
                  value={otpInput}
                  onChange={(event) => {
                    setOtpInput(event.target.value);
                    clearFieldError('otpInput');
                  }}
                  placeholder="123456"
                  className={`w-full rounded-lg border px-3.5 py-2.5 text-center font-mono text-lg tracking-widest focus:outline-none focus:ring-2 ${
                    fieldErrors.otpInput
                      ? 'border-red-400 focus:border-red-500 focus:ring-red-100'
                      : 'border-slate-300 focus:border-aicte-blue focus:ring-blue-100'
                  }`}
                />
                {fieldErrors.otpInput && (
                  <p className="mt-1 text-xs font-medium text-red-600">{fieldErrors.otpInput}</p>
                )}
              </div>

              <div className="flex gap-2">
                <button
                  type="button"
                  disabled={loading}
                  onClick={() => {
                    setMode('login');
                    setError('');
                    setFieldErrors({});
                  }}
                  className="w-1/3 rounded-lg border border-slate-300 py-2.5 text-sm font-semibold text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-60"
                >
                  Back
                </button>
                <button
                  type="submit"
                  disabled={loading}
                  className="flex w-2/3 items-center justify-center gap-2 rounded-lg bg-aicte-emerald py-2.5 text-sm font-semibold text-white transition hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-60"
                >
                  {loading && <Loader2 className="h-4 w-4 animate-spin" />}
                  {loading ? 'Verifying...' : 'Verify OTP & Sign In'}
                </button>
              </div>
            </form>
          )}

          {mode === 'register' && (
            <form onSubmit={handleRegisterSubmit} noValidate className="space-y-3">
              <div>
                <label className="mb-1 block text-xs font-semibold text-slate-700">
                  Full Name
                </label>
                <input
                  type="text"
                  value={regForm.fullName}
                  onChange={(event) => {
                    setRegForm({ ...regForm, fullName: event.target.value });
                    clearFieldError('regFullName');
                  }}
                  placeholder="Dr. Ananya Sharma"
                  className={`w-full rounded-lg border px-3 py-2 text-sm focus:outline-none ${
                    fieldErrors.regFullName
                      ? 'border-red-400 focus:border-red-500'
                      : 'border-slate-300 focus:border-aicte-blue'
                  }`}
                />
                {fieldErrors.regFullName && (
                  <p className="mt-1 text-xs font-medium text-red-600">{fieldErrors.regFullName}</p>
                )}
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="mb-1 block text-xs font-semibold text-slate-700">
                    Email
                  </label>
                  <input
                    type="email"
                    value={regForm.email}
                    onChange={(event) => {
                      setRegForm({ ...regForm, email: event.target.value });
                      clearFieldError('regEmail');
                    }}
                    placeholder="user@institute.edu"
                    className={`w-full rounded-lg border px-3 py-2 text-sm focus:outline-none ${
                      fieldErrors.regEmail
                        ? 'border-red-400 focus:border-red-500'
                        : 'border-slate-300 focus:border-aicte-blue'
                    }`}
                  />
                  {fieldErrors.regEmail && (
                    <p className="mt-1 text-xs font-medium text-red-600">{fieldErrors.regEmail}</p>
                  )}
                </div>
                <div>
                  <label className="mb-1 block text-xs font-semibold text-slate-700">
                    Phone
                  </label>
                  <input
                    type="text"
                    value={regForm.phone}
                    onChange={(event) => {
                      setRegForm({ ...regForm, phone: event.target.value });
                      clearFieldError('regPhone');
                    }}
                    placeholder="+919876543210"
                    className={`w-full rounded-lg border px-3 py-2 text-sm focus:outline-none ${
                      fieldErrors.regPhone
                        ? 'border-red-400 focus:border-red-500'
                        : 'border-slate-300 focus:border-aicte-blue'
                    }`}
                  />
                  {fieldErrors.regPhone && (
                    <p className="mt-1 text-xs font-medium text-red-600">{fieldErrors.regPhone}</p>
                  )}
                </div>
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="mb-1 block text-xs font-semibold text-slate-700">
                    Role
                  </label>
                  <select
                    value={regForm.role}
                    onChange={(event) => {
                      setRegForm({ ...regForm, role: event.target.value });
                      clearFieldError('regInstitutionId');
                      clearFieldError('regApaarId');
                    }}
                    className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm focus:border-aicte-blue focus:outline-none"
                  >
                    <option value="SUPER_ADMIN">SUPER_ADMIN (MFA)</option>
                    <option value="COLLEGE_ADMINISTRATION">COLLEGE_ADMINISTRATION (MFA)</option>
                    <option value="STUDENT">STUDENT</option>
                    <option value="EXTERNAL_VERIFIER">EXTERNAL_VERIFIER</option>
                  </select>
                </div>
                <div>
                  <label className="mb-1 block text-xs font-semibold text-slate-700">
                    Password (min 8)
                  </label>
                  <div className="relative">
                    <input
                      type={showRegPassword ? 'text' : 'password'}
                      value={regForm.password}
                      onChange={(event) => {
                        setRegForm({ ...regForm, password: event.target.value });
                        clearFieldError('regPassword');
                      }}
                      placeholder="••••••••"
                      className={`w-full rounded-lg border py-2 pl-3 pr-9 text-sm focus:outline-none ${
                        fieldErrors.regPassword
                          ? 'border-red-400 focus:border-red-500'
                          : 'border-slate-300 focus:border-aicte-blue'
                      }`}
                    />
                    <button
                      type="button"
                      onClick={() => setShowRegPassword(!showRegPassword)}
                      aria-label={showRegPassword ? 'Hide password' : 'Show password'}
                      className="absolute right-2 top-1/2 -translate-y-1/2 rounded p-1 text-slate-400 transition hover:text-slate-700"
                    >
                      {showRegPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                    </button>
                  </div>
                  {fieldErrors.regPassword && (
                    <p className="mt-1 text-xs font-medium text-red-600">{fieldErrors.regPassword}</p>
                  )}
                </div>
              </div>

              {regForm.role === 'COLLEGE_ADMINISTRATION' && (
                <div>
                  <div className="mb-1 flex items-center justify-between">
                    <label className="text-xs font-semibold text-slate-700">
                      Institution Tenant UUID (Required)
                    </label>
                    <button
                      type="button"
                      onClick={generateSampleUuid}
                      className="text-xs font-semibold text-aicte-blue hover:underline"
                    >
                      Generate UUID
                    </button>
                  </div>
                  <input
                    type="text"
                    value={regForm.institutionId}
                    onChange={(event) => {
                      setRegForm({ ...regForm, institutionId: event.target.value });
                      clearFieldError('regInstitutionId');
                    }}
                    placeholder="e.g. 550e8400-e29b-41d4-a716-446655440000"
                    className={`w-full rounded-lg border px-3 py-2 font-mono text-xs focus:outline-none ${
                      fieldErrors.regInstitutionId
                        ? 'border-red-400 focus:border-red-500'
                        : 'border-slate-300 focus:border-aicte-blue'
                    }`}
                  />
                  {fieldErrors.regInstitutionId && (
                    <p className="mt-1 text-xs font-medium text-red-600">{fieldErrors.regInstitutionId}</p>
                  )}
                </div>
              )}

              {regForm.role === 'STUDENT' && (
                <div>
                  <label className="mb-1 block text-xs font-semibold text-slate-700">
                    12-Digit APAAR ID (Optional)
                  </label>
                  <input
                    type="text"
                    maxLength={12}
                    value={regForm.apaarId}
                    onChange={(event) => {
                      setRegForm({ ...regForm, apaarId: event.target.value });
                      clearFieldError('regApaarId');
                    }}
                    placeholder="123456789012"
                    className={`w-full rounded-lg border px-3 py-2 font-mono text-sm focus:outline-none ${
                      fieldErrors.regApaarId
                        ? 'border-red-400 focus:border-red-500'
                        : 'border-slate-300 focus:border-aicte-blue'
                    }`}
                  />
                  {fieldErrors.regApaarId && (
                    <p className="mt-1 text-xs font-medium text-red-600">{fieldErrors.regApaarId}</p>
                  )}
                </div>
              )}

              {regForm.role === 'EXTERNAL_VERIFIER' && (
                <div>
                  <label className="mb-1 block text-xs font-semibold text-slate-700">
                    Verifier Organization Name
                  </label>
                  <input
                    type="text"
                    value={regForm.organizationName}
                    onChange={(event) => setRegForm({ ...regForm, organizationName: event.target.value })}
                    placeholder="TCS / Infosys Background Verification"
                    className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-aicte-blue focus:outline-none"
                  />
                </div>
              )}

              <button
                type="submit"
                disabled={loading}
                className="flex w-full items-center justify-center gap-2 rounded-lg bg-aicte-blue py-2.5 text-sm font-semibold text-white transition hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60"
              >
                {loading && <Loader2 className="h-4 w-4 animate-spin" />}
                {loading ? 'Registering...' : 'Create Encrypted Account'}
              </button>
            </form>
          )}
        </div>
      </div>
    </div>
  );
}
