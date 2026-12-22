import { useMemo, useState } from 'react';
import { BarChart3, Download } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage } from '../api/client';
import { useResource } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { PageHeader } from '../components/PageHeader';
import { Card } from '../components/Card';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';

type ReportKey =
  | 'daily-boarding'
  | 'trips'
  | 'subscriptions'
  | 'payments'
  | 'utilization'
  | 'no-shows'
  | 'employee-usage';

type Row = Record<string, string | number | boolean | null>;

interface ReportData {
  rows: Row[];
  totals?: Record<string, string | number | boolean | null>;
}

function todayIso(): string {
  return new Date().toISOString().slice(0, 10);
}

function monthAgoIso(): string {
  const d = new Date();
  d.setDate(d.getDate() - 30);
  return d.toISOString().slice(0, 10);
}

function humanize(key: string): string {
  return key.replace(/_/g, ' ');
}

export default function TransportReportsPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const [report, setReport] = useState<ReportKey>('daily-boarding');
  const [date, setDate] = useState(todayIso());
  const [from, setFrom] = useState(monthAgoIso());
  const [to, setTo] = useState(todayIso());
  const [status, setStatus] = useState('');
  const [routeCode, setRouteCode] = useState('');
  const [downloading, setDownloading] = useState(false);

  const query = useMemo(() => {
    const params = new URLSearchParams();
    if (report === 'daily-boarding') {
      params.set('date', date);
    } else {
      params.set('from', from);
      params.set('to', to);
      if (report === 'subscriptions') {
        if (status) params.set('status', status);
        if (routeCode.trim()) params.set('routeCode', routeCode.trim());
      }
    }
    return `/reports/${report}?${params.toString()}`;
  }, [report, date, from, to, status, routeCode]);

  const { data, loading, error, reload } = useResource<ReportData>(query);
  const rows = data?.rows ?? [];
  const totals = data?.totals ?? null;

  const columns: Column<Row>[] = useMemo(() => {
    const first = rows[0];
    if (!first) return [];
    return Object.keys(first).map((key) => ({
      key,
      header: humanize(key),
      align: ['count', 'approved', 'denied', 'trips', 'boarded', 'seats_offered', 'total', 'total_amount', 'collected'].includes(key)
        ? ('end' as const)
        : ('start' as const),
      render: (row: Row) => {
        const value = row[key];
        if (value === null || value === undefined) return <span>—</span>;
        if (typeof value === 'number') {
          return (
            <span dir="ltr" className="font-medium text-gray-800">
              {value}
            </span>
          );
        }
        return (
          <span className={typeof value === 'string' && /^[0-9a-f-]{36}$/i.test(value) ? 'font-mono text-xs' : ''}>
            {value}
          </span>
        );
      },
    }));
  }, [rows]);

  const downloadCsv = async () => {
    setDownloading(true);
    try {
      const separator = query.includes('?') ? '&' : '?';
      const res = await api.get(`${query}${separator}format=csv`, { responseType: 'blob' });
      const url = window.URL.createObjectURL(new Blob([res.data], { type: 'text/csv;charset=utf-8' }));
      const link = document.createElement('a');
      link.href = url;
      link.download = `${report}.csv`;
      document.body.appendChild(link);
      link.click();
      link.remove();
      window.URL.revokeObjectURL(url);
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setDownloading(false);
    }
  };

  const tabs: ReportKey[] = [
    'daily-boarding',
    'trips',
    'subscriptions',
    'payments',
    'utilization',
    'no-shows',
    'employee-usage',
  ];

  return (
    <div>
      <PageHeader
        title={t('reports.title')}
        subtitle={t('reports.subtitle')}
        actions={
          <button type="button" className="btn-secondary" onClick={downloadCsv} disabled={downloading || rows.length === 0}>
            <Download className="h-4 w-4" aria-hidden="true" />
            {downloading ? t('common.submitting') : t('reports.downloadCsv')}
          </button>
        }
      />

      <div className="mb-4 flex flex-wrap gap-2" role="tablist" aria-label={t('reports.title')}>
        {tabs.map((value) => (
          <button
            key={value}
            type="button"
            role="tab"
            aria-selected={report === value}
            onClick={() => setReport(value)}
            className={`rounded-lg px-3 py-1.5 text-sm font-semibold transition ${
              report === value ? 'bg-primary-600 text-white' : 'bg-gray-100 text-gray-600 hover:bg-gray-200'
            }`}
          >
            {t(`reports.tabs.${value}`)}
          </button>
        ))}
      </div>

      <Card>
        <div className="flex flex-wrap items-end gap-3">
          {report === 'daily-boarding' ? (
            <label className="flex flex-col gap-1 text-sm text-gray-600">
              {t('fields.date')}
              <input
                type="date"
                dir="ltr"
                className="rounded-lg border border-gray-200 px-2 py-1.5 text-sm"
                value={date}
                onChange={(e) => setDate(e.target.value)}
              />
            </label>
          ) : (
            <>
              <label className="flex flex-col gap-1 text-sm text-gray-600">
                {t('reports.from')}
                <input
                  type="date"
                  dir="ltr"
                  className="rounded-lg border border-gray-200 px-2 py-1.5 text-sm"
                  value={from}
                  onChange={(e) => setFrom(e.target.value)}
                />
              </label>
              <label className="flex flex-col gap-1 text-sm text-gray-600">
                {t('reports.to')}
                <input
                  type="date"
                  dir="ltr"
                  className="rounded-lg border border-gray-200 px-2 py-1.5 text-sm"
                  value={to}
                  onChange={(e) => setTo(e.target.value)}
                />
              </label>
            </>
          )}
          {report === 'subscriptions' ? (
            <>
              <label className="flex flex-col gap-1 text-sm text-gray-600">
                {t('common.status')}
                <input
                  className="rounded-lg border border-gray-200 px-2 py-1.5 text-sm"
                  value={status}
                  dir="ltr"
                  placeholder="ACTIVE"
                  onChange={(e) => setStatus(e.target.value.toUpperCase())}
                />
              </label>
              <label className="flex flex-col gap-1 text-sm text-gray-600">
                {t('fields.route')}
                <input
                  className="rounded-lg border border-gray-200 px-2 py-1.5 text-sm"
                  value={routeCode}
                  dir="ltr"
                  placeholder="R1"
                  onChange={(e) => setRouteCode(e.target.value.toUpperCase())}
                />
              </label>
            </>
          ) : null}
        </div>

        {totals ? (
          <dl className="mt-3 grid grid-cols-2 gap-2 rounded-lg bg-primary-50 px-3 py-2 sm:grid-cols-4">
            {Object.entries(totals).map(([key, value]) => (
              <div key={key} className="text-sm">
                <dt className="text-xs text-primary-700/70">{humanize(key)}</dt>
                <dd dir="ltr" className="font-bold text-primary-900">
                  {value === null || value === undefined ? '—' : String(value)}
                </dd>
              </div>
            ))}
          </dl>
        ) : null}
      </Card>

      <div className="mt-4">
        {loading ? (
          <Card>
            <LoadingSpinner label={t('common.loading')} />
          </Card>
        ) : error ? (
          <Card>
            <EmptyState
              icon={<BarChart3 className="h-6 w-6" aria-hidden="true" />}
              title={t('common.errorTitle')}
              description={error}
            />
          </Card>
        ) : (
          <DataTable<Row>
            columns={columns}
            rows={rows}
            loading={false}
            error={null}
            onRetry={reload}
            page={0}
            size={rows.length || 10}
            totalElements={rows.length}
            totalPages={1}
            onPageChange={() => {}}
            onSizeChange={() => {}}
            getRowKey={(_, index) => `${report}-${index}`}
            emptyTitle={t('common.noDataTitle')}
          />
        )}
      </div>
    </div>
  );
}
