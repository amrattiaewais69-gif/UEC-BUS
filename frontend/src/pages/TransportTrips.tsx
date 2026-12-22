import { useState } from 'react';
import type { FormEvent } from 'react';
import { CalendarDays, ClipboardList, Plus, RefreshCw } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage, getServerFieldErrors } from '../api/client';
import { usePagedList, useSimpleList } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { useAuth } from '../contexts/AuthContext';
import { PageHeader } from '../components/PageHeader';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { Modal } from '../components/Modal';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { StatusBadge } from '../components/StatusBadge';
import { FormField, Select, TextArea, TextInput } from '../components/FormField';
import type {
  BoardingRow,
  Bus,
  BusRoute,
  Driver,
  Trip,
  TripDirection,
  TripStatus,
} from '../types';
import { TRIP_DIRECTIONS, TRIP_STATUSES } from '../types';

function todayIso(): string {
  return new Date().toISOString().slice(0, 10);
}

function timeOf(iso: string): string {
  const d = new Date(iso);
  return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
}

const NEXT_ACTION: Record<TripStatus, string | null> = {
  SCHEDULED: 'start',
  BOARDING: 'depart',
  IN_PROGRESS: 'arrive',
  ARRIVED: 'complete',
  COMPLETED: null,
  CANCELLED: null,
};

const CANCEL_REASONS = [
  'LOW_DEMAND',
  'VEHICLE_ISSUE',
  'DRIVER_UNAVAILABLE',
  'WEATHER',
  'OPERATOR_CANCELLED',
  'OTHER',
];

// ------------------------------------------------------------ schedule modal
interface ScheduleModalProps {
  open: boolean;
  routes: BusRoute[];
  buses: Bus[];
  drivers: Driver[];
  onClose: () => void;
  onSaved: () => void;
}

function ScheduleModal({ open, routes, buses, drivers, onClose, onSaved }: ScheduleModalProps) {
  const { t } = useTranslation();
  const toast = useToast();
  const [routeId, setRouteId] = useState('');
  const [busId, setBusId] = useState('');
  const [driverId, setDriverId] = useState('');
  const [tripDate, setTripDate] = useState(todayIso());
  const [direction, setDirection] = useState<TripDirection>('MORNING_TO_UNIVERSITY');
  const [time, setTime] = useState('07:00');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);

  if (!open) return null;

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const next: Record<string, string> = {};
    if (!routeId) next.routeId = t('common.required');
    if (!busId) next.busId = t('common.required');
    if (!tripDate) next.tripDate = t('common.required');
    if (!time) next.time = t('common.required');
    setErrors(next);
    if (Object.keys(next).length > 0) return;
    setSaving(true);
    try {
      await api.post('/trips', {
        routeId,
        busId,
        driverId: driverId || undefined,
        tripDate,
        direction,
        scheduledStart: new Date(`${tripDate}T${time}:00`).toISOString(),
      });
      toast.success(t('common.created'));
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
      title={t('trips.schedule')}
      footer={
        <>
          <button type="button" className="btn-secondary" onClick={onClose} disabled={saving}>
            {t('common.cancel')}
          </button>
          <button type="submit" form="trip-form" className="btn-primary" disabled={saving}>
            {saving ? t('common.saving') : t('common.save')}
          </button>
        </>
      }
    >
      <form id="trip-form" className="grid gap-4 sm:grid-cols-2" onSubmit={onSubmit} noValidate>
        <FormField label={t('fields.route')} htmlFor="trip-route" required error={errors.routeId ?? null}>
          <Select id="trip-route" value={routeId} onChange={(e) => setRouteId(e.target.value)}>
            <option value="">{t('common.selectOption')}</option>
            {routes.map((r) => (
              <option key={r.id} value={r.id}>
                {r.routeCode} · {r.routeName}
              </option>
            ))}
          </Select>
        </FormField>
        <FormField label={t('fields.bus')} htmlFor="trip-bus" required error={errors.busId ?? null}>
          <Select id="trip-bus" value={busId} onChange={(e) => setBusId(e.target.value)}>
            <option value="">{t('common.selectOption')}</option>
            {buses.map((b) => (
              <option key={b.id} value={b.id}>
                {b.busNumber} ({b.capacity})
              </option>
            ))}
          </Select>
        </FormField>
        <FormField label={t('fields.driver')} htmlFor="trip-driver">
          <Select id="trip-driver" value={driverId} onChange={(e) => setDriverId(e.target.value)}>
            <option value="">{t('common.selectOption')}</option>
            {drivers.map((d) => (
              <option key={d.id} value={d.id}>
                {d.driverNumber} · {d.fullName}
              </option>
            ))}
          </Select>
        </FormField>
        <FormField label={t('fields.date')} htmlFor="trip-date" required error={errors.tripDate ?? null}>
          <TextInput
            id="trip-date"
            type="date"
            dir="ltr"
            value={tripDate}
            invalid={Boolean(errors.tripDate)}
            onChange={(e) => setTripDate(e.target.value)}
          />
        </FormField>
        <FormField label={t('fields.direction')} htmlFor="trip-direction" required>
          <Select
            id="trip-direction"
            value={direction}
            onChange={(e) => setDirection(e.target.value as TripDirection)}
          >
            {TRIP_DIRECTIONS.map((d) => (
              <option key={d} value={d}>
                {t(`status.${d}`)}
              </option>
            ))}
          </Select>
        </FormField>
        <FormField label={t('fields.time')} htmlFor="trip-time" required error={errors.time ?? null}>
          <TextInput
            id="trip-time"
            type="time"
            dir="ltr"
            value={time}
            invalid={Boolean(errors.time)}
            onChange={(e) => setTime(e.target.value)}
          />
        </FormField>
      </form>
    </Modal>
  );
}

