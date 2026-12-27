import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider, useAuth } from './context/AuthContext';
import ProtectedRoute from './components/ProtectedRoute';
import Layout from './components/Layout';
import LoginPage from './pages/LoginPage';
import RoleWorkspacePage from './pages/RoleWorkspacePage';
import AuditTrailPage from './pages/AuditTrailPage';
import SecurityProfilePage from './pages/SecurityProfilePage';
import InstitutionsPage from './pages/InstitutionsPage';
import StudentIngestionPage from './pages/StudentIngestionPage';
import StudentPortalPage from './pages/StudentPortalPage';
import InstitutionAnalyticsPage from './pages/InstitutionAnalyticsPage';
import BureauAnalyticsPage from './pages/BureauAnalyticsPage';
import VerificationPortalPage from './pages/VerificationPortalPage';
import NotFoundPage from './pages/NotFoundPage';

function VerifyRouteWrapper() {
  const { isAuthenticated } = useAuth();
  if (isAuthenticated) {
    return (
      <Layout>
        <VerificationPortalPage />
      </Layout>
    );
  }
  return (
    <div className="app-shell-bg relative min-h-screen overflow-hidden py-8">
      <div aria-hidden="true" className="app-grid-overlay pointer-events-none fixed inset-0 z-0" />
      <div className="relative z-10">
        <VerificationPortalPage />
      </div>
    </div>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/verify" element={<VerifyRouteWrapper />} />

          <Route
            path="/workspace"
            element={
              <ProtectedRoute>
                <Layout>
                  <RoleWorkspacePage />
                </Layout>
              </ProtectedRoute>
            }
          />

          <Route
            path="/institutions"
            element={
              <ProtectedRoute allowedRoles={['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION']}>
                <Layout>
                  <InstitutionsPage />
                </Layout>
              </ProtectedRoute>
            }
          />

          <Route
            path="/students-ingestion"
            element={
              <ProtectedRoute allowedRoles={['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION']}>
                <Layout>
                  <StudentIngestionPage />
                </Layout>
              </ProtectedRoute>
            }
          />

          <Route
            path="/student-portal"
            element={
              <ProtectedRoute allowedRoles={['STUDENT']}>
                <Layout>
                  <StudentPortalPage />
                </Layout>
              </ProtectedRoute>
            }
          />

          <Route
            path="/institution-analytics"
            element={
              <ProtectedRoute allowedRoles={['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION']}>
                <Layout>
                  <InstitutionAnalyticsPage />
                </Layout>
              </ProtectedRoute>
            }
          />

          <Route
            path="/bureau-analytics"
            element={
              <ProtectedRoute allowedRoles={['SUPER_ADMIN']}>
                <Layout>
                  <BureauAnalyticsPage />
                </Layout>
              </ProtectedRoute>
            }
          />

          <Route
            path="/audit-trail"
            element={
              <ProtectedRoute allowedRoles={['SUPER_ADMIN', 'COLLEGE_ADMINISTRATION']}>
                <Layout>
                  <AuditTrailPage />
                </Layout>
              </ProtectedRoute>
            }
          />

          <Route
            path="/security-profile"
            element={
              <ProtectedRoute>
                <Layout>
                  <SecurityProfilePage />
                </Layout>
              </ProtectedRoute>
            }
          />

          <Route path="/" element={<Navigate to="/workspace" replace />} />
          <Route path="*" element={<NotFoundPage />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
