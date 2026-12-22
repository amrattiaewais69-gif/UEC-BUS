import { useState } from 'react';
import { Bell } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { usePagedList } from '../hooks/useData';
import { PageHeader } from '../components/PageHeader';
import { Card } from '../components/Card';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { EmptyState } from '../components/EmptyState';
import { StatusBadge } from '../components/StatusBadge';

interface NotificationRow {
  id: string;
  templateCode: string;
  channel?: string;
  subject?: string;
  status?: string;
  sentAt?: string;
  createdAt: string;
}

export default function NotificationsPage() {
  const { t } = useTranslation();
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<NotificationRow>(
    '/notifications/me',
    { page, size, sort: 'createdAt,desc' },
  );

  const columns: Column<NotificationRow>[] = [
    {
      key: 'subject',
      header: t('notifications.subject'),
      render: (row) => <span className="font-medium text-gray-800">{row.subject ?? row.templateCode}</span>,
    },
    {
      key: 'template',
      header: t('notifications.template'),
      render: (row) => <span dir="ltr" className="font-mono text-xs text-gray-500">{row.templateCode}</span>,
    },
    {
      key: 'channel',
      header: t('notifications.channel'),
      render: (row) => <span dir="ltr">{row.channel ?? '—'}</span>,
    },
    {
      key: 'status',
      header: t('common.status'),
      render: (row) => <StatusBadge value={row.status ?? 'PENDING'} />,
    },
    {
      key: 'time',
      header: t('notifications.sentAt'),
      render: (row) => (
        <span dir="ltr" className="text-xs text-gray-500">
          {row.sentAt ?? row.createdAt
            ? new Date((row.sentAt ?? row.createdAt) as string).toLocaleString()
            : '—'}
        </span>
      ),
    },
  ];

  return (
    <div>
      <PageHeader title={t('notifications.title')} subtitle={t('notifications.subtitle')} />
      {items.length === 0 && !loading && !error ? (
        <Card>
          <EmptyState
            icon={<Bell className="h-6 w-6" aria-hidden="true" />}
            title={t('notifications.empty')}
            description={t('notifications.emptyDescription')}
          />
        </Card>
      ) : (
        <DataTable<NotificationRow>
          columns={columns}
          rows={items}
          loading={loading}
          error={error}
          onRetry={reload}
          page={page}
          size={size}
          totalElements={totalElements}
          totalPages={totalPages}
          onPageChange={setPage}
          onSizeChange={(next) => {
            setSize(next);
            setPage(0);
          }}
          getRowKey={(row) => row.id}
          emptyTitle={t('notifications.empty')}
        />
      )}
    </div>
  );
}
