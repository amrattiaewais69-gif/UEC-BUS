import { QrCode } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useResource } from '../hooks/useData';
import { PageHeader } from '../components/PageHeader';
import { Card } from '../components/Card';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { StatusBadge } from '../components/StatusBadge';
import type { QrCredentialMeta } from '../types';

export default function StudentQrPage() {
  const { t } = useTranslation();
  const { data, loading, error } = useResource<QrCredentialMeta>('/qr/my');

  return (
    <div>
      <PageHeader title={t('qr.myTitle')} subtitle={t('qr.mySubtitle')} />
      {loading ? (
        <LoadingSpinner label={t('common.loading')} />
      ) : error || !data ? (
        <Card>
          <EmptyState
            icon={<QrCode className="h-6 w-6" aria-hidden="true" />}
            title={t('qr.none')}
            description={error ?? t('qr.noneDescription')}
          />
        </Card>
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          <Card>
            <div className="flex flex-col items-center gap-3">
              {data.qrImageDataUrl ? (
                <img
                  src={data.qrImageDataUrl}
                  alt={t('qr.imageAlt')}
                  width={240}
                  height={240}
                  className="rounded-lg border border-gray-200"
                />
              ) : null}
              <div className="flex w-full items-start justify-between gap-3">
                <div>
                  <p className="text-base font-bold text-gray-900">
                    <span dir="ltr">{data.routeCode}</span> · {data.periodName}
                  </p>
                  <p className="mt-0.5 text-sm text-gray-500" dir="ltr">
                    ref {data.tokenPrefix}
                  </p>
                </div>
                <StatusBadge value={data.status} />
              </div>
            </div>
            <dl className="mt-4 space-y-2 text-sm">
              <div className="flex justify-between gap-3">
                <dt className="text-gray-500">{t('qr.issuedAt')}</dt>
                <dd dir="ltr">{new Date(data.issuedAt).toLocaleString()}</dd>
              </div>
              {data.expiresAt ? (
                <div className="flex justify-between gap-3">
                  <dt className="text-gray-500">{t('qr.expiresAt')}</dt>
                  <dd dir="ltr">{new Date(data.expiresAt).toLocaleString()}</dd>
                </div>
              ) : null}
            </dl>
          </Card>
          <Card>
            <h2 className="text-sm font-semibold text-gray-700">{t('qr.howToUse')}</h2>
            <p className="mt-2 text-sm leading-6 text-gray-600">{t('qr.howToUseBody')}</p>
          </Card>
        </div>
      )}
    </div>
  );
}