// -------------------------------------------------------------- cancel modal
function CancelModal({ trip, buses, drivers, onClose, onSaved }: {
  trip: Trip | null;
  buses: Bus[];
  drivers: Driver[];
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const toast = useToast();
  const [mode, setMode] = useState<'cancel' | 'reassign'>('cancel');
  const [reason, setReason] = useState(CANCEL_REASONS[0]);
  const [note, setNote] = useState('');
  const [busId, setBusId] = useState('');
  const [driverId, setDriverId] = useState('');
  const [saving, setSaving] = useState(false);

  if (!trip) return null;

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setSaving(true);
    try {
      if (mode === 'cancel') {
        await api.post(`/trips/${trip.id}/cancel`, { reason, note: note || undefined });
      } else {
        await api.post(`/trips/${trip.id}/reassign`, {
          busId: busId || undefined,
          driverId: driverId || undefined,
        });
      }
      toast.success(t('common.saved'));
      onSaved();
      onClose();
    } catch (error) {
      toast.error(getErrorMessage(error));
    } finally {
      setSaving(false);
    }
  };

  const canReassign = trip.status === 'SCHEDULED';

  return (
    <Modal
      open
      onClose={onClose}
      title={mode === 'cancel' ? t('trips.cancelTitle') : t('trips.reassignTitle')}
      footer={
        <>
          <button type="button" className="btn-secondary" onClick={onClose} disabled={saving}>
            {t('common.cancel')}
          </button>
          <button type="submit" form="trip-cancel-form" className="btn-primary" disabled={saving}>
            {saving ? t('common.saving') : t('common.confirm')}
          </button>
        </>
      }
    >
      <form id="trip-cancel-form" className="flex flex-col gap-3" onSubmit={onSubmit} noValidate>
        {canReassign ? (
          <FormField label={t('trips.operation')} htmlFor="trip-op">
            <Select id="trip-op" value={mode} onChange={(e) => setMode(e.target.value as 'cancel' | 'reassign')}>
              <option value="cancel">{t('trips.cancelTitle')}</option>
              <option value="reassign">{t('trips.reassignTitle')}</option>
            </Select>
          </FormField>
        ) : null}
        {mode === 'cancel' ? (
          <>
            <FormField label={t('common.reason')} htmlFor="trip-reason" required>
              <Select id="trip-reason" value={reason} onChange={(e) => setReason(e.target.value)}>
                {CANCEL_REASONS.map((r) => (
                  <option key={r} value={r}>
                    {t(`trips.cancelReasons.${r}`, r)}
                  </option>
                ))}
              </Select>
            </FormField>
            <FormField label={t('common.notes')} htmlFor="trip-note">
              <TextArea id="trip-note" value={note} onChange={(e) => setNote(e.target.value)} />
            </FormField>
          </>
        ) : (
          <>
            <FormField label={t('fields.bus')} htmlFor="trip-re-bus">
              <Select id="trip-re-bus" value={busId} onChange={(e) => setBusId(e.target.value)}>
                <option value="">{t('common.selectOption')}</option>
                {buses.map((b) => (
                  <option key={b.id} value={b.id}>
                    {b.busNumber} ({b.capacity})
                  </option>
                ))}
              </Select>
            </FormField>
            <FormField label={t('fields.driver')} htmlFor="trip-re-driver">
              <Select
                id="trip-re-driver"
                value={driverId}
                onChange={(e) => setDriverId(e.target.value)}
              >
                <option value="">{t('common.selectOption')}</option>
                {drivers.map((d) => (
                  <option key={d.id} value={d.id}>
                    {d.driverNumber} · {d.fullName}
                  </option>
                ))}
              </Select>
            </FormField>
          </>
        )}
      </form>
    </Modal>
  );
}

