import { Link, useLocation } from 'react-router-dom';
import { ArrowLeft, ShieldAlert, ShieldCheck } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

export default function NotFoundPage() {
  const location = useLocation();
  const { isAuthenticated } = useAuth();

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-12">
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 text-center shadow-sm">
        <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-full bg-amber-50 text-amber-600">
          <ShieldAlert className="h-6 w-6" />
        </div>
        <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">Error 404</p>
        <h1 className="mt-1 text-2xl font-bold text-slate-900">Page Not Found</h1>
        <p className="mt-2 text-sm text-slate-600">
          We couldn&apos;t find a page matching{' '}
          <code className="rounded bg-slate-100 px-1.5 py-0.5 text-xs text-slate-800 break-all">
            {location.pathname}
          </code>
          .
        </p>

        <div className="mt-6 flex flex-col gap-2.5 sm:flex-row sm:justify-center">
          <Link
            to={isAuthenticated ? '/workspace' : '/login'}
            className="inline-flex items-center justify-center gap-2 rounded-lg bg-aicte-blue px-4 py-2 text-sm font-semibold text-white transition hover:bg-blue-700"
          >
            <ArrowLeft className="h-4 w-4" />
            {isAuthenticated ? 'Back to Workspace' : 'Go to Sign In'}
          </Link>
          <Link
            to="/verify"
            className="inline-flex items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-semibold text-slate-700 transition hover:bg-slate-50"
          >
            <ShieldCheck className="h-4 w-4" />
            Verification Portal
          </Link>
        </div>
      </div>
    </div>
  );
}
