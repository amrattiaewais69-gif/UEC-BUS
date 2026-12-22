import { useState } from 'react';
import type { FormEvent } from 'react';
import { Pencil, Plus, Trash2 } from 'lucide-react';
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
import type { Driver } from '../types';

interface DriverFormState {
  driverNumber: string;
  fullName: string;
  licenseNumber: string;
  mobile: string;
  email: string;
  active: boolean;
}

const emptyForm: DriverFormState = {
  driverNumber: '',
  fullName: '',
  licenseNumber: '',
  mobile: '',
  email: '',
  active: true,
};

export default function TransportDriversPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [sort, setSort] = useState('driverNumber,asc');
  const [q, setQ] = useState('');
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<Driver>('/drivers', {
    page,
    size,
    sort,
    q,
  });

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Driver | null>(null);
  const [form, setForm] = useState<DriverFormState>(emptyForm);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);
  const [deleting, setDeleting] = useState<Driver | null>(null);
  const [deleteLoading, setDeleteLoading] = useState(false);

  const set = (key: keyof DriverFormState, value: string | boolean) => {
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

  const openEdit = (driver: Driver) => {
    setEditing(driver);
    setForm({
      driverNumber: driver.driverNumber,
      fullName: driver.fullName,
      licenseNumber: driver.licenseNumber,
      mobile: driver.mobile ?? '',
      email: driver.email ?? '',
      active: driver.active,
    });
    setErrors({});
    setFormOpen(true);
  };

  const validate = (): boolean => {
    const next: Record<string, string> = {};
    if (!form.driverNumber.trim()) next.driverNumber = t('transport.drivers.numberRequired');
    if (!form.licenseNumber.trim()) next.licenseNumber = t('transport.drivers.licenseRequired');
    if (!form.fullName.trim()) next.fullName = t('common.required');
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (!validate()) return;
    setSaving(true);
    const payload = {
      driverNumber: form.driverNumber.trim(),
      fullName: form.fullName.trim(),
      licenseNumber: form.licenseNumber.trim(),
      mobile: form.mobile.trim(),
      email: form.email.trim(),
      active: form.active,
    };
    try {
      if (editing) {
        await api.put(`/drivers/${editing.id}`, payload);
        toast.success(t('common.updated'));
      } else {
        await api.post('/drivers', payload);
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
      await api.delete(`/drivers/${deleting.id}`);
      toast.success(t('common.deleted'));
      setDeleting(null);
      reload();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setDeleteLoading(false);
    }
  };

  const columns: Column<Driver>[] = [
    {
      key: 'driverNumber',
      header: t('fields.driverNumber'),
      sortKey: 'driverNumber',
      render: (row) => <span dir="ltr">{row.driverNumber}</span>,
    },
    { key: 'fullName', header: t('fields.fullName'), sortKey: 'fullName', render: (row) => <span className="font-medium text-gray-800">{row.fullName}</span> },
    { key: 'licenseNumber', header: t('fields.licenseNumber'), render: (row) => <span dir="ltr">{row.licenseNumber}</span> },
    { key: 'mobile', header: t('fields.mobile'), render: (row) => <span dir="ltr">{row.mobile || '—'}</span> },
    { key: 'email', header: t('fields.email'), render: (row) => <span dir="ltr">{row.email || '—'}</span> },
    { key: 'active', header: t('common.status'), render: (row) => <StatusBadge value={row.active ? 'ACTIVE' : 'INACTIVE'} /> },
  ];

  return (
    <div>
      <PageHeader
        title={t('transport.drivers.title')}
        subtitle={t('transport.drivers.subtitle')}
        actions={
          <button type="button" className="btn-primary" onClick={openCreate}>
            <Plus className="h-4 w-4" aria-hidden="true" />
            {t('transport.drivers.create')}
          </button>
        }
      />

      <DataTable<Driver>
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
        title={editing ? t('transport.drivers.edit') : t('transport.drivers.create')}
        footer={
          <>
            <button type="button" className="btn-secondary" onClick={() => setFormOpen(false)} disabled={saving}>
              {t('common.cancel')}
            </button>
            <button type="submit" form="driver-form" className="btn-primary" disabled={saving}>
              {saving ? t('common.saving') : t('common.save')}
            </button>
          </>
        }
      >
        <form id="driver-form" className="grid gap-4" onSubmit={onSubmit} noValidate>
          <FormField label={t('fields.driverNumber')} htmlFor="driver-number" required error={errors.driverNumber ?? null}>
            <TextInput
              id="driver-number"
              dir="ltr"
              value={form.driverNumber}
              invalid={Boolean(errors.driverNumber)}
              onChange={(e) => set('driverNumber', e.target.value)}
            />
          </FormField>
          <FormField label={t('fields.fullName')} htmlFor="driver-name" required error={errors.fullName ?? null}>
            <TextInput
              id="driver-name"
              value={form.fullName}
              invalid={Boolean(errors.fullName)}
              onChange={(e) => set('fullName', e.target.value)}
            />
          </FormField>
          <FormField label={t('fields.licenseNumber')} htmlFor="driver-license" required error={errors.licenseNumber ?? null}>
            <TextInput
              id="driver-license"
              dir="ltr"
              value={form.licenseNumber}
              invalid={Boolean(errors.licenseNumber)}
              onChange={(e) => set('licenseNumber', e.target.value)}
            />
          </FormField>
          <div className="grid gap-4 sm:grid-cols-2">
            <FormField label={t('fields.mobile')} htmlFor="driver-mobile">
              <TextInput id="driver-mobile" type="tel" dir="ltr" value={form.mobile} onChange={(e) => set('mobile', e.target.value)} />
            </FormField>
            <FormField label={t('fields.email')} htmlFor="driver-email">
              <TextInput id="driver-email" type="email" dir="ltr" value={form.email} onChange={(e) => set('email', e.target.value)} />
            </FormField>
          </div>
          <label htmlFor="driver-active" className="flex items-center gap-2 text-sm text-gray-700">
            <Checkbox id="driver-active" checked={form.active} onChange={(e) => set('active', e.target.checked)} />
            {t('common.active')}
          </label>
        </form>
      </Modal>

      <ConfirmDialog
        open={Boolean(deleting)}
        title={t('common.deleteConfirmTitle', { name: deleting?.fullName ?? '' })}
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
