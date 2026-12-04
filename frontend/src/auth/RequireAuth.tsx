import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import type { Role } from '../api/types';
import { useAuth } from './AuthContext';
import { Spinner } from '../components/Spinner';

/**
 * Route guard. NOTE: this only hides screens - real protection is on the server
 * (every API call is checked). Never trust the client for security.
 */
export function RequireAuth({ children, role }: { children: ReactNode; role?: Role }) {
  const { user, loading, justSignedOut } = useAuth();
  const location = useLocation();
  if (loading) return <Spinner label="Loading your session" />;
  if (!user) {
    // After an explicit sign-out, don't remember the page: the next person to sign in on this
    // browser must not be sent to the previous user's last screen.
    return <Navigate to="/login" replace state={justSignedOut ? undefined : { from: location.pathname }} />;
  }
  if (role && user.role !== role) return <Navigate to={user.role === 'ADMIN' ? '/admin' : '/'} replace />;
  return <>{children}</>;
}
