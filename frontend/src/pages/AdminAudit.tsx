import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { usePagedList } from '../hooks/useData';
import { PageHeader } from '../components/PageHeader';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import type { AuditEntry } from '../types';

export default function AdminAuditPage() {
  const { t } = useTranslation();

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(25);
  const [sort, setSort] = useState('timestamp,desc');
  const [userId, setUserId] = useState('');
  const [entityType, setEntityType] = useState('');
  const [applied, setApplied] = useState({ userId: '', entityType: '' });

  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<AuditEntry>('/audit', {
    page,
    size,
    sort,
    params: { userId: applied.userId || undefined, entityType: applied.entityType || undefined },
  });

  const columns: Column<AuditEntry>[] = [
    {
      key: 'timestamp',
      header: t('admin.audit.timestamp'),
      sortKey: 'timestamp',
      render: (row) => <span dir="ltr">{row.timestamp ?? row.createdAt ?? '—'}</span>,
    },
    {
      key: 'actor',
      header: t('admin.audit.actor'),
      sortKey: 'userId',
      render: (row) => <span className="font-medium text-gray-800">{row.userEmail ?? row.actor ?? row.userId ?? '—'}</span>,
    },
    { key: 'entity', header: t('admin.audit.entity'), sortKey: 'entityType', render: (row) => row.entityType ?? '—' },
    { key: 'entityId', header: `${t('admin.audit.entity')} ID`, render: (row) => <span dir="ltr">{row.entityId ?? '—'}</span> },
    { key: 'action', header: t('admin.audit.action'), render: (row) => row.action ?? '—' },
    { key: 'details', header: t('common.description'), render: (row) => <span className="text-gray-500">{row.details ?? '—'}</span> },
  ];

  return (
    <div>
      <PageHeader title={t('admin.audit.title')} subtitle={t('admin.audit.subtitle')} />

      <DataTable<AuditEntry>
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
        sort={sort}
        onSortChange={setSort}
        getRowKey={(row, index) => row.id ?? `${index}`}
        toolbar={
          <form
            className="flex flex-wrap items-center gap-2"
            onSubmit={(event) => {
              event.preventDefault();
              setPage(0);
              setApplied({ userId: userId.trim(), entityType: entityType.trim() });
            }}
          >
            <input
              className="rounded-lg border border-gray-300 bg-white px-3 py-2 text-sm"
              value={userId}
              onChange={(e) => setUserId(e.target.value)}
              placeholder={t('fields.userId')}
              aria-label={t('fields.userId')}
            />
            <input
              className="rounded-lg border border-gray-300 bg-white px-3 py-2 text-sm"
              value={entityType}
              onChange={(e) => setEntityType(e.target.value)}
              placeholder={t('fields.entityType')}
              aria-label={t('fields.entityType')}
            />
            <button type="submit" className="btn-secondary px-3 py-1.5">
              {t('admin.audit.filterApply')}
            </button>
          </form>
        }
      />
    </div>
  );
}
