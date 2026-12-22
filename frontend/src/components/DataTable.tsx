import { useEffect, useState } from 'react';
import type { ReactNode } from 'react';
import { ArrowDown, ArrowUp, ArrowUpDown, ChevronLeft, ChevronRight, Search } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import EmptyState from './EmptyState';
import { LoadingSpinner } from './LoadingSpinner';

export interface Column<T> {
  key: string;
  header: string;
  /** Server field name enabling sorting for this column. */
  sortKey?: string;
  render?: (row: T) => ReactNode;
  cellClassName?: string;
  headerClassName?: string;
  align?: 'start' | 'end' | 'center';
}

interface DataTableProps<T> {
  columns: Column<T>[];
  rows: T[];
  loading?: boolean;
  error?: string | null;
  onRetry?: () => void;
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  onPageChange: (page: number) => void;
  onSizeChange?: (size: number) => void;
  query?: string;
  onQueryChange?: (query: string) => void;
  searchPlaceholder?: string;
  sort?: string;
  onSortChange?: (sort: string) => void;
  emptyTitle?: string;
  emptyDescription?: string;
  emptyAction?: ReactNode;
  rowActions?: (row: T) => ReactNode;
  getRowKey?: (row: T, index: number) => string;
  toolbar?: ReactNode;
}

function alignClass(align?: string): string {
  if (align === 'end') return 'text-end';
  if (align === 'center') return 'text-center';
  return 'text-start';
}

