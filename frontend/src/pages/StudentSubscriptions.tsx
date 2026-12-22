import { useTranslation } from 'react-i18next';
import { Wallet } from 'lucide-react';
import { PageHeader } from '../components/PageHeader';
import { Card } from '../components/Card';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { StatusBadge } from '../components/StatusBadge';
import { useResource } from '../hooks/useData';
import type { Subscription } from '../types';

function normalizeMany<T>(data: T[] | T | null): T[] {
  if (!data) return [];
  return Array.isArray(data) ? data : [data];
}

export default function StudentSubscriptionsPage() {
  const { t } = useTranslation();
  const { data, loading, error } = useResource<Subscription[] | Subscription>('/subscriptions/me');
  const subscriptions = normalizeMany<Subscription>(data);

  return (
    <div>
      <PageHeader title={t('student.subscriptions.title')} subtitle={t('student.subscriptions.subtitle')} />

      {loading ? (
        <LoadingSpinner label={t('common.loading')} />
      ) : error ? (
        <p role="alert" className="rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700">
          {error}
        </p>
      ) : subscriptions.length === 0 ? (
        <Card>
          <EmptyState
            icon={<Wallet className="h-6 w-6" aria-hidden="true" />}
            title={t('student.subscriptions.empty')}
            description={t('student.subscriptions.emptyDescription')}
          />
        </Card>
      ) : (
        <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
          {subscriptions.map((subscription) => (
            <Card key={subscription.id}>
              <div className="flex items-start justify-between gap-3">
                <div>
                  <p className="text-sm font-semibold text-gray-800">
                    {subscription.routeName ?? subscription.routeId}
                  </p>
                  <p className="mt-0.5 text-xs text-gray-400">{subscription.periodName ?? ''}</p>
                </div>
                <StatusBadge value={subscription.status} />
              </div>
              <dl className="mt-3 divide-y divide-gray-50 text-sm">
                <div className="flex items-center justify-between gap-3 py-2">
                  <dt className="text-gray-500">{t('transport.subscriptions.bus')}</dt>
                  <dd className="font-medium text-gray-800">{subscription.busNumber ?? '—'}</dd>
                </div>
                <div className="flex items-center justify-between gap-3 py-2">
                  <dt className="text-gray-500">{t('student.dashboard.pickupPoint')}</dt>
                  <dd className="font-medium text-gray-800">{subscription.pickupPointName ?? '—'}</dd>
                </div>
                <div className="flex items-center justify-between gap-3 py-2">
                  <dt className="text-gray-500">{t('student.dashboard.seat')}</dt>
                  <dd className="font-medium text-gray-800">{subscription.seatNumber ?? '—'}</dd>
                </div>
              </dl>
            </Card>
          ))}
        </div>
      )}
    </div>
  );
}
