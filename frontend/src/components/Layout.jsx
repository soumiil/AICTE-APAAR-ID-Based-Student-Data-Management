import { useEffect, useState } from 'react';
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
  Menu,
  X,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { ROLE_LABELS, ROUTES } from '../utils/constants';

/**
 * Main authenticated application shell with a responsive collapsible sidebar,
 * sticky glassmorphic header, and role-filtered navigation.
 */
export default function Layout({ children }) {
  const { user, logout } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const [mobileNavOpen, setMobileNavOpen] = useState(false);

  useEffect(() => {
    setMobileNavOpen(false);
  }, [location.pathname]);

  const navItems = [
    {
      label: 'Workspace Overview',
      to: ROUTES.WORKSPACE,
      icon: LayoutDashboard,
      roles: ['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION', 'STUDENT', 'EXTERNAL_VERIFIER'],
    },
    {
      label: 'Bureau Analytics & Reports',
      to: ROUTES.BUREAU_ANALYTICS,
      icon: Globe,
      roles: ['SUPER_ADMIN'],
    },
    {
      label: 'Institution Analytics',
      to: ROUTES.INSTITUTION_ANALYTICS,
      icon: BarChart3,
      roles: ['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION'],
    },
    {
      label: 'Institutions & Quotas',
      to: ROUTES.INSTITUTIONS,
      icon: Building2,
      roles: ['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION'],
    },
    {
      label: 'Student Ingestion & Rules',
      to: ROUTES.STUDENTS_INGESTION,
      icon: Users,
      roles: ['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION'],
    },
    {
      label: 'Student Portal & DPDP',
      to: ROUTES.STUDENT_PORTAL,
      icon: GraduationCap,
      roles: ['STUDENT'],
    },
    {
      label: 'Verification Portal',
      to: ROUTES.VERIFY,
      icon: ShieldCheck,
      roles: ['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION', 'STUDENT', 'EXTERNAL_VERIFIER'],
    },
    {
      label: 'Immutable Audit Trail',
      to: ROUTES.AUDIT_TRAIL,
      icon: FileSearch,
      roles: ['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION'],
    },
    {
      label: 'Security & Encryption',
      to: ROUTES.SECURITY_PROFILE,
      icon: Lock,
      roles: ['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION', 'STUDENT', 'EXTERNAL_VERIFIER'],
    },
  ].filter((item) => item.roles.includes(user?.role));

  const handleLogout = async () => {
    await logout();
    navigate(ROUTES.LOGIN);
  };

  return (
    <div className="app-shell-bg relative flex min-h-screen overflow-x-clip">
      <div aria-hidden="true" className="app-grid-overlay pointer-events-none fixed inset-0 z-0" />

      {mobileNavOpen && (
        <div
          aria-hidden="true"
          onClick={() => setMobileNavOpen(false)}
          className="fixed inset-0 z-30 bg-slate-950/50 backdrop-blur-sm transition-opacity lg:hidden"
        />
      )}

      <aside
        className={`glass-sidebar fixed inset-y-0 left-0 z-40 flex w-72 flex-col text-white shadow-xl transition-transform duration-200 ease-out lg:static lg:z-10 lg:w-64 lg:shrink-0 lg:translate-x-0 ${
          mobileNavOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="flex items-center justify-between border-b border-white/10 px-5 py-4 sm:py-5">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-aicte-saffron font-bold text-white shadow">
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
          <button
            type="button"
            onClick={() => setMobileNavOpen(false)}
            aria-label="Close navigation menu"
            className="rounded-lg p-1.5 text-slate-300 transition hover:bg-white/10 hover:text-white lg:hidden"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <nav aria-label="Main navigation" className="flex-1 space-y-1 overflow-y-auto px-3 py-4">
          {navItems.map((item) => {
            const Icon = item.icon;
            const active = location.pathname === item.to;
            return (
              <Link
                key={item.to}
                to={item.to}
                aria-current={active ? 'page' : undefined}
                className={`group flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition-all duration-150 ${
                  active
                    ? 'bg-blue-600/90 text-white shadow-sm ring-1 ring-white/20'
                    : 'text-slate-300 hover:translate-x-0.5 hover:bg-white/10 hover:text-white'
                }`}
              >
                <Icon
                  className={`h-4 w-4 shrink-0 transition-transform duration-150 ${
                    active ? 'scale-105 text-white' : 'group-hover:scale-105'
                  }`}
                />
                <span className="truncate">{item.label}</span>
              </Link>
            );
          })}
        </nav>

        <div className="border-t border-white/10 p-4">
          <div className="mb-3 rounded-lg bg-white/5 p-3 ring-1 ring-white/10">
            <div className="flex items-center gap-2 text-xs font-semibold text-emerald-300">
              <UserCheck className="h-3.5 w-3.5 shrink-0" />
              <span className="truncate">{ROLE_LABELS[user?.role] || user?.role}</span>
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

      <div className="relative z-10 flex min-w-0 flex-1 flex-col">
        <header className="glass-nav sticky top-0 z-20 flex min-h-[4rem] items-center justify-between gap-3 px-4 py-2.5 sm:px-6">
          <div className="flex min-w-0 items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileNavOpen(true)}
              aria-label="Open navigation menu"
              className="inline-flex shrink-0 items-center justify-center rounded-lg border border-white/15 bg-white/10 p-2 text-slate-200 transition hover:bg-white/15 hover:text-white lg:hidden"
            >
              <Menu className="h-5 w-5" />
            </button>
            <div className="min-w-0">
              <h2 className="truncate text-sm font-semibold text-white sm:text-base">
                APAAR ID-Based Student Data Management & Verification Platform
              </h2>
              <p className="hidden truncate text-xs text-slate-400 sm:block">
                AES-256-GCM Encrypted PII • SHA-256 Hash-Chained Audit • DPDP Compliant
              </p>
            </div>
          </div>

          <div className="flex shrink-0 items-center gap-2 sm:gap-3">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-500/15 px-2.5 py-1 text-[11px] font-semibold text-emerald-300 ring-1 ring-emerald-400/30 sm:px-3 sm:text-xs">
              <span className="h-2 w-2 rounded-full bg-emerald-400" />
              <span className="hidden sm:inline">
                {user?.mfaEnabled ? 'MFA Enforced' : 'JWT Session Active'}
              </span>
              <span className="sm:hidden">{user?.mfaEnabled ? 'MFA' : 'JWT'}</span>
            </span>
            <span className="hidden rounded-md bg-white/10 px-2.5 py-1 font-mono text-xs font-semibold text-slate-200 ring-1 ring-white/15 md:inline-block">
              {user?.role}
            </span>
          </div>
        </header>

        <main className="min-w-0 flex-1 p-4 sm:p-6 lg:p-8">{children}</main>
      </div>
    </div>
  );
}