export function DataTable<T>(props: DataTableProps<T>) {
  const {
    columns,
    rows,
    loading,
    error,
    onRetry,
    page,
    size,
    totalElements,
    totalPages,
    onPageChange,
    onSizeChange,
    query,
    onQueryChange,
    searchPlaceholder,
    sort,
    onSortChange,
    emptyTitle,
    emptyDescription,
    emptyAction,
    rowActions,
    getRowKey,
    toolbar,
  } = props;
  const { t } = useTranslation();
  const [draft, setDraft] = useState(query ?? '');

  useEffect(() => {
    setDraft(query ?? '');
  }, [query]);

  useEffect(() => {
    if (!onQueryChange) return;
    const trimmed = draft.trim();
    if (trimmed === (query ?? '').trim()) return;
    const timer = window.setTimeout(() => onQueryChange(trimmed), 350);
    return () => window.clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [draft]);

  const currentSortField = sort ? sort.split(',')[0] : '';
  const currentSortDir = sort ? sort.split(',')[1] : '';

  const toggleSort = (field: string) => {
    if (!onSortChange) return;
    if (currentSortField === field && currentSortDir === 'asc') {
      onSortChange(`${field},desc`);
    } else {
      onSortChange(`${field},asc`);
    }
  };

  const from = totalElements === 0 ? 0 : page * size + 1;
  const to = Math.min(totalElements, page * size + size);

  return (
    <div className="card overflow-hidden">
      {(onQueryChange || toolbar) && (
        <div className="flex flex-col gap-3 border-b border-gray-100 px-4 py-3 sm:flex-row sm:items-center sm:justify-between">
          {onQueryChange ? (
            <div className="relative w-full sm:max-w-xs">
              <Search
                className="pointer-events-none absolute start-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-400"
                aria-hidden="true"
              />
              <input
                type="search"
                value={draft}
                onChange={(e) => setDraft(e.target.value)}
                placeholder={searchPlaceholder ?? t('common.searchPlaceholder')}
                aria-label={t('common.search')}
                className="input-base ps-9"
              />
            </div>
          ) : (
            <div />
          )}
          {toolbar ? <div className="flex flex-wrap items-center gap-2">{toolbar}</div> : null}
        </div>
      )}

      {error ? (
        <div className="px-4 py-6 text-center">
          <p className="text-sm font-medium text-red-600" role="alert">
            {error}
          </p>
          {onRetry ? (
            <button type="button" className="btn-secondary mt-3" onClick={onRetry}>
              {t('common.retry')}
            </button>
          ) : null}
        </div>
      ) : loading ? (
        <LoadingSpinner label={t('common.loading')} />
      ) : rows.length === 0 ? (
        <EmptyState title={emptyTitle ?? t('common.noDataTitle')} description={emptyDescription ?? t('common.noDataDescription')} action={emptyAction} />
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full min-w-[640px] border-collapse text-sm">
            <thead>
              <tr className="border-b border-navy bg-navy">
                {columns.map((column) => {
                  const isSorted = currentSortField === column.sortKey;
                  const ariaSort = !column.sortKey ? undefined : isSorted ? (currentSortDir === 'asc' ? 'ascending' : 'descending') : 'none';
                  return (
                    <th
                      key={column.key}
                      scope="col"
                      aria-sort={ariaSort}
                      className={`px-4 py-3 text-xs font-semibold uppercase tracking-wide text-white/90 ${alignClass(column.align)} ${column.headerClassName ?? ''}`}
                    >
                      {column.sortKey && onSortChange ? (
                        <button
                          type="button"
                          onClick={() => toggleSort(column.sortKey as string)}
                          className={`inline-flex items-center gap-1 hover:text-gold-300 ${isSorted ? 'text-gold-300' : ''}`}
                        >
                          {column.header}
                          {isSorted ? (
                            currentSortDir === 'asc' ? (
                              <ArrowUp className="h-3.5 w-3.5" aria-hidden="true" />
                            ) : (
                              <ArrowDown className="h-3.5 w-3.5" aria-hidden="true" />
                            )
                          ) : (
                            <ArrowUpDown className="h-3.5 w-3.5 opacity-50" aria-hidden="true" />
                          )}
                        </button>
                      ) : (
                        column.header
                      )}
                    </th>
                  );
                })}
                {rowActions ? (
                  <th scope="col" className="px-4 py-3 text-end text-xs font-semibold uppercase tracking-wide text-white/90">
                    {t('common.actions')}
                  </th>
                ) : null}
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-50">
              {rows.map((row, index) => (
                <tr key={getRowKey ? getRowKey(row, index) : index} className="hover:bg-gray-50/80">
                  {columns.map((column) => (
                    <td
                      key={column.key}
                      className={`px-4 py-3 align-middle text-gray-700 ${alignClass(column.align)} ${column.cellClassName ?? ''}`}
                    >
                      {column.render ? column.render(row) : String((row as Record<string, unknown>)[column.key] ?? '')}
                    </td>
                  ))}
                  {rowActions ? (
                    <td className="whitespace-nowrap px-4 py-3 text-end">
                      <div className="inline-flex items-center gap-1">{rowActions(row)}</div>
                    </td>
                  ) : null}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {!error && !loading && rows.length > 0 && (totalPages > 1 || (onSizeChange && totalElements > 10)) ? (
        <div className="flex flex-col gap-3 border-t border-gray-100 px-4 py-3 text-sm text-gray-600 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-center gap-3">
            <span>
              {from}–{to} {t('common.of')} {totalElements} {t('common.results')}
            </span>
            {onSizeChange ? (
              <label className="flex items-center gap-2">
                <span className="text-xs text-gray-500">{t('common.rowsPerPage')}</span>
                <select
                  className="rounded border border-gray-300 bg-white px-2 py-1 text-sm"
                  value={size}
                  onChange={(e) => onSizeChange(Number(e.target.value))}
                  aria-label={t('common.rowsPerPage')}
                >
                  {[10, 25, 50, 100].map((n) => (
                    <option key={n} value={n}>
                      {n}
                    </option>
                  ))}
                </select>
              </label>
            ) : null}
          </div>
          <div className="flex items-center gap-2">
            <button
              type="button"
              className="btn-secondary px-3 py-1.5"
              onClick={() => onPageChange(page - 1)}
              disabled={page <= 0}
              aria-label={t('common.prev')}
            >
              <ChevronLeft className="h-4 w-4 rtl:rotate-180" aria-hidden="true" />
              <span className="hidden sm:inline">{t('common.prev')}</span>
            </button>
            <span className="text-xs">
              {t('common.page')} {totalPages === 0 ? 0 : page + 1} {t('common.of')} {totalPages}
            </span>
            <button
              type="button"
              className="btn-secondary px-3 py-1.5"
              onClick={() => onPageChange(page + 1)}
              disabled={page + 1 >= totalPages}
              aria-label={t('common.next')}
            >
              <span className="hidden sm:inline">{t('common.next')}</span>
              <ChevronRight className="h-4 w-4 rtl:rotate-180" aria-hidden="true" />
            </button>
          </div>
        </div>
      ) : null}
    </div>
  );
}

export default DataTable;
