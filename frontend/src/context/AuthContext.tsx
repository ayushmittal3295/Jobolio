import React, { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import {
  api,
  clearStoredTokens,
  getStoredTokens,
  isTransientWakeError,
  pingBackendHealth,
  setStoredTokens,
} from '@/lib/api';
import type { AuthResponse, User } from '@/types';

interface AuthContextValue {
  user: User | null;
  loading: boolean;
  wakingUp: boolean;
  wakeSeconds: number;
  retryAuth: () => void;
  login: (email: string, password: string) => Promise<void>;
  register: (fullName: string, email: string, password: string) => Promise<void>;
  loginDemo: () => Promise<void>;
  logout: () => Promise<void>;
  refreshUser: () => Promise<void>;
  setUser: React.Dispatch<React.SetStateAction<User | null>>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);
  const [wakingUp, setWakingUp] = useState(false);
  const [wakeSeconds, setWakeSeconds] = useState(0);
  const retryTimerRef = useRef<number | null>(null);
  const wakeStartedAtRef = useRef<number | null>(null);
  const queryClient = useQueryClient();

  const clearRetryTimer = () => {
    if (retryTimerRef.current !== null) {
      window.clearTimeout(retryTimerRef.current);
      retryTimerRef.current = null;
    }
  };

  const refreshUser = useCallback(async () => {
    clearRetryTimer();
    const { accessToken } = getStoredTokens();
    if (!accessToken) {
      setUser(null);
      setWakingUp(false);
      setLoading(false);
      void pingBackendHealth();
      return;
    }

    if (wakeStartedAtRef.current === null) {
      wakeStartedAtRef.current = Date.now();
    }

    const slowTimer = window.setTimeout(() => {
      setWakingUp(true);
      if (wakeStartedAtRef.current !== null) {
        setWakeSeconds(Math.max(1, Math.round((Date.now() - wakeStartedAtRef.current) / 1000)));
      }
    }, 3000);

    try {
      const res = await api.get<User>('/users/me');
      window.clearTimeout(slowTimer);
      wakeStartedAtRef.current = null;
      setWakingUp(false);
      setWakeSeconds(0);
      setUser(res.data);
      setLoading(false);
    } catch (err) {
      window.clearTimeout(slowTimer);
      if (isTransientWakeError(err)) {
        setWakingUp(true);
        const elapsed = wakeStartedAtRef.current
          ? Math.max(1, Math.round((Date.now() - wakeStartedAtRef.current) / 1000))
          : 5;
        setWakeSeconds(elapsed);
        if (elapsed < 210) {
          retryTimerRef.current = window.setTimeout(() => {
            void refreshUser();
          }, 5000);
          return;
        }
      }
      wakeStartedAtRef.current = null;
      setWakingUp(false);
      clearStoredTokens();
      setUser(null);
      setLoading(false);
    }
  }, []);

  const retryAuth = useCallback(() => {
    setLoading(true);
    void refreshUser();
  }, [refreshUser]);

  useEffect(() => {
    void refreshUser();
    return () => clearRetryTimer();
  }, [refreshUser]);

  useEffect(() => {
    if (!wakingUp || !loading) return;
    const id = window.setInterval(() => {
      if (wakeStartedAtRef.current !== null) {
        setWakeSeconds(Math.max(1, Math.round((Date.now() - wakeStartedAtRef.current) / 1000)));
      }
    }, 1000);
    return () => window.clearInterval(id);
  }, [wakingUp, loading]);

  const applyAuth = (data: AuthResponse) => {
    setStoredTokens(data.accessToken, data.refreshToken);
    queryClient.clear();
    setUser(data.user);
  };

  const login = async (email: string, password: string) => {
    const res = await api.post<AuthResponse>('/auth/login', { email, password });
    applyAuth(res.data);
  };

  const register = async (fullName: string, email: string, password: string) => {
    const res = await api.post<AuthResponse>('/auth/register', { fullName, email, password });
    applyAuth(res.data);
  };

  const loginDemo = async () => {
    const res = await api.post<AuthResponse>('/auth/demo');
    applyAuth(res.data);
  };

  const logout = async () => {
    clearRetryTimer();
    wakeStartedAtRef.current = null;
    setWakingUp(false);
    setWakeSeconds(0);
    const { accessToken } = getStoredTokens();
    clearStoredTokens();
    queryClient.clear();
    setUser(null);
    setLoading(false);
    if (accessToken && !wakingUp) {
      void api.post('/auth/logout', null, {
        headers: { Authorization: `Bearer ${accessToken}` },
      }).catch(() => {});
    }
  };

  return (
    <AuthContext.Provider
      value={{ user, loading, wakingUp, wakeSeconds, retryAuth, login, register, loginDemo, logout, refreshUser, setUser }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
