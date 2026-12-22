import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { api, refreshSession, setUnauthorizedHandler, tokenStore } from '../api/client';
import type { AuthSession, User } from '../types';

export interface RegisterPayload {
  email: string;
  password: string;
  fullName: string;
  studentNumber: string;
  facultyId: string;
  mobile?: string;
}

interface AuthContextValue {
  user: User | null;
  booting: boolean;
  login: (email: string, password: string) => Promise<User>;
  register: (payload: RegisterPayload) => Promise<User>;
  changePassword: (currentPassword: string, newPassword: string) => Promise<void>;
  logout: () => Promise<void>;
  reloadMe: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function primaryRole(user: User | null): string {
  return user && user.roles && user.roles.length > 0 ? user.roles[0] : '';
}

export function homePathFor(user: User | null): string {
  const role = primaryRole(user);
  if (role === 'STUDENT') return '/student/dashboard';
  if (role === 'DRIVER') return '/driver/dashboard';
  if (role === 'ACCOUNTING') return '/accounting/payments';
  if (role.startsWith('TRANSPORT_')) return '/transport/dashboard';
  if (role === 'BUS_SUPERVISOR') return '/transport/buses';
  return '/admin/dashboard';
}

async function fetchMe(): Promise<User> {
  const res = await api.get('/auth/me');
  return res.data.data as User;
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [booting, setBooting] = useState(true);
  const navigate = useNavigate();
  const location = useLocation();

  // Boot: try refresh once to restore the in-memory access token.
  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const token = await refreshSession();
        if (token) {
          const me = await fetchMe();
          if (!cancelled) setUser(me);
        }
      } catch {
        tokenStore.set(null);
        if (!cancelled) setUser(null);
      } finally {
        if (!cancelled) setBooting(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  // Global 401 fallback: session unrecoverable -> go to /login.
  useEffect(() => {
    setUnauthorizedHandler(() => {
      tokenStore.set(null);
      setUser(null);
      const path = window.location.pathname;
      if (path !== '/login') {
        navigate('/login', { replace: true, state: { from: path } });
      }
    });
    return () => setUnauthorizedHandler(null);
  }, [navigate]);

  const applySession = useCallback(async (session: AuthSession): Promise<User> => {
    tokenStore.set(session.accessToken);
    let me: User | null = session.user ?? null;
    if (!me) {
      me = await fetchMe();
    }
    setUser(me);
    try {
      localStorage.setItem('utms.email', me.email);
    } catch {
      /* ignore storage failures */
    }
    return me;
  }, []);

  const login = useCallback(async (email: string, password: string): Promise<User> => {
    const res = await api.post('/auth/login', { email, password });
    return applySession(res.data.data as AuthSession);
  }, [applySession]);

  const register = useCallback(async (payload: RegisterPayload): Promise<User> => {
    const res = await api.post('/auth/register', payload);
    return applySession(res.data.data as AuthSession);
  }, [applySession]);

  const changePassword = useCallback(
    async (currentPassword: string, newPassword: string): Promise<void> => {
      await api.post('/auth/password/change', { currentPassword, newPassword });
    },
    [],
  );

  const logout = useCallback(async (): Promise<void> => {    try {
      await api.post('/auth/logout', {}, { headers: { 'X-Requested-With': 'XMLHttpRequest' } });
    } catch {
      /* ignore — we log out locally regardless */
    }
    tokenStore.set(null);
    setUser(null);
    navigate('/login', { replace: true });
  }, [navigate]);

  const reloadMe = useCallback(async (): Promise<void> => {
    const me = await fetchMe();
    setUser(me);
  }, []);

  // If session is restored while sitting on /login, leave it.
  useEffect(() => {
    if (user && (location.pathname === '/login' || location.pathname === '/register')) {
      navigate(homePathFor(user), { replace: true });
    }
  }, [user, location.pathname, navigate]);

  const value = useMemo<AuthContextValue>(
    () => ({ user, booting, login, register, changePassword, logout, reloadMe }),
    [user, booting, login, register, changePassword, logout, reloadMe],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
