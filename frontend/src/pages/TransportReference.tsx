import { useState } from 'react';
import type { FormEvent } from 'react';
import { Pencil, Plus, Trash2 } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage, getServerFieldErrors } from '../api/client';
import { usePagedList } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { useAuth } from '../contexts/AuthContext';
import { PageHeader } from '../components/PageHeader';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { Modal } from '../components/Modal';
import { StatusBadge } from '../components/StatusBadge';
import { Checkbox, FormField, TextInput } from '../components/FormField';

interface ReferenceItem {
  id: string;
  code: string;
  name: string;
  active: boolean;
}

type Tab = 'faculties' | 'departments';

function ReferenceTab({ tab, canManage }: { tab: Tab; canManage: boolean }) {
  const { t } = useTranslation();
  const toast = useToast();
  const path = tab === 'faculties' ? '/faculties' : '/departments';

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [q, setQ] = useState('');
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<ReferenceItem>(
    path,
    { page, size, sort: 'code,asc', q },
  );

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<ReferenceItem | null>(null);
  const [deleting, setDeleting] = useState<ReferenceItem | null>(null);
  const [deleteLoading, setDeleteLoading] = useState(false);
  const [code, setCode] = useState('');
  const [name, setName] = useState('');
  const [active, setActive] = useState(true);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);

  const openCreate = () => {
    setEditing(null);
    setCode('');
    setName('');
    setActive(true);
    setErrors({});
    setFormOpen(true);
  };

  const openEdit = (row: ReferenceItem) => {
    setEditing(row);
    setCode(row.code);
    setName(row.name);
    setActive(row.active);
    setErrors({});
    setFormOpen(true);
  };

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const next: Record<string, string> = {};
    if (!code.trim()) next.code = t('reference.codeRequired');
    if (!name.trim()) next.name = t('reference.nameRequired');
    setErrors(next);
    if (Object.keys(next).length > 0) return;
    setSaving(true);
    try {
      const payload = { code: code.trim(), name: name.trim(), active };
      if (editing) {
        await api.put(`${path}/${editing.id}`, payload);
        toast.success(t('common.updated'));
      } else {
        await api.post(path, payload);
        toast.success(t('common.created'));
      }
      setFormOpen(false);
      reload();
    } catch (err) {
      setErrors(getServerFieldErrors(err));
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const confirmDelete = async () => {
    if (!deleting) return;
    setDeleteLoading(true);
    try {
      await api.delete(`${path}/${deleting.id}`);
      toast.success(t('common.deleted'));
      setDeleting(null);
      reload();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setDeleteLoading(false);
    }
  };

  const columns: Column<ReferenceItem>[] = [
    {
      key: 'code',
      header: t('common.code'),
      sortKey: 'code',
      render: (row) => (
        <span dir="ltr" className="font-medium text-gray-800">
          {row.code}
        </span>
      ),
    },
    { key: 'name', header: t('common.name'), sortKey: 'name', render: (row) => <span>{row.name}</span> },
    {
      key: 'active',
      header: t('common.status'),
      render: (row) => <StatusBadge value={row.active ? 'ACTIVE' : 'INACTIVE'} />,
    },
  ];

  return (
    <div>
      <DataTable<ReferenceItem>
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
        sort="code,asc"
        onSortChange={() => {}}
        getRowKey={(row) => row.id}
        emptyTitle={t('common.noDataTitle')}
        rowActions={
          canManage
            ? (row) => (
                <>
                  <button
                    type="button"
                    className="rounded-lg p-1.5 text-gray-400 hover:bg-gray-100 hover:text-gray-700"
                    onClick={() => openEdit(row)}
                    aria-label={t('common.edit')}
                    title={t('common.edit')}
                  >
                    <Pencil className="h-4 w-4" aria-hidden="true" />
                  </button>
                  <button
                    type="button"
                    className="rounded-lg p-1.5 text-gray-400 hover:bg-red-50 hover:text-red-600"
                    onClick={() => setDeleting(row)}
                    aria-label={t('common.delete')}
                    title={t('common.delete')}
                  >
                    <Trash2 className="h-4 w-4" aria-hidden="true" />
                  </button>
                </>
              )
            : undefined
        }
      />

      {canManage ? (
        <div className="mt-3 flex justify-end">
          <button type="button" className="btn-primary" onClick={openCreate}>
            <Plus className="h-4 w-4" aria-hidden="true" />
            {tab === 'faculties' ? t('reference.newFaculty') : t('reference.newDepartment')}
          </button>
        </div>
      ) : null}

      <Modal
        open={formOpen}
        onClose={() => setFormOpen(false)}
        title={editing ? t('common.edit') : t('common.create')}
        footer={
          <>
            <button type="button" className="btn-secondary" onClick={() => setFormOpen(false)} disabled={saving}>
              {t('common.cancel')}
            </button>
            <button type="submit" form="reference-form" className="btn-primary" disabled={saving}>
              {saving ? t('common.saving') : t('common.save')}
            </button>
          </>
        }
      >
        <form id="reference-form" className="flex flex-col gap-4" onSubmit={onSubmit} noValidate>
          <FormField label={t('common.code')} htmlFor="ref-code" required error={errors.code ?? null}>
            <TextInput
              id="ref-code"
              dir="ltr"
              value={code}
              invalid={Boolean(errors.code)}
              onChange={(e) => setCode(e.target.value)}
            />
          </FormField>
          <FormField label={t('common.name')} htmlFor="ref-name" required error={errors.name ?? null}>
            <TextInput
              id="ref-name"
              value={name}
              invalid={Boolean(errors.name)}
              onChange={(e) => setName(e.target.value)}
            />
          </FormField>
          <label htmlFor="ref-active" className="flex items-center gap-2 text-sm text-gray-700">
            <Checkbox id="ref-active" checked={active} onChange={(e) => setActive(e.target.checked)} />
            {t('common.active')}
          </label>
        </form>
      </Modal>

      <ConfirmDialog
        open={Boolean(deleting)}
        title={t('common.deleteConfirmTitle', { name: deleting?.name ?? '' })}
        message={t('reference.deleteMessage')}
        danger
        loading={deleteLoading}
        confirmLabel={t('common.delete')}
        onConfirm={confirmDelete}
        onClose={() => setDeleting(null)}
      />
    </div>
  );
}

export default function TransportReferencePage() {
  const { t } = useTranslation();
  const { user } = useAuth();
  const canManage = user?.permissions.includes('DIRECTORY_MANAGE') ?? false;
  const [tab, setTab] = useState<Tab>('faculties');

  return (
    <div>
      <PageHeader title={t('reference.title')} subtitle={t('reference.subtitle')} />
      <div className="mb-4 flex gap-2" role="tablist" aria-label={t('reference.title')}>
        {(['faculties', 'departments'] as Tab[]).map((value) => (
          <button
            key={value}
            type="button"
            role="tab"
            aria-selected={tab === value}
            onClick={() => setTab(value)}
            className={`rounded-lg px-4 py-2 text-sm font-semibold transition ${
              tab === value
                ? 'bg-primary-600 text-white'
                : 'bg-gray-100 text-gray-600 hover:bg-gray-200'
            }`}
          >
            {t(`reference.${value}`)}
          </button>
        ))}
      </div>
      <ReferenceTab key={tab} tab={tab} canManage={canManage} />
    </div>
  );
}
