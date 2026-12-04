import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { api, setUnauthorizedHandler, tokenStore } from '../api/client';
import type { User } from '../api/types';

interface AuthState {
  user: User | null;
  loading: boolean;
  /** True right after the user clicked "Sign out" (drives the confirmation on the login page). */
  justSignedOut: boolean;
  login: (email: string, password: string) => Promise<User>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthState | undefined>(undefined);

/** React context = app-wide state without passing props through every component. */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState<boolean>(() => tokenStore.get() !== null);
  const [justSignedOut, setJustSignedOut] = useState(false);

  const clear = useCallback(() => {
    tokenStore.clear();
    setUser(null);
  }, []);

  useEffect(() => {
    setUnauthorizedHandler(clear);
    // Page refresh: we still have a token, so ask the server who we are.
    if (tokenStore.get()) {
      api.me().then(setUser).catch(clear).finally(() => setLoading(false));
    }
  }, [clear]);

  const login = useCallback(async (email: string, password: string) => {
    const response = await api.login(email, password);
    tokenStore.set(response.token);
    setJustSignedOut(false);
    setUser(response.user);
    return response.user;
  }, []);

  const logout = useCallback(async () => {
    try {
      await api.logout();
    } finally {
      // Set the flag in the same render as clearing the user. (BUG-002: previously the page
      // navigated with router state AFTER logout, but the route guard had already redirected.)
      setJustSignedOut(true);
      clear();
    }
  }, [clear]);

  const value = useMemo(() => ({ user, loading, justSignedOut, login, logout }), [user, loading, justSignedOut, login, logout]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside <AuthProvider>');
  return ctx;
}
