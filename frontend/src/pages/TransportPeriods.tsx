import { useState } from 'react';
import type { FormEvent } from 'react';
import { CalendarRange, Pencil, Plus, Trash2 } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage, getServerFieldErrors } from '../api/client';
import { usePagedList } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { PageHeader } from '../components/PageHeader';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { Modal } from '../components/Modal';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { StatusBadge } from '../components/StatusBadge';
import { Checkbox, FormField, TextInput } from '../components/FormField';
import type { SubscriptionPeriod } from '../types';

interface PeriodFormState {
  name: string;
  startDate: string;
  endDate: string;
  active: boolean;
}

const emptyForm: PeriodFormState = { name: '', startDate: '', endDate: '', active: true };

export default function TransportPeriodsPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [sort, setSort] = useState('startDate,desc');
  const [q, setQ] = useState('');
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<SubscriptionPeriod>(
    '/subscription-periods',
    { page, size, sort, q },
  );

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<SubscriptionPeriod | null>(null);
  const [form, setForm] = useState<PeriodFormState>(emptyForm);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);
  const [deleting, setDeleting] = useState<SubscriptionPeriod | null>(null);
  const [deleteLoading, setDeleteLoading] = useState(false);

  const set = (key: keyof PeriodFormState, value: string | boolean) => {
    setForm((prev) => ({ ...prev, [key]: value }));
    setErrors((prev) => {
      if (!prev[key]) return prev;
      const next = { ...prev };
      delete next[key];
      return next;
    });
  };

  const openCreate = () => {
    setEditing(null);
    setForm(emptyForm);
    setErrors({});
    setFormOpen(true);
  };

  const openEdit = (period: SubscriptionPeriod) => {
    setEditing(period);
    setForm({
      name: period.name,
      startDate: period.startDate,
      endDate: period.endDate,
      active: period.active,
    });
    setErrors({});
    setFormOpen(true);
  };

  const validate = (): boolean => {
    const next: Record<string, string> = {};
    if (!form.name.trim()) next.name = t('transport.periods.nameRequired');
    if (!form.startDate) next.startDate = t('transport.periods.startRequired');
    if (!form.endDate) next.endDate = t('transport.periods.endRequired');
    if (form.startDate && form.endDate && form.endDate <= form.startDate) {
      next.endDate = t('transport.periods.endAfterStart');
    }
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (!validate()) return;
    setSaving(true);
    const payload = {
      name: form.name.trim(),
      startDate: form.startDate,
      endDate: form.endDate,
      active: form.active,
    };
    try {
      if (editing) {
        await api.put(`/subscription-periods/${editing.id}`, payload);
        toast.success(t('common.updated'));
      } else {
        await api.post('/subscription-periods', payload);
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
      await api.delete(`/subscription-periods/${deleting.id}`);
      toast.success(t('common.deleted'));
      setDeleting(null);
      reload();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setDeleteLoading(false);
    }
  };

  const columns: Column<SubscriptionPeriod>[] = [
    {
      key: 'name',
      header: t('common.name'),
      sortKey: 'name',
      render: (row) => (
        <span className="inline-flex items-center gap-2 font-medium text-gray-800">
          <CalendarRange className="h-4 w-4 text-primary-600" aria-hidden="true" />
          {row.name}
        </span>
      ),
    },
    { key: 'startDate', header: t('fields.startDate'), sortKey: 'startDate', render: (row) => <span dir="ltr">{row.startDate}</span> },
    { key: 'endDate', header: t('fields.endDate'), sortKey: 'endDate', render: (row) => <span dir="ltr">{row.endDate}</span> },
    { key: 'active', header: t('common.status'), render: (row) => <StatusBadge value={row.active ? 'ACTIVE' : 'INACTIVE'} /> },
  ];

  return (
    <div>
      <PageHeader
        title={t('transport.periods.title')}
        subtitle={t('transport.periods.subtitle')}
        actions={
          <button type="button" className="btn-primary" onClick={openCreate}>
            <Plus className="h-4 w-4" aria-hidden="true" />
            {t('transport.periods.create')}
          </button>
        }
      />

      <DataTable<SubscriptionPeriod>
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
        rowActions={(row) => (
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
        )}
      />

      <Modal
        open={formOpen}
        onClose={() => setFormOpen(false)}
        title={editing ? t('transport.periods.edit') : t('transport.periods.create')}
        footer={
          <>
            <button type="button" className="btn-secondary" onClick={() => setFormOpen(false)} disabled={saving}>
              {t('common.cancel')}
            </button>
            <button type="submit" form="period-form" className="btn-primary" disabled={saving}>
              {saving ? t('common.saving') : t('common.save')}
            </button>
          </>
        }
      >
        <form id="period-form" className="grid gap-4" onSubmit={onSubmit} noValidate>
          <FormField label={t('common.name')} htmlFor="period-name" required error={errors.name ?? null}>
            <TextInput
              id="period-name"
              value={form.name}
              invalid={Boolean(errors.name)}
              onChange={(e) => set('name', e.target.value)}
            />
          </FormField>
          <div className="grid gap-4 sm:grid-cols-2">
            <FormField label={t('fields.startDate')} htmlFor="period-start" required error={errors.startDate ?? null}>
              <TextInput
                id="period-start"
                type="date"
                dir="ltr"
                value={form.startDate}
                invalid={Boolean(errors.startDate)}
                onChange={(e) => set('startDate', e.target.value)}
              />
            </FormField>
            <FormField label={t('fields.endDate')} htmlFor="period-end" required error={errors.endDate ?? null}>
              <TextInput
                id="period-end"
                type="date"
                dir="ltr"
                value={form.endDate}
                invalid={Boolean(errors.endDate)}
                onChange={(e) => set('endDate', e.target.value)}
              />
            </FormField>
          </div>
          <label htmlFor="period-active" className="flex items-center gap-2 text-sm text-gray-700">
            <Checkbox id="period-active" checked={form.active} onChange={(e) => set('active', e.target.checked)} />
            {t('common.active')}
          </label>
        </form>
      </Modal>

      <ConfirmDialog
        open={Boolean(deleting)}
        title={t('common.deleteConfirmTitle', { name: deleting?.name ?? '' })}
        message={t('common.deleteConfirmMessage')}
        danger
        loading={deleteLoading}
        confirmLabel={t('common.delete')}
        onConfirm={confirmDelete}
        onClose={() => setDeleting(null)}
      />
    </div>
  );
}
