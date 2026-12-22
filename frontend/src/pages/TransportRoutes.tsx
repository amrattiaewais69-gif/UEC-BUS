import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { ListOrdered, MapPin, Pencil, Plus, Trash2 } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage, getServerFieldErrors } from '../api/client';
import { usePagedList, useSimpleList } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { PageHeader } from '../components/PageHeader';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { Modal } from '../components/Modal';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { StopMapPicker } from '../components/StopMapPicker';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { StatusBadge } from '../components/StatusBadge';
import { Checkbox, FormField, Select, TextArea, TextInput } from '../components/FormField';
import { ROUTE_DIRECTIONS } from '../types';
import type { BusRoute, RouteStop } from '../types';

interface RouteFormState {
  routeCode: string;
  routeName: string;
  description: string;
  origin: string;
  destination: string;
  arrivalTime: string;
  durationMinutes: string;
  direction: string;
  active: boolean;
}

const emptyRouteForm: RouteFormState = {
  routeCode: '',
  routeName: '',
  description: '',
  origin: '',
  destination: '',
  arrivalTime: '',
  durationMinutes: '',
  direction: 'MORNING_TO_UNIVERSITY',
  active: true,
};

interface RouteFormModalProps {
  open: boolean;
  route: BusRoute | null;
  onClose: () => void;
  onSaved: () => void;
}

function RouteFormModal({ open, route, onClose, onSaved }: RouteFormModalProps) {
  const { t } = useTranslation();
  const toast = useToast();
  const [form, setForm] = useState<RouteFormState>(emptyRouteForm);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!open) return;
    setErrors({});
    setForm(
      route
        ? {
            routeCode: route.routeCode,
            routeName: route.routeName,
            description: route.description ?? '',
            origin: route.origin,
            destination: route.destination,
            arrivalTime: route.arrivalTime,
            durationMinutes: String(route.durationMinutes ?? ''),
            direction: route.direction,
            active: route.active,
          }
        : emptyRouteForm,
    );
  }, [open, route]);

  const set = (key: keyof RouteFormState, value: string | boolean) => {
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
    if (!form.routeCode.trim()) next.routeCode = t('transport.routes.codeRequired');
    if (!form.routeName.trim()) next.routeName = t('transport.routes.nameRequired');
    if (!form.origin.trim()) next.origin = t('transport.routes.originRequired');
    if (!form.destination.trim()) next.destination = t('transport.routes.destinationRequired');
    if (!form.arrivalTime) next.arrivalTime = t('transport.routes.timeRequired');
    const duration = Number(form.durationMinutes);
    if (!Number.isFinite(duration) || duration <= 0) next.durationMinutes = t('transport.routes.durationRequired');
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (!validate()) return;
    setSaving(true);
    const payload = {
      routeCode: form.routeCode.trim(),
      routeName: form.routeName.trim(),
      description: form.description.trim() || undefined,
      origin: form.origin.trim(),
      destination: form.destination.trim(),
      arrivalTime: form.arrivalTime,
      durationMinutes: Number(form.durationMinutes),
      direction: form.direction,
      active: form.active,
    };
    try {
      if (route) {
        await api.put(`/routes/${route.id}`, payload);
        toast.success(t('common.updated'));
      } else {
        await api.post('/routes', payload);
        toast.success(t('common.created'));
      }
      onSaved();
      onClose();
    } catch (error) {
      setErrors(getServerFieldErrors(error));
      toast.error(getErrorMessage(error));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={route ? t('transport.routes.edit') : t('transport.routes.create')}
      size="lg"
      footer={
        <>
          <button type="button" className="btn-secondary" onClick={onClose} disabled={saving}>
            {t('common.cancel')}
          </button>
          <button type="submit" form="route-form" className="btn-primary" disabled={saving}>
            {saving ? t('common.saving') : t('common.save')}
          </button>
        </>
      }
    >
      <form id="route-form" className="grid gap-4 sm:grid-cols-2" onSubmit={onSubmit} noValidate>
        <FormField label={t('fields.routeCode')} htmlFor="route-code" required error={errors.routeCode ?? null}>
          <TextInput
            id="route-code"
            value={form.routeCode}
            invalid={Boolean(errors.routeCode)}
            onChange={(e) => set('routeCode', e.target.value)}
          />
        </FormField>
        <FormField label={t('fields.routeName')} htmlFor="route-name" required error={errors.routeName ?? null}>
          <TextInput
            id="route-name"
            value={form.routeName}
            invalid={Boolean(errors.routeName)}
            onChange={(e) => set('routeName', e.target.value)}
          />
        </FormField>
        <FormField label={t('fields.origin')} htmlFor="route-origin" required error={errors.origin ?? null}>
          <TextInput
            id="route-origin"
            value={form.origin}
            invalid={Boolean(errors.origin)}
            onChange={(e) => set('origin', e.target.value)}
          />
        </FormField>
        <FormField label={t('fields.destination')} htmlFor="route-destination" required error={errors.destination ?? null}>
          <TextInput
            id="route-destination"
            value={form.destination}
            invalid={Boolean(errors.destination)}
            onChange={(e) => set('destination', e.target.value)}
          />
        </FormField>
        <FormField label={t('fields.arrivalTime')} htmlFor="route-time" required error={errors.arrivalTime ?? null}>
          <TextInput
            id="route-time"
            type="time"
            dir="ltr"
            value={form.arrivalTime}
            invalid={Boolean(errors.arrivalTime)}
            onChange={(e) => set('arrivalTime', e.target.value)}
          />
        </FormField>
        <FormField
          label={t('fields.durationMinutes')}
          htmlFor="route-duration"
          required
          error={errors.durationMinutes ?? null}
        >
          <TextInput
            id="route-duration"
            type="number"
            min={1}
            dir="ltr"
            value={form.durationMinutes}
            invalid={Boolean(errors.durationMinutes)}
            onChange={(e) => set('durationMinutes', e.target.value)}
          />
        </FormField>
        <FormField label={t('fields.direction')} htmlFor="route-direction" required>
          <Select id="route-direction" value={form.direction} onChange={(e) => set('direction', e.target.value)}>
            {ROUTE_DIRECTIONS.map((direction) => (
              <option key={direction} value={direction}>
                {t(`status.${direction}`)}
              </option>
            ))}
          </Select>
        </FormField>
        <FormField label={t('fields.description')} htmlFor="route-description" className="sm:col-span-2">
          <TextArea
            id="route-description"
            value={form.description}
            onChange={(e) => set('description', e.target.value)}
          />
        </FormField>
        <label htmlFor="route-active" className="flex items-center gap-2 text-sm text-gray-700 sm:col-span-2">
          <Checkbox id="route-active" checked={form.active} onChange={(e) => set('active', e.target.checked)} />
          {t('common.active')}
        </label>
      </form>
    </Modal>
  );
}

