import axios, { AxiosError, AxiosRequestConfig, InternalAxiosRequestConfig } from 'axios';
import type { ApiErrorEnvelope } from '../types';

const baseURL =
  (import.meta.env.VITE_API_BASE_URL && import.meta.env.VITE_API_BASE_URL.trim() !== ''
    ? import.meta.env.VITE_API_BASE_URL
    : '/api') || '/api';

/** Access token lives ONLY in memory — never persisted to storage. */
let accessToken: string | null = null;

export const tokenStore = {
  get(): string | null {
    return accessToken;
  },
  set(token: string | null): void {
    accessToken = token;
  },
};

export const api = axios.create({
  baseURL,
  withCredentials: true,
});

api.defaults.headers.common['X-Requested-With'] = 'XMLHttpRequest';

api.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  config.headers.set('X-Requested-With', 'XMLHttpRequest');
  if (accessToken) {
    config.headers.set('Authorization', `Bearer ${accessToken}`);
  }
  return config;
});

const AUTH_PATHS = ['/auth/login', '/auth/refresh', '/auth/logout'];

let refreshPromise: Promise<string | null> | null = null;

/** Refresh the session once (shared across concurrent callers). Returns new access token or null. */
export function refreshSession(): Promise<string | null> {
  if (!refreshPromise) {
    refreshPromise = axios
      .post(
        `${baseURL}/auth/refresh`,
        {},
        { withCredentials: true, headers: { 'X-Requested-With': 'XMLHttpRequest' } },
      )
      .then((res) => {
        const token: string | undefined = res.data?.data?.accessToken;
        tokenStore.set(token ?? null);
        return token ?? null;
      })
      .catch(() => null)
      .finally(() => {
        refreshPromise = null;
      });
  }
  return refreshPromise;
}

let unauthorizedHandler: (() => void) | null = null;

export function setUnauthorizedHandler(handler: (() => void) | null): void {
  unauthorizedHandler = handler;
}

type RetriableConfig = AxiosRequestConfig & { _retry?: boolean };

api.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const config = error.config as RetriableConfig | undefined;
    const status = error.response?.status;
    const url = config?.url ?? '';
    const isAuthPath = AUTH_PATHS.some((p) => url.includes(p));

    if (status === 401 && config && !config._retry && !isAuthPath) {
      config._retry = true;
      const token = await refreshSession();
      if (token) {
        return api.request(config);
      }
      tokenStore.set(null);
      unauthorizedHandler?.();
    }
    return Promise.reject(error);
  },
);

export function isAuthEndpoint(url: string): boolean {
  return AUTH_PATHS.some((p) => url.includes(p));
}

export function getErrorEnvelope(error: unknown): ApiErrorEnvelope | null {
  if (axios.isAxiosError(error)) {
    const data = error.response?.data;
    if (data && typeof data === 'object' && 'success' in data && (data as { success: boolean }).success === false) {
      return data as ApiErrorEnvelope;
    }
  }
  return null;
}

/** Human readable message from any error (uses server envelope when present). */
export function getErrorMessage(error: unknown): string {
  const envelope = getErrorEnvelope(error);
  if (envelope) {
    if (envelope.errors && envelope.errors.length > 0) {
      return envelope.errors.map((e) => e.message).join(', ');
    }
    return envelope.message;
  }
  if (axios.isAxiosError(error)) {
    if (!error.response) return 'Network error — please check your connection.';
    return error.message;
  }
  if (error instanceof Error) return error.message;
  return String(error);
}

/** Map of field -> message from the server envelope (for form field errors). */
export function getServerFieldErrors(error: unknown): Record<string, string> {
  const envelope = getErrorEnvelope(error);
  const result: Record<string, string> = {};
  if (envelope?.errors) {
    for (const item of envelope.errors) {
      if (item.field) result[item.field] = item.message;
    }
  }
  return result;
}
