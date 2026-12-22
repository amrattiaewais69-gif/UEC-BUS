import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { usePagedList, useSimpleList } from '../hooks/useData';
import { PageHeader } from '../components/PageHeader';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { StatusBadge } from '../components/StatusBadge';
import type { Faculty, Student } from '../types';

export default function AccountingStudentsPage() {
  const { t } = useTranslation();

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [sort, setSort] = useState('studentNumber,asc');
  const [q, setQ] = useState('');
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<Student>('/students', {
    page,
    size,
    sort,
    q,
  });

  const faculties = useSimpleList<Faculty>('/faculties?page=0&size=500');
  const facultyName = (id: string) => faculties.items.find((faculty) => faculty.id === id)?.name ?? id;

  const columns: Column<Student>[] = [
    {
      key: 'studentNumber',
      header: t('fields.studentNumber'),
      sortKey: 'studentNumber',
      render: (row) => <span dir="ltr">{row.studentNumber}</span>,
    },
    {
      key: 'fullName',
      header: t('fields.fullName'),
      sortKey: 'fullName',
      render: (row) => <span className="font-medium text-gray-800">{row.fullName}</span>,
    },
    { key: 'faculty', header: t('fields.faculty'), render: (row) => facultyName(row.facultyId) },
    { key: 'email', header: t('fields.email'), render: (row) => <span dir="ltr">{row.email || '—'}</span> },
    { key: 'mobile', header: t('fields.mobile'), render: (row) => <span dir="ltr">{row.mobile || '—'}</span> },
    { key: 'active', header: t('common.status'), render: (row) => <StatusBadge value={row.active ? 'ACTIVE' : 'INACTIVE'} /> },
  ];

  return (
    <div>
      <PageHeader title={t('accounting.students.title')} subtitle={t('accounting.students.subtitle')} />

      <p className="mb-3 inline-flex rounded-lg bg-amber-50 px-3 py-1.5 text-xs font-medium text-amber-700">
        {t('accounting.students.readonly')}
      </p>

      <DataTable<Student>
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
        query={q}
        onQueryChange={(value) => {
          setQ(value);
          setPage(0);
        }}
        sort={sort}
        onSortChange={setSort}
        getRowKey={(row) => row.id}
      />
    </div>
  );
}
