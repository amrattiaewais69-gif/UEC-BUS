import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../contexts/AuthContext';
import type { RoleName } from '../types';
import { LoadingSpinner } from './LoadingSpinner';
import Forbidden from '../pages/Forbidden';

interface ProtectedRouteProps {
  children: ReactNode;
  /** When provided, the user must hold at least one of these roles. */
  roles?: RoleName[];
}

export function ProtectedRoute({ children, roles }: ProtectedRouteProps) {
  const { user, booting } = useAuth();
  const location = useLocation();

  if (booting) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-gray-50">
        <LoadingSpinner />
      </div>
    );
  }

  if (!user) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  }

  if (roles && roles.length > 0) {
    const allowed = roles.some((role) => user.roles.includes(role));
    if (!allowed) return <Forbidden />;
  }

  return <>{children}</>;
}

export default ProtectedRoute;