interface StopFormState {
  stopName: string;
  address: string;
  latitude: string;
  longitude: string;
  sequence: string;
  expectedPickupTime: string;
  active: boolean;
}

const emptyStopForm: StopFormState = {
  stopName: '',
  address: '',
  latitude: '',
  longitude: '',
  sequence: '',
  expectedPickupTime: '',
  active: true,
};

interface StopsEditorModalProps {
  route: BusRoute | null;
  onClose: () => void;
}

function StopsEditorModal({ route, onClose }: StopsEditorModalProps) {
  const { t } = useTranslation();
  const toast = useToast();
  const path = route ? `/routes/${route.id}/stops` : null;
  const { items: stops, loading, reload } = useSimpleList<RouteStop>(path);

  const [editing, setEditing] = useState<RouteStop | null>(null);
  const [form, setForm] = useState<StopFormState>(emptyStopForm);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!route) return;
    setEditing(null);
    setForm(emptyStopForm);
    setErrors({});
  }, [route]);

  if (!route) return null;

  const startEdit = (stop: RouteStop) => {
    setEditing(stop);
    setForm({
      stopName: stop.stopName,
      address: stop.address ?? '',
      latitude: String(stop.latitude ?? ''),
      longitude: String(stop.longitude ?? ''),
      sequence: String(stop.sequence ?? ''),
      expectedPickupTime: stop.expectedPickupTime ?? '',
      active: stop.active,
    });
    setErrors({});
  };

  const resetForm = () => {
    setEditing(null);
    setForm(emptyStopForm);
    setErrors({});
  };

  const set = (key: keyof StopFormState, value: string | boolean) => {
    setForm((prev) => ({ ...prev, [key]: value }));
    setErrors((prev) => {
      if (!prev[key]) return prev;
      const next = { ...prev };
      delete next[key];
      return next;
    });
  };

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const nextErrors: Record<string, string> = {};
    if (!form.stopName.trim()) nextErrors.stopName = t('transport.routes.stopNameRequired');
    if (!form.sequence || Number(form.sequence) < 0) nextErrors.sequence = t('transport.routes.sequenceRequired');
    if (form.latitude === '' || form.longitude === '' || Number.isNaN(Number(form.latitude)) || Number.isNaN(Number(form.longitude))) {
      nextErrors.latitude = t('transport.routes.coordsRequired');
    }
    setErrors(nextErrors);
    if (Object.keys(nextErrors).length > 0) return;

    const payload = {
      stopName: form.stopName.trim(),
      address: form.address.trim() || undefined,
      latitude: Number(form.latitude),
      longitude: Number(form.longitude),
      sequence: Number(form.sequence),
      expectedPickupTime: form.expectedPickupTime || '00:00',
      active: form.active,
    };
    setSaving(true);
    try {
      if (editing) {
        await api.put(`/routes/${route.id}/stops/${editing.id}`, payload);
      } else {
        await api.post(`/routes/${route.id}/stops`, payload);
      }
      toast.success(t('transport.routes.stopSaved'));
      resetForm();
      reload();
    } catch (error) {
      setErrors(getServerFieldErrors(error));
      toast.error(getErrorMessage(error));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open
      onClose={onClose}
      title={`${t('transport.routes.stopsTitle')} — ${route.routeCode}`}
      size="xl"
      footer={
        <button type="button" className="btn-secondary" onClick={onClose}>
          {t('common.close')}
        </button>
      }
    >
      <div className="grid gap-6 lg:grid-cols-2">
        <div>
          <div className="mb-3 flex items-center justify-between gap-2">
            <h3 className="text-sm font-semibold text-gray-700">{t('transport.routes.stops')}</h3>
            <button type="button" className="btn-secondary px-3 py-1.5" onClick={resetForm}>
              <Plus className="h-4 w-4" aria-hidden="true" />
              {t('transport.routes.addStop')}
            </button>
          </div>

          {loading ? (
            <LoadingSpinner label={t('common.loading')} />
          ) : stops.length === 0 ? (
            <EmptyState
              icon={<MapPin className="h-6 w-6" aria-hidden="true" />}
              title={t('common.noDataTitle')}
              description={t('common.noDataDescription')}
            />
          ) : (
            <ul className="max-h-[320px] divide-y divide-gray-50 overflow-y-auto rounded-lg border border-gray-100">
              {[...stops]
                .sort((a, b) => a.sequence - b.sequence)
                .map((stop) => (
                  <li key={stop.id} className="flex items-center justify-between gap-3 px-3 py-2.5 text-sm">
                    <div className="min-w-0">
                      <p className="truncate font-medium text-gray-800">
                        <span className="me-1 text-xs text-gray-400">#{stop.sequence}</span>
                        {stop.stopName}
                      </p>
                      <p className="truncate text-xs text-gray-400" dir="ltr">
                        {stop.expectedPickupTime} · {stop.latitude}, {stop.longitude}
                      </p>
                    </div>
                    <div className="flex items-center gap-2">
                      <StatusBadge value={stop.active ? 'ACTIVE' : 'INACTIVE'} />
                      <button
                        type="button"
                        className="rounded-lg p-1.5 text-gray-400 hover:bg-gray-100 hover:text-primary-700"
                        onClick={() => startEdit(stop)}
                        aria-label={t('common.edit')}
                      >
                        <Pencil className="h-4 w-4" aria-hidden="true" />
                      </button>
                    </div>
                  </li>
                ))}
            </ul>
          )}
        </div>

        <form className="flex flex-col gap-3" onSubmit={onSubmit} noValidate>
          <h3 className="text-sm font-semibold text-gray-700">
            {editing ? t('transport.routes.editStop') : t('transport.routes.addStop')}
          </h3>
          <FormField label={t('fields.stopName')} htmlFor="stop-name" required error={errors.stopName ?? null}>
            <TextInput
              id="stop-name"
              value={form.stopName}
              invalid={Boolean(errors.stopName)}
              onChange={(e) => set('stopName', e.target.value)}
            />
          </FormField>
          <FormField label={t('fields.address')} htmlFor="stop-address">
            <TextInput id="stop-address" value={form.address} onChange={(e) => set('address', e.target.value)} />
          </FormField>
          <div className="grid grid-cols-2 gap-3">
            <FormField label={t('fields.latitude')} htmlFor="stop-lat" required error={errors.latitude ?? null}>
              <TextInput
                id="stop-lat"
                dir="ltr"
                value={form.latitude}
                invalid={Boolean(errors.latitude)}
                onChange={(e) => set('latitude', e.target.value)}
              />
            </FormField>
            <FormField label={t('fields.longitude')} htmlFor="stop-lng" required error={errors.longitude ?? null}>
              <TextInput
                id="stop-lng"
                dir="ltr"
                value={form.longitude}
                invalid={Boolean(errors.longitude)}
                onChange={(e) => set('longitude', e.target.value)}
              />
            </FormField>
          </div>
          <div className="grid grid-cols-2 gap-3">
            <FormField label={t('fields.sequence')} htmlFor="stop-seq" required error={errors.sequence ?? null}>
              <TextInput
                id="stop-seq"
                type="number"
                min={0}
                dir="ltr"
                value={form.sequence}
                invalid={Boolean(errors.sequence)}
                onChange={(e) => set('sequence', e.target.value)}
              />
            </FormField>
            <FormField label={t('fields.expectedPickupTime')} htmlFor="stop-time">
              <TextInput
                id="stop-time"
                type="time"
                dir="ltr"
                value={form.expectedPickupTime}
                onChange={(e) => set('expectedPickupTime', e.target.value)}
              />
            </FormField>
          </div>
          <StopMapPicker
            key={route.id}
            latitude={form.latitude}
            longitude={form.longitude}
            stops={stops}
            onPick={(lat, lng) => {
              set('latitude', String(lat));
              set('longitude', String(lng));
            }}
          />
          <label htmlFor="stop-active" className="flex items-center gap-2 text-sm text-gray-700">
            <Checkbox id="stop-active" checked={form.active} onChange={(e) => set('active', e.target.checked)} />
            {t('common.active')}
          </label>
          <div className="flex justify-end gap-2">
            {editing ? (
              <button type="button" className="btn-secondary" onClick={resetForm}>
                {t('common.cancel')}
              </button>
            ) : null}
            <button type="submit" className="btn-primary" disabled={saving}>
              {saving ? t('common.saving') : t('common.save')}
            </button>
          </div>
        </form>
      </div>
    </Modal>
  );
}

