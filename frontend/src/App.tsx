import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { AuthProvider, homePathFor, useAuth } from './contexts/AuthContext';
import { ToastProvider } from './contexts/ToastContext';
import ErrorBoundary from './components/ErrorBoundary';
import ProtectedRoute from './components/ProtectedRoute';
import Layout from './components/Layout';
import { LoadingSpinner } from './components/LoadingSpinner';
import type { RoleName } from './types';

import LoginPage from './pages/Login';
import RegisterPage from './pages/Register';
import ChangePasswordPage from './pages/ChangePassword';
import StudentDashboard from './pages/StudentDashboard';
import StudentApplicationPage from './pages/StudentApplication';
import StudentSubscriptionsPage from './pages/StudentSubscriptions';
import TransportDashboard from './pages/TransportDashboard';
import TransportRoutesPage from './pages/TransportRoutes';
import TransportReferencePage from './pages/TransportReference';
import TransportBusesPage from './pages/TransportBuses';
import TransportDriversPage from './pages/TransportDrivers';
import TransportStudentsPage from './pages/TransportStudents';
import TransportEmployeesPage from './pages/TransportEmployees';
import TransportPeriodsPage from './pages/TransportPeriods';
import TransportApplicationsPage from './pages/TransportApplications';
import TransportSubscriptionsPage from './pages/TransportSubscriptions';
import TransportTripsPage from './pages/TransportTrips';
import TransportFeesPage from './pages/TransportFees';
import TransportWaitingListPage from './pages/TransportWaitingList';
import TransportReportsPage from './pages/TransportReports';
import TransportImportPage from './pages/TransportImport';
import NotificationsPage from './pages/Notifications';
import TransportOperationsPage from './pages/TransportOperations';
import StudentQrPage from './pages/StudentQr';
import StudentBusPage from './pages/StudentBus';
import DriverDashboard from './pages/DriverDashboard';
import { lazy, Suspense } from 'react';

const DriverScanner = lazy(() => import('./pages/DriverScanner'));
import AccountingPaymentsPage from './pages/AccountingPayments';
import AccountingStudentsPage from './pages/AccountingStudents';
import AdminDashboard from './pages/AdminDashboard';
import AdminUsersPage from './pages/AdminUsers';
import AdminAuditPage from './pages/AdminAudit';
import AdminSettingsPage from './pages/AdminSettings';
import { EmployeeDashboard } from './pages/EmployeeDashboard';
import Forbidden from './pages/Forbidden';
import NotFound from './pages/NotFound';

const TRANSPORT_ROLES: RoleName[] = [
  'SUPER_ADMIN',
  'TRANSPORT_MANAGER',
  'TRANSPORT_SUPERVISOR',
  'BUS_SUPERVISOR',
  'ICT_ADMIN',
];
const REPORT_ROLES: RoleName[] = [
  'SUPER_ADMIN',
  'TRANSPORT_MANAGER',
  'TRANSPORT_SUPERVISOR',
  'BUS_SUPERVISOR',
];
const IMPORT_ROLES: RoleName[] = ['SUPER_ADMIN', 'TRANSPORT_MANAGER', 'TRANSPORT_SUPERVISOR'];
const ACCOUNTING_ROLES: RoleName[] = ['SUPER_ADMIN', 'ACCOUNTING'];
const ADMIN_PANEL_ROLES: RoleName[] = ['SUPER_ADMIN', 'ICT_ADMIN'];
const ADMIN_DASHBOARD_ROLES: RoleName[] = [
  'SUPER_ADMIN',
  'ICT_ADMIN',
  'TRANSPORT_MANAGER',
  'TRANSPORT_SUPERVISOR',
  'BUS_SUPERVISOR',
  'ACCOUNTING',
];

function HomeRedirect() {
  const { user, booting } = useAuth();
  const { t } = useTranslation();
  if (booting) return <LoadingSpinner label={t('common.loading')} />;
  if (!user) return <Navigate to="/login" replace />;
  return <Navigate to={homePathFor(user)} replace />;
}

