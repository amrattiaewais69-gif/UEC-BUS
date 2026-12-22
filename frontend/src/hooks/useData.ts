import { useCallback, useEffect, useState } from 'react';
import { api, getErrorMessage } from '../api/client';
import type { Page } from '../types';

export interface PagedResult<T> {
  items: T[];
  totalElements: number;
  totalPages: number;
  loading: boolean;
  error: string | null;
  reload: () => void;
}

export interface PagedQuery {
  page: number;
  size: number;
  sort?: string;
  q?: string;
  params?: Record<string, string | number | undefined | null>;
}

/** Fetch a paginated list endpoint (envelope data: {content,page,size,totalElements,totalPages}). */
export function usePagedList<T>(path: string, query: PagedQuery): PagedResult<T> {
  const { page, size, sort, q, params } = query;
  const [items, setItems] = useState<T[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [tick, setTick] = useState(0);

  const paramsKey = JSON.stringify(params ?? {});
  const reload = useCallback(() => setTick((t) => t + 1), []);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    api
      .get(path, { params: { page, size, sort, ...(q ? { q } : {}), ...(params ?? {}) } })
      .then((res) => {
        if (cancelled) return;
        const data = res.data?.data as Page<T> | undefined;
        setItems(data?.content ?? []);
        setTotalElements(data?.totalElements ?? 0);
        setTotalPages(data?.totalPages ?? 0);
      })
      .catch((err) => {
        if (!cancelled) setError(getErrorMessage(err));
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [path, page, size, sort, q, paramsKey, tick]);

  return { items, totalElements, totalPages, loading, error, reload };
}

function normalizeList<T>(data: unknown): T[] {
  if (Array.isArray(data)) return data as T[];
  if (data && typeof data === 'object' && 'content' in data) {
    const content = (data as { content?: unknown }).content;
    if (Array.isArray(content)) return content as T[];
  }
  return [];
}

/** Fetch an endpoint that returns an array or a paged envelope, normalized to an array. */
export function useSimpleList<T>(path: string | null): {
  items: T[];
  loading: boolean;
  error: string | null;
  reload: () => void;
} {
  const [items, setItems] = useState<T[]>([]);
  const [loading, setLoading] = useState<boolean>(Boolean(path));
  const [error, setError] = useState<string | null>(null);
  const [tick, setTick] = useState(0);
  const reload = useCallback(() => setTick((t) => t + 1), []);

  useEffect(() => {
    if (!path) {
      setItems([]);
      setLoading(false);
      return;
    }
    let cancelled = false;
    setLoading(true);
    setError(null);
    api
      .get(path)
      .then((res) => {
        if (!cancelled) setItems(normalizeList<T>(res.data?.data));
      })
      .catch((err) => {
        if (!cancelled) setError(getErrorMessage(err));
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [path, tick]);

  return { items, loading, error, reload };
}

/** Fetch a single resource (envelope data: object). Pass null to disable. */
export function useResource<T>(path: string | null): {
  data: T | null;
  loading: boolean;
  error: string | null;
  reload: () => void;
} {
  const [data, setData] = useState<T | null>(null);
  const [loading, setLoading] = useState<boolean>(Boolean(path));
  const [error, setError] = useState<string | null>(null);
  const [tick, setTick] = useState(0);
  const reload = useCallback(() => setTick((t) => t + 1), []);

  useEffect(() => {
    if (!path) {
      setData(null);
      setLoading(false);
      return;
    }
    let cancelled = false;
    setLoading(true);
    setError(null);
    api
      .get(path)
      .then((res) => {
        if (!cancelled) setData((res.data?.data as T) ?? null);
      })
      .catch((err) => {
        if (!cancelled) setError(getErrorMessage(err));
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [path, tick]);

  return { data, loading, error, reload };
}
