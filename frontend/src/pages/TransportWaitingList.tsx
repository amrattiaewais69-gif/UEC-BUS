import { useState } from 'react';
import { ListOrdered, Play } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage } from '../api/client';
import { useSimpleList } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { useAuth } from '../contexts/AuthContext';
import { PageHeader } from '../components/PageHeader';
import { Card } from '../components/Card';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { StatusBadge } from '../components/StatusBadge';
import { FormField, Select } from '../components/FormField';
import type { AllocationResult, BusRoute, ReplayResult, SubscriptionPeriod, WaitingListEntry } from '../types';

export default function TransportWaitingListPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const { user } = useAuth();
  const canManage = user?.permissions.includes('WAITING_LIST_MANAGE') ?? false;

  const { items: routes } = useSimpleList<BusRoute>('/routes?size=200');
  const { items: periods } = useSimpleList<SubscriptionPeriod>('/subscription-periods?size=200');
  const [routeId, setRouteId] = useState('');
  const [periodId, setPeriodId] = useState('');
  const [running, setRunning] = useState(false);
  const [lastRun, setLastRun] = useState<AllocationResult | ReplayResult | null>(null);
  const [lastKind, setLastKind] = useState<'run' | 'replay'>('run');

  const { items, loading, error, reload } = useSimpleList<WaitingListEntry>(
    routeId ? `/waiting-list?routeId=${routeId}` : null,
  );

  const run = async (kind: 'run' | 'replay') => {
    if (!routeId || !periodId) {
      toast.error(t('waiting.pickRoutePeriod'));
      return;
    }
    setRunning(true);
    try {
      const res = await api.post(`/allocations/${kind}`, { routeId, periodId });
      setLastRun(res.data?.data as AllocationResult & ReplayResult);
      setLastKind(kind);
      toast.success(t('common.saved'));
      reload();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setRunning(false);
    }
  };

  const columns: Column<WaitingListEntry>[] = [
    {
      key: 'position',
      header: '#',
      align: 'end',
      render: (row) => <span dir="ltr">{row.position}</span>,
    },
    {
      key: 'student',
      header: t('fields.student'),
      render: (row) => (
        <span>
          <span className="font-medium text-gray-800">{row.student?.fullName ?? '—'}</span>
          <span className="ms-2 text-xs text-gray-400" dir="ltr">
            {row.student?.studentNumber}
          </span>
        </span>
      ),
    },
    {
      key: 'period',
      header: t('fields.period'),
      render: (row) => <span>{row.subscriptionPeriod?.name ?? '—'}</span>,
    },
    {
      key: 'requested',
      header: t('waiting.requestedAt'),
      render: (row) => (
        <span dir="ltr">{new Date(row.requestedAt).toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' })}</span>
      ),
    },
    {
      key: 'status',
      header: t('common.status'),
      render: (row) => <StatusBadge value={row.status} />,
    },
  ];

  return (
    <div>
      <PageHeader
        title={t('waiting.title')}
        subtitle={t('waiting.subtitle')}
        actions={
          canManage ? (
            <div className="flex items-center gap-2">
              <button type="button" className="btn-secondary" onClick={() => run('run')} disabled={running}>
                <Play className="h-4 w-4" aria-hidden="true" />
                {running && lastKind === 'run' ? t('common.submitting') : t('waiting.runAllocation')}
              </button>
              <button type="button" className="btn-primary" onClick={() => run('replay')} disabled={running}>
                <Play className="h-4 w-4" aria-hidden="true" />
                {running && lastKind === 'replay' ? t('common.submitting') : t('waiting.replay')}
              </button>
            </div>
          ) : undefined
        }
      />

      <Card>
        <div className="grid gap-4 sm:grid-cols-2">
          <FormField label={t('fields.route')} htmlFor="wl-route" required>
            <Select id="wl-route" value={routeId} onChange={(e) => setRouteId(e.target.value)}>
              <option value="">{t('common.selectOption')}</option>
              {routes.map((r) => (
                <option key={r.id} value={r.id}>
                  {r.routeCode} · {r.routeName}
                </option>
              ))}
            </Select>
          </FormField>
          <FormField label={t('fields.period')} htmlFor="wl-period" required>
            <Select id="wl-period" value={periodId} onChange={(e) => setPeriodId(e.target.value)}>
              <option value="">{t('common.selectOption')}</option>
              {periods.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name}
                </option>
              ))}
            </Select>
          </FormField>
        </div>
        {lastRun ? (
          <p className="mt-3 rounded-lg bg-primary-50 px-3 py-2 text-sm text-primary-900" role="status">
            {t('waiting.lastResult', {
              capacity: lastRun.capacity,
              active: lastRun.activeCount,
              extra:
                lastKind === 'run'
                  ? t('waiting.movedToWaiting', {
                      count: (lastRun as AllocationResult).movedToWaiting.length,
                    })
                  : t('waiting.promoted', {
                      count: (lastRun as ReplayResult).promotedSubscriptionIds.length,
                    }),
            })}
          </p>
        ) : null}
      </Card>

      <div className="mt-4">
        {!routeId ? (
          <Card>
            <EmptyState
              icon={<ListOrdered className="h-6 w-6" aria-hidden="true" />}
              title={t('waiting.pickRoute')}
              description={t('waiting.pickRouteDescription')}
            />
          </Card>
        ) : (
          <DataTable<WaitingListEntry>
            columns={columns}
            rows={items}
            loading={loading}
            error={error}
            onRetry={reload}
            page={0}
            size={items.length || 10}
            totalElements={items.length}
            totalPages={1}
            onPageChange={() => {}}
            onSizeChange={() => {}}
            getRowKey={(row) => row.id}
            emptyTitle={t('common.noDataTitle')}
          />
        )}
        {loading && routeId ? <LoadingSpinner label={t('common.loading')} /> : null}
      </div>
    </div>
  );
}