export default function App() {
  return (
    <ErrorBoundary>
      <BrowserRouter>
        <ToastProvider>
          <AuthProvider>
            <Routes>
              <Route path="/login" element={<LoginPage />} />
              <Route path="/register" element={<RegisterPage />} />

              <Route element={<ProtectedRoute><Layout /></ProtectedRoute>}>
                <Route index element={<HomeRedirect />} />
                <Route path="/home" element={<HomeRedirect />} />

                <Route
                  path="/student/dashboard"
                  element={
                    <ProtectedRoute roles={['STUDENT']}>
                      <StudentDashboard />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/student/application"
                  element={
                    <ProtectedRoute roles={['STUDENT']}>
                      <StudentApplicationPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/student/subscriptions"
                  element={
                    <ProtectedRoute roles={['STUDENT']}>
                      <StudentSubscriptionsPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/student/qr"
                  element={
                    <ProtectedRoute roles={['STUDENT']}>
                      <StudentQrPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/student/bus"
                  element={
                    <ProtectedRoute roles={['STUDENT']}>
                      <StudentBusPage />
                    </ProtectedRoute>
                  }
                />

                <Route
                  path="/transport/dashboard"
                  element={
                    <ProtectedRoute roles={TRANSPORT_ROLES}>
                      <TransportDashboard />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/routes"
                  element={
                    <ProtectedRoute roles={TRANSPORT_ROLES}>
                      <TransportRoutesPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/reference"
                  element={
                    <ProtectedRoute roles={TRANSPORT_ROLES}>
                      <TransportReferencePage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/buses"
                  element={
                    <ProtectedRoute roles={TRANSPORT_ROLES}>
                      <TransportBusesPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/drivers"
                  element={
                    <ProtectedRoute roles={TRANSPORT_ROLES}>
                      <TransportDriversPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/students"
                  element={
                    <ProtectedRoute roles={TRANSPORT_ROLES}>
                      <TransportStudentsPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/employees"
                  element={
                    <ProtectedRoute roles={TRANSPORT_ROLES}>
                      <TransportEmployeesPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/periods"
                  element={
                    <ProtectedRoute roles={TRANSPORT_ROLES}>
                      <TransportPeriodsPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/applications"
                  element={
                    <ProtectedRoute roles={TRANSPORT_ROLES}>
                      <TransportApplicationsPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/subscriptions"
                  element={
                    <ProtectedRoute roles={TRANSPORT_ROLES}>
                      <TransportSubscriptionsPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/trips"
                  element={
                    <ProtectedRoute roles={TRANSPORT_ROLES}>
                      <TransportTripsPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/fees"
                  element={
                    <ProtectedRoute roles={TRANSPORT_ROLES}>
                      <TransportFeesPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/waiting-list"
                  element={
                    <ProtectedRoute roles={TRANSPORT_ROLES}>
                      <TransportWaitingListPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/operations"
                  element={
                    <ProtectedRoute roles={TRANSPORT_ROLES}>
                      <TransportOperationsPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/reports"
                  element={
                    <ProtectedRoute roles={REPORT_ROLES}>
                      <TransportReportsPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/transport/import"
                  element={
                    <ProtectedRoute roles={IMPORT_ROLES}>
                      <TransportImportPage />
                    </ProtectedRoute>
                  }
                />
                <Route path="/notifications" element={<NotificationsPage />} />
                <Route path="/account/password" element={<ChangePasswordPage />} />

                <Route
                  path="/accounting/payments"
                  element={
                    <ProtectedRoute roles={ACCOUNTING_ROLES}>
                      <AccountingPaymentsPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/accounting/students"
                  element={
                    <ProtectedRoute roles={ACCOUNTING_ROLES}>
                      <AccountingStudentsPage />
                    </ProtectedRoute>
                  }
                />

                <Route
                  path="/admin/dashboard"
                  element={
                    <ProtectedRoute roles={ADMIN_DASHBOARD_ROLES}>
                      <AdminDashboard />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/admin/users"
                  element={
                    <ProtectedRoute roles={ADMIN_PANEL_ROLES}>
                      <AdminUsersPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/admin/audit"
                  element={
                    <ProtectedRoute roles={ADMIN_PANEL_ROLES}>
                      <AdminAuditPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/admin/settings"
                  element={
                    <ProtectedRoute roles={ADMIN_PANEL_ROLES}>
                      <AdminSettingsPage />
                    </ProtectedRoute>
                  }
                />

                <Route
                  path="/driver/dashboard"
                  element={
                    <ProtectedRoute roles={['DRIVER']}>
                      <DriverDashboard />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/driver/scan"
                  element={
                    <ProtectedRoute roles={['DRIVER']}>
                      <Suspense fallback={<LoadingSpinner label="" />}>
                        <DriverScanner />
                      </Suspense>
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/employee/dashboard"
                  element={
                    <ProtectedRoute roles={['EMPLOYEE']}>
                      <EmployeeDashboard />
                    </ProtectedRoute>
                  }
                />

                <Route path="/403" element={<Forbidden />} />
                <Route path="*" element={<NotFound />} />
              </Route>
            </Routes>
          </AuthProvider>
        </ToastProvider>
      </BrowserRouter>
    </ErrorBoundary>
  );
}
