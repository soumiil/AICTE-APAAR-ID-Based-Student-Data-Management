import { Link, useLocation, useNavigate } from 'react-router-dom';
import {
  LayoutDashboard,
  ShieldCheck,
  FileSearch,
  LogOut,
  Lock,
  UserCheck,
  Building2,
  Users,
  BarChart3,
  Globe,
  GraduationCap,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';

const ROLE_LABELS = {
  SUPER_ADMIN: 'AICTE Regulation Bureau',
  COLLEGE_ADMINISTRATION: 'Institution Nodal Officer',
  STUDENT: 'Enrolled Student',
  EXTERNAL_VERIFIER: 'External Verifier',
};

export default function Layout({ children }) {
  const { user, logout } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();

  const navItems = [
    {
      label: 'Workspace Overview',
      to: '/workspace',
      icon: LayoutDashboard,
      roles: ['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION', 'STUDENT', 'EXTERNAL_VERIFIER'],
    },
    {
      label: 'Bureau Analytics & Reports',
      to: '/bureau-analytics',
      icon: Globe,
      roles: ['SUPER_ADMIN'],
    },
    {
      label: 'Institution Analytics',
      to: '/institution-analytics',
      icon: BarChart3,
      roles: ['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION'],
    },
    {
      label: 'Institutions & Quotas',
      to: '/institutions',
      icon: Building2,
      roles: ['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION'],
    },
    {
      label: 'Student Ingestion & Rules',
      to: '/students-ingestion',
      icon: Users,
      roles: ['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION'],
    },
    {
      label: 'Student Portal & DPDP',
      to: '/student-portal',
      icon: GraduationCap,
      roles: ['STUDENT'],
    },
    {
      label: 'Verification Portal',
      to: '/verify',
      icon: ShieldCheck,
      roles: ['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION', 'STUDENT', 'EXTERNAL_VERIFIER'],
    },
    {
      label: 'Immutable Audit Trail',
      to: '/audit-trail',
      icon: FileSearch,
      roles: ['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION'],
    },
    {
      label: 'Security & Encryption',
      to: '/security-profile',
      icon: Lock,
      roles: ['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION', 'STUDENT', 'EXTERNAL_VERIFIER'],
    },
  ].filter((item) => item.roles.includes(user?.role));

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  return (
    <div className="flex min-h-screen bg-slate-100">
      <aside className="flex w-64 flex-col bg-aicte-navy text-white shadow-xl">
        <div className="border-b border-white/10 px-5 py-5">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-aicte-saffron font-bold text-white shadow">
              <ShieldCheck className="h-5 w-5" />
            </div>
            <div>
              <p className="text-xs font-semibold uppercase tracking-wider text-orange-300">
                AICTE • PS 26263
              </p>
              <h1 className="text-sm font-bold leading-tight text-white">
                APAAR Verification
              </h1>
            </div>
          </div>
        </div>

        <nav aria-label="Main navigation" className="flex-1 space-y-1 px-3 py-4">
          {navItems.map((item) => {
            const Icon = item.icon;
            const active = location.pathname === item.to;
            return (
              <Link
                key={item.to}
                to={item.to}
                aria-current={active ? 'page' : undefined}
                className={`flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition ${
                  active
                    ? 'bg-blue-600 text-white shadow-sm'
                    : 'text-slate-300 hover:bg-white/10 hover:text-white'
                }`}
              >
                <Icon className="h-4 w-4 shrink-0" />
                <span>{item.label}</span>
              </Link>
            );
          })}
        </nav>

        <div className="border-t border-white/10 p-4">
          <div className="mb-3 rounded-lg bg-white/5 p-3">
            <div className="flex items-center gap-2 text-xs font-semibold text-emerald-300">
              <UserCheck className="h-3.5 w-3.5" />
              <span>{ROLE_LABELS[user?.role] || user?.role}</span>
            </div>
            <p className="mt-1 truncate text-sm font-semibold text-white">
              {user?.fullName}
            </p>
            <p className="truncate text-xs text-slate-400">{user?.email}</p>
          </div>
          <button
            type="button"
            onClick={handleLogout}
            className="flex w-full items-center justify-center gap-2 rounded-lg bg-white/10 px-3 py-2 text-xs font-semibold text-slate-200 transition hover:bg-red-600 hover:text-white"
          >
            <LogOut className="h-4 w-4" />
            Sign Out
          </button>
        </div>
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex min-h-16 flex-wrap items-center justify-between gap-2 border-b border-slate-200 bg-white px-4 py-3 shadow-sm sm:px-6">
          <div>
            <h2 className="text-base font-semibold text-slate-800">
              APAAR ID-Based Student Data Management & Verification Platform
            </h2>
            <p className="text-xs text-slate-500">
              AES-256-GCM Encrypted PII • SHA-256 Hash-Chained Audit • DPDP Compliant
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2 sm:gap-3">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-700 ring-1 ring-emerald-200">
              <span className="h-2 w-2 rounded-full bg-emerald-500" />
              {user?.mfaEnabled ? 'MFA Enforced' : 'JWT Session Active'}
            </span>
            <span className="rounded-md bg-slate-100 px-2.5 py-1 text-xs font-mono font-semibold text-slate-700">
              {user?.role}
            </span>
          </div>
        </header>

        <main className="flex-1 p-4 sm:p-6">{children}</main>
      </div>
    </div>
  );
}
