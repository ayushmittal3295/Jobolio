import axios from 'axios';

const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api/v1';

export const api = axios.create({
  baseURL: API_BASE,
  timeout: 25000,
  headers: {
    'Content-Type': 'application/json',
  },
});

export function isTransientWakeError(err: unknown): boolean {
  if (!axios.isAxiosError(err)) return false;
  if (!err.response) return true;
  return err.response.status >= 502 && err.response.status <= 504;
}

export async function pingBackendHealth(): Promise<boolean> {
  if (!API_BASE.startsWith('http')) return true;
  try {
    const healthUrl = `${new URL(API_BASE).origin}/actuator/health`;
    await axios.get(healthUrl, { timeout: 15000 });
    return true;
  } catch {
    return false;
  }
}

const TOKEN_KEY = 'jobolio_access_token';
const REFRESH_KEY = 'jobolio_refresh_token';

export function getStoredTokens() {
  return {
    accessToken: localStorage.getItem(TOKEN_KEY),
    refreshToken: localStorage.getItem(REFRESH_KEY),
  };
}

export function setStoredTokens(accessToken: string, refreshToken: string) {
  localStorage.setItem(TOKEN_KEY, accessToken);
  localStorage.setItem(REFRESH_KEY, refreshToken);
}

export function clearStoredTokens() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(REFRESH_KEY);
}

api.interceptors.request.use((config) => {
  const { accessToken } = getStoredTokens();
  if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`;
  }
  return config;
});

let refreshPromise: Promise<string | null> | null = null;

api.interceptors.response.use(
  (res) => res,
  async (error) => {
    const original = error.config;
    if (error.response?.status === 401 && !original?._retry && !original?.url?.includes('/auth/')) {
      original._retry = true;
      const { refreshToken } = getStoredTokens();
      if (refreshToken) {
        try {
          if (!refreshPromise) {
            refreshPromise = axios
              .post(`${API_BASE}/auth/refresh`, { refreshToken })
              .then((r) => {
                setStoredTokens(r.data.accessToken, r.data.refreshToken);
                return r.data.accessToken as string;
              })
              .finally(() => {
                refreshPromise = null;
              });
          }
          const newAccess = await refreshPromise;
          if (newAccess) {
            original.headers.Authorization = `Bearer ${newAccess}`;
            return api(original);
          }
        } catch (refreshErr) {
          if (!isTransientWakeError(refreshErr)) {
            clearStoredTokens();
            window.location.href = '/login';
          }
        }
      } else {
        clearStoredTokens();
      }
    }
    return Promise.reject(error);
  }
);

export function getErrorMessage(err: unknown): string {
  if (isTransientWakeError(err)) {
    return 'Server is waking up on Render free tier — please wait 30–60 seconds and try again.';
  }
  if (axios.isAxiosError(err)) {
    const data = err.response?.data as { message?: string; fieldErrors?: Record<string, string> } | undefined;
    if (data?.fieldErrors) {
      const first = Object.entries(data.fieldErrors)[0];
      if (first) return `${first[0]}: ${first[1]}`;
    }
    if (data?.message) return data.message;
  }
  if (err instanceof Error) return err.message;
  return 'Something went wrong. Please try again.';
}
