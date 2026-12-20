import axios from 'axios';

const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api/v1';

export const api = axios.create({
  baseURL: API_BASE,
  headers: {
    'Content-Type': 'application/json',
  },
});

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
        } catch {
          clearStoredTokens();
          window.location.href = '/login';
        }
      } else {
        clearStoredTokens();
      }
    }
    return Promise.reject(error);
  }
);

export function getErrorMessage(err: unknown): string {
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