// --------------------------------------------------------------- boarding log
function BoardingLogModal({ trip, onClose }: { trip: Trip | null; onClose: () => void }) {
  const { t } = useTranslation();
  const { items, loading } = useSimpleList<BoardingRow>(trip ? `/boarding/trips/${trip.id}` : null);
  if (!trip) return null;
  const approved = items.filter((r) => r.result === 'APPROVED').length;
  return (
    <Modal
      open
      onClose={onClose}
      title={`${t('trips.boardingLog')} — ${trip.routeCode} · ${timeOf(trip.scheduledStart)}`}
      size="lg"
      footer={
        <button type="button" className="btn-secondary" onClick={onClose}>
          {t('common.close')}
        </button>
      }
    >
      <p className="mb-3 text-sm text-gray-600">
        {t('trips.boardingSummary', { approved, total: items.length })}
      </p>
      {loading ? (
        <LoadingSpinner label={t('common.loading')} />
      ) : items.length === 0 ? (
        <EmptyState
          icon={<ClipboardList className="h-6 w-6" aria-hidden="true" />}
          title={t('common.noDataTitle')}
          description={t('common.noDataDescription')}
        />
      ) : (
        <ul className="max-h-[380px] divide-y divide-gray-50 overflow-y-auto">
          {items.map((row) => (
            <li key={row.boardingId} className="flex items-center justify-between gap-3 py-2.5 text-sm">
              <div className="min-w-0">
                <p className="truncate font-medium text-gray-800">
                  {row.result === 'APPROVED' ? row.passengerName : t('scan.denied')}
                </p>
                <p className="truncate text-xs text-gray-400" dir="ltr">
                  {row.result === 'APPROVED' ? row.reference : row.denialCode}
                  {' · '}
                  {new Date(row.boardedAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                  {row.scannedBy ? ` · ${row.scannedBy}` : ''}
                </p>
              </div>
              <StatusBadge value={row.result} />
            </li>
          ))}
        </ul>
      )}
    </Modal>
  );
}

// --------------------------------------------------------------------- page
export default function TransportTripsPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const { user } = useAuth();
  const canManage = user?.permissions.includes('TRIP_MANAGE') ?? false;

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [date, setDate] = useState(todayIso());
  const [status, setStatus] = useState('');
  const [routeId, setRouteId] = useState('');
  const [acting, setActing] = useState<string | null>(null);
  const [scheduleOpen, setScheduleOpen] = useState(false);
  const [cancelTrip, setCancelTrip] = useState<Trip | null>(null);
  const [logTrip, setLogTrip] = useState<Trip | null>(null);

  const params: Record<string, string | undefined> = {
    date,
    status: status || undefined,
    routeId: routeId || undefined,
  };
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<Trip>('/trips', {
    page,
    size,
    sort: 'scheduledStart,asc',
    params,
  });
  const { items: routes } = useSimpleList<BusRoute>('/routes?size=200');
  const { items: buses } = useSimpleList<Bus>('/buses?size=200');
  const { items: drivers } = useSimpleList<Driver>('/drivers?size=200');

  const runAction = async (trip: Trip, action: string) => {
    setActing(`${trip.id}:${action}`);
    try {
      await api.post(`/trips/${trip.id}/${action}`, {});
      toast.success(t('common.saved'));
      reload();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setActing(null);
    }
  };

  const columns: Column<Trip>[] = [
    {
      key: 'route',
      header: t('fields.route'),
      render: (row) => (
        <span className="font-medium text-gray-800">
          <span dir="ltr">{row.routeCode}</span> · {row.routeName}
        </span>
      ),
    },
    {
      key: 'bus',
      header: t('fields.bus'),
      render: (row) => <span dir="ltr">{row.busNumber}</span>,
    },
    {
      key: 'driver',
      header: t('fields.driver'),
      render: (row) => <span>{row.driverName ?? '—'}</span>,
    },
    {
      key: 'direction',
      header: t('fields.direction'),
      render: (row) => <StatusBadge value={row.direction} />,
    },
    {
      key: 'time',
      header: t('fields.time'),
      render: (row) => <span dir="ltr">{timeOf(row.scheduledStart)}</span>,
    },
    {
      key: 'seats',
      header: t('trips.seats'),
      align: 'end',
      render: (row) => (
        <span dir="ltr">
          {row.passengerCount}/{row.capacity}
        </span>
      ),
    },
    {
      key: 'status',
      header: t('common.status'),
      render: (row) => <StatusBadge value={row.status} />,
    },
  ];

  return (
    <div>
      <PageHeader
        title={t('trips.title')}
        subtitle={t('trips.subtitle')}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <label className="flex items-center gap-2 text-sm text-gray-600">
              <CalendarDays className="h-4 w-4" aria-hidden="true" />
              <input
                type="date"
                dir="ltr"
                aria-label={t('fields.date')}
                className="rounded-lg border border-gray-200 px-2 py-1.5 text-sm"
                value={date}
                onChange={(e) => {
                  setDate(e.target.value);
                  setPage(0);
                }}
              />
            </label>
            <select
              aria-label={t('common.status')}
              className="rounded-lg border border-gray-200 px-2 py-1.5 text-sm"
              value={status}
              onChange={(e) => {
                setStatus(e.target.value);
                setPage(0);
              }}
            >
              <option value="">{t('common.all')}</option>
              {TRIP_STATUSES.map((s) => (
                <option key={s} value={s}>
                  {t(`status.${s}`)}
                </option>
              ))}
            </select>
            <select
              aria-label={t('fields.route')}
              className="rounded-lg border border-gray-200 px-2 py-1.5 text-sm"
              value={routeId}
              onChange={(e) => {
                setRouteId(e.target.value);
                setPage(0);
              }}
            >
              <option value="">{t('common.all')}</option>
              {routes.map((r) => (
                <option key={r.id} value={r.id}>
                  {r.routeCode} · {r.routeName}
                </option>
              ))}
            </select>
            <button type="button" className="btn-secondary" onClick={reload} aria-label={t('common.refresh')}>
              <RefreshCw className="h-4 w-4" aria-hidden="true" />
            </button>
            {canManage ? (
              <button type="button" className="btn-primary" onClick={() => setScheduleOpen(true)}>
                <Plus className="h-4 w-4" aria-hidden="true" />
                {t('trips.schedule')}
              </button>
            ) : null}
          </div>
        }
      />

      <DataTable<Trip>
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
        emptyTitle={t('common.noDataTitle')}
        rowActions={(row) => (
          <>
            {(() => {
              const action = NEXT_ACTION[row.status];
              return action ? (
                <button
                  type="button"
                  className="rounded-lg bg-primary-50 px-2.5 py-1.5 text-xs font-semibold text-primary-800 hover:bg-primary-100"
                  disabled={acting !== null}
                  onClick={() => runAction(row, action)}
                >
                  {acting === `${row.id}:${action}`
                    ? t('common.submitting')
                    : t(`trips.actions.${action}`)}
                </button>
              ) : null;
            })()}
            {row.status !== 'COMPLETED' && row.status !== 'CANCELLED' ? (
              <button
                type="button"
                className="rounded-lg px-2.5 py-1.5 text-xs font-semibold text-gray-500 hover:bg-gray-100"
                disabled={acting !== null}
                onClick={() => setCancelTrip(row)}
              >
                {t('trips.actions.manage')}
              </button>
            ) : null}
            <button
              type="button"
              className="rounded-lg p-1.5 text-gray-400 hover:bg-gray-100 hover:text-gray-700"
              onClick={() => setLogTrip(row)}
              aria-label={t('trips.boardingLog')}
              title={t('trips.boardingLog')}
            >
              <ClipboardList className="h-4 w-4" aria-hidden="true" />
            </button>
          </>
        )}
      />

      {canManage ? (
        <ScheduleModal
          open={scheduleOpen}
          routes={routes}
          buses={buses}
          drivers={drivers}
          onClose={() => setScheduleOpen(false)}
          onSaved={reload}
        />
      ) : null}
      <CancelModal
        trip={cancelTrip}
        buses={buses}
        drivers={drivers}
        onClose={() => setCancelTrip(null)}
        onSaved={reload}
      />
      <BoardingLogModal trip={logTrip} onClose={() => setLogTrip(null)} />
    </div>
  );
}
