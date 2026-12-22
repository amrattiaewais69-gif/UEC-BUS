import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { Bus as BusIcon, Pencil, Plus, Trash2 } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage, getServerFieldErrors } from '../api/client';
import { usePagedList, useSimpleList } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { PageHeader } from '../components/PageHeader';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { Modal } from '../components/Modal';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { StatusBadge } from '../components/StatusBadge';
import { Checkbox, FormField, Select, TextInput } from '../components/FormField';
import { BUS_STATUSES } from '../types';
import type { Bus, Driver } from '../types';

interface BusFormState {
  busNumber: string;
  plateNumber: string;
  capacity: string;
  status: string;
  driverId: string;
  backupDriverId: string;
  gpsDeviceId: string;
  active: boolean;
}

const emptyBusForm: BusFormState = {
  busNumber: '',
  plateNumber: '',
  capacity: '',
  status: 'AVAILABLE',
  driverId: '',
  backupDriverId: '',
  gpsDeviceId: '',
  active: true,
};

export default function TransportBusesPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [sort, setSort] = useState('busNumber,asc');
  const [q, setQ] = useState('');
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<Bus>('/buses', {
    page,
    size,
    sort,
    q,
  });

  const drivers = useSimpleList<Driver>('/drivers?page=0&size=500');

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Bus | null>(null);
  const [form, setForm] = useState<BusFormState>(emptyBusForm);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);
  const [deleting, setDeleting] = useState<Bus | null>(null);
  const [deleteLoading, setDeleteLoading] = useState(false);

  const openCreate = () => {
    setEditing(null);
    setForm(emptyBusForm);
    setErrors({});
    setFormOpen(true);
  };

  const openEdit = (bus: Bus) => {
    setEditing(bus);
    setForm({
      busNumber: bus.busNumber,
      plateNumber: bus.plateNumber,
      capacity: String(bus.capacity ?? ''),
      status: bus.status,
      driverId: bus.driverId ?? '',
      backupDriverId: bus.backupDriverId ?? '',
      gpsDeviceId: bus.gpsDeviceId ?? '',
      active: bus.active,
    });
    setErrors({});
    setFormOpen(true);
  };

  useEffect(() => {
    if (!formOpen) setErrors({});
  }, [formOpen]);

  const set = (key: keyof BusFormState, value: string | boolean) => {
    setForm((prev) => ({ ...prev, [key]: value }));
    setErrors((prev) => {
      if (!prev[key]) return prev;
      const next = { ...prev };
      delete next[key];
      return next;
    });
  };

  const validate = (): boolean => {
    const next: Record<string, string> = {};
    if (!form.busNumber.trim()) next.busNumber = t('transport.buses.numberRequired');
    if (!form.plateNumber.trim()) next.plateNumber = t('transport.buses.plateRequired');
    const capacity = Number(form.capacity);
    if (!Number.isFinite(capacity) || capacity <= 0) next.capacity = t('transport.buses.capacityRequired');
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (!validate()) return;
    setSaving(true);
    const payload = {
      busNumber: form.busNumber.trim(),
      plateNumber: form.plateNumber.trim(),
      capacity: Number(form.capacity),
      status: form.status,
      driverId: form.driverId || undefined,
      backupDriverId: form.backupDriverId || undefined,
      gpsDeviceId: form.gpsDeviceId.trim() || undefined,
      active: form.active,
    };
    try {
      if (editing) {
        await api.put(`/buses/${editing.id}`, payload);
        toast.success(t('common.updated'));
      } else {
        await api.post('/buses', payload);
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
      await api.delete(`/buses/${deleting.id}`);
      toast.success(t('common.deleted'));
      setDeleting(null);
      reload();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setDeleteLoading(false);
    }
  };

  const driverName = (id?: string) =>
    id ? (drivers.items.find((driver) => driver.id === id)?.fullName ?? id) : '—';

  const columns: Column<Bus>[] = [
    {
      key: 'busNumber',
      header: t('fields.busNumber'),
      sortKey: 'busNumber',
      render: (row) => (
        <span className="inline-flex items-center gap-2 font-medium text-gray-800">
          <BusIcon className="h-4 w-4 text-primary-600" aria-hidden="true" />
          <span dir="ltr">{row.busNumber}</span>
        </span>
      ),
    },
    { key: 'plateNumber', header: t('fields.plateNumber'), sortKey: 'plateNumber', render: (row) => <span dir="ltr">{row.plateNumber}</span> },
    { key: 'capacity', header: t('fields.capacity'), sortKey: 'capacity', align: 'end', render: (row) => <span dir="ltr">{row.capacity}</span> },
    { key: 'status', header: t('common.status'), sortKey: 'status', render: (row) => <StatusBadge value={row.status} /> },
    { key: 'driver', header: t('fields.driver'), render: (row) => driverName(row.driverId) },
    { key: 'backupDriver', header: t('fields.backupDriver'), render: (row) => driverName(row.backupDriverId) },
    { key: 'active', header: t('common.enabled'), render: (row) => <StatusBadge value={row.active ? 'ACTIVE' : 'INACTIVE'} /> },
  ];

  return (
    <div>
      <PageHeader
        title={t('transport.buses.title')}
        subtitle={t('transport.buses.subtitle')}
        actions={
          <button type="button" className="btn-primary" onClick={openCreate}>
            <Plus className="h-4 w-4" aria-hidden="true" />
            {t('transport.buses.create')}
          </button>
        }
      />

      <DataTable<Bus>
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
        title={editing ? t('transport.buses.edit') : t('transport.buses.create')}
        size="lg"
        footer={
          <>
            <button type="button" className="btn-secondary" onClick={() => setFormOpen(false)} disabled={saving}>
              {t('common.cancel')}
            </button>
            <button type="submit" form="bus-form" className="btn-primary" disabled={saving}>
              {saving ? t('common.saving') : t('common.save')}
            </button>
          </>
        }
      >
        <form id="bus-form" className="grid gap-4 sm:grid-cols-2" onSubmit={onSubmit} noValidate>
          <FormField label={t('fields.busNumber')} htmlFor="bus-number" required error={errors.busNumber ?? null}>
            <TextInput
              id="bus-number"
              dir="ltr"
              value={form.busNumber}
              invalid={Boolean(errors.busNumber)}
              onChange={(e) => set('busNumber', e.target.value)}
            />
          </FormField>
          <FormField label={t('fields.plateNumber')} htmlFor="bus-plate" required error={errors.plateNumber ?? null}>
            <TextInput
              id="bus-plate"
              dir="ltr"
              value={form.plateNumber}
              invalid={Boolean(errors.plateNumber)}
              onChange={(e) => set('plateNumber', e.target.value)}
            />
          </FormField>
          <FormField label={t('fields.capacity')} htmlFor="bus-capacity" required error={errors.capacity ?? null}>
            <TextInput
              id="bus-capacity"
              type="number"
              min={1}
              dir="ltr"
              value={form.capacity}
              invalid={Boolean(errors.capacity)}
              onChange={(e) => set('capacity', e.target.value)}
            />
          </FormField>
          <FormField label={t('common.status')} htmlFor="bus-status" required>
            <Select id="bus-status" value={form.status} onChange={(e) => set('status', e.target.value)}>
              {BUS_STATUSES.map((status) => (
                <option key={status} value={status}>
                  {t(`status.${status}`)}
                </option>
              ))}
            </Select>
          </FormField>
          <FormField label={t('fields.driver')} htmlFor="bus-driver">
            <Select id="bus-driver" value={form.driverId} onChange={(e) => set('driverId', e.target.value)}>
              <option value="">{t('common.selectOption')}</option>
              {drivers.items.map((driver) => (
                <option key={driver.id} value={driver.id}>
                  {driver.fullName}
                </option>
              ))}
            </Select>
          </FormField>
          <FormField label={t('fields.backupDriver')} htmlFor="bus-backup">
            <Select id="bus-backup" value={form.backupDriverId} onChange={(e) => set('backupDriverId', e.target.value)}>
              <option value="">{t('common.selectOption')}</option>
              {drivers.items.map((driver) => (
                <option key={driver.id} value={driver.id}>
                  {driver.fullName}
                </option>
              ))}
            </Select>
          </FormField>
          <FormField label={t('fields.gpsDevice')} htmlFor="bus-gps">
            <TextInput id="bus-gps" dir="ltr" value={form.gpsDeviceId} onChange={(e) => set('gpsDeviceId', e.target.value)} />
          </FormField>
          <label htmlFor="bus-active" className="flex items-center gap-2 self-end pb-2 text-sm text-gray-700">
            <Checkbox id="bus-active" checked={form.active} onChange={(e) => set('active', e.target.checked)} />
            {t('common.active')}
          </label>
        </form>
      </Modal>

      <ConfirmDialog
        open={Boolean(deleting)}
        title={t('common.deleteConfirmTitle', { name: deleting?.busNumber ?? '' })}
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