export default function TransportRoutesPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [sort, setSort] = useState('routeCode,asc');
  const [q, setQ] = useState('');
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<BusRoute>('/routes', {
    page,
    size,
    sort,
    q,
  });

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<BusRoute | null>(null);
  const [stopsRoute, setStopsRoute] = useState<BusRoute | null>(null);
  const [deleting, setDeleting] = useState<BusRoute | null>(null);
  const [deleteLoading, setDeleteLoading] = useState(false);

  const openCreate = () => {
    setEditing(null);
    setFormOpen(true);
  };

  const openEdit = (route: BusRoute) => {
    setEditing(route);
    setFormOpen(true);
  };

  const confirmDelete = async () => {
    if (!deleting) return;
    setDeleteLoading(true);
    try {
      await api.delete(`/routes/${deleting.id}`);
      toast.success(t('common.deleted'));
      setDeleting(null);
      reload();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setDeleteLoading(false);
    }
  };

  const columns: Column<BusRoute>[] = [
    { key: 'routeCode', header: t('fields.routeCode'), sortKey: 'routeCode', render: (row) => <span dir="ltr">{row.routeCode}</span> },
    { key: 'routeName', header: t('fields.routeName'), sortKey: 'routeName', render: (row) => <span className="font-medium text-gray-800">{row.routeName}</span> },
    {
      key: 'path',
      header: `${t('fields.origin')} → ${t('fields.destination')}`,
      render: (row) => (
        <span>
          {row.origin} <span className="text-gray-400">→</span> {row.destination}
        </span>
      ),
    },
    { key: 'arrivalTime', header: t('fields.arrivalTime'), sortKey: 'arrivalTime', render: (row) => <span dir="ltr">{row.arrivalTime}</span> },
    { key: 'durationMinutes', header: t('fields.durationMinutes'), align: 'end', render: (row) => <span dir="ltr">{row.durationMinutes}</span> },
    { key: 'direction', header: t('fields.direction'), render: (row) => <StatusBadge value={row.direction} /> },
    { key: 'active', header: t('common.status'), render: (row) => <StatusBadge value={row.active ? 'ACTIVE' : 'INACTIVE'} /> },
  ];

  return (
    <div>
      <PageHeader
        title={t('transport.routes.title')}
        subtitle={t('transport.routes.subtitle')}
        actions={
          <button type="button" className="btn-primary" onClick={openCreate}>
            <Plus className="h-4 w-4" aria-hidden="true" />
            {t('transport.routes.create')}
          </button>
        }
      />

      <DataTable<BusRoute>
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
        emptyTitle={t('common.noDataTitle')}
        rowActions={(row) => (
          <>
            <button
              type="button"
              className="rounded-lg p-1.5 text-gray-400 hover:bg-primary-50 hover:text-primary-800"
              onClick={() => setStopsRoute(row)}
              aria-label={t('transport.routes.stops')}
              title={t('transport.routes.stops')}
            >
              <ListOrdered className="h-4 w-4" aria-hidden="true" />
            </button>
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

      <RouteFormModal
        open={formOpen}
        route={editing}
        onClose={() => setFormOpen(false)}
        onSaved={reload}
      />

      <StopsEditorModal route={stopsRoute} onClose={() => setStopsRoute(null)} />

      <ConfirmDialog
        open={Boolean(deleting)}
        title={t('common.deleteConfirmTitle', { name: deleting?.routeName ?? '' })}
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
