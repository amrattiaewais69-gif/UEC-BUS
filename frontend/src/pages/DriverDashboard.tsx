import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { Bus, CalendarDays, Play, Flag, CheckCircle2, XCircle, QrCode, LocateFixed } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage } from '../api/client';
import { useSimpleList } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { PageHeader } from '../components/PageHeader';
import { Card } from '../components/Card';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { StatusBadge } from '../components/StatusBadge';
import { ConfirmDialog } from '../components/ConfirmDialog';
import type { Trip } from '../types';

function todayIso(): string {
  return new Date().toISOString().slice(0, 10);
}

const ACTION_FOR: Record<string, string | null> = {
  SCHEDULED: 'start',
  BOARDING: 'depart',
  IN_PROGRESS: 'arrive',
  ARRIVED: 'complete',
  COMPLETED: null,
  CANCELLED: null,
};

export default function DriverDashboard() {
  const { t } = useTranslation();
  const toast = useToast();
  const [date, setDate] = useState(todayIso());
  const [acting, setActing] = useState<string | null>(null);
  const [cancelling, setCancelling] = useState<Trip | null>(null);
  const [sharingTripId, setSharingTripId] = useState<string | null>(null);
  const lastPostRef = useRef(0);
  const { items: trips, loading, error, reload } = useSimpleList<Trip>(
    `/trips/my-trips?date=${date}`,
  );

  // Live location sharing for one open trip (browser geolocation → GPS ingest).
  useEffect(() => {
    if (!sharingTripId) return;
    if (!('geolocation' in navigator)) {
      toast.error(t('driver.dashboard.noGeolocation'));
      setSharingTripId(null);
      return;
    }
    const watchId = navigator.geolocation.watchPosition(
      (position) => {
        const now = Date.now();
        if (now - lastPostRef.current < 10000) return;
        lastPostRef.current = now;
        const { latitude, longitude, speed, heading } = position.coords;
        api
          .post('/gps/location', {
            tripId: sharingTripId,
            latitude: Math.round(latitude * 1e6) / 1e6,
            longitude: Math.round(longitude * 1e6) / 1e6,
            speedKph: speed != null ? Math.round(speed * 3.6 * 10) / 10 : undefined,
            heading: heading != null ? Math.round(heading) : undefined,
          })
          .catch((err) => {
            toast.error(getErrorMessage(err));
            setSharingTripId(null);
          });
      },
      () => {
        toast.error(t('driver.dashboard.geolocationDenied'));
        setSharingTripId(null);
      },
      { enableHighAccuracy: true, maximumAge: 5000, timeout: 20000 },
    );
    return () => navigator.geolocation.clearWatch(watchId);
  }, [sharingTripId, toast, t]);

  const runAction = async (trip: Trip, action: string) => {
    setActing(`${trip.id}:${action}`);
    try {
      await api.post(`/trips/${trip.id}/${action}`, {});
      toast.success(t('driver.dashboard.actionDone'));
      reload();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setActing(null);
    }
  };

  const confirmCancel = async () => {
    if (!cancelling) return;
    setActing(`${cancelling.id}:cancel`);
    try {
      await api.post(`/trips/${cancelling.id}/cancel`, { reason: 'OPERATOR_CANCELLED' });
      toast.success(t('driver.dashboard.actionDone'));
      setCancelling(null);
      reload();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setActing(null);
    }
  };

  return (
    <div>
      <PageHeader
        title={t('driver.dashboard.title')}
        subtitle={t('driver.dashboard.subtitle')}
        actions={
          <div className="flex items-center gap-2">
            <label htmlFor="driver-date" className="flex items-center gap-2 text-sm text-gray-600">
              <CalendarDays className="h-4 w-4" aria-hidden="true" />
              <input
                id="driver-date"
                type="date"
                dir="ltr"
                className="rounded-lg border border-gray-200 px-2 py-1.5 text-sm"
                value={date}
                onChange={(e) => setDate(e.target.value)}
              />
            </label>
            <Link to="/driver/scan" className="btn-primary">
              <QrCode className="h-4 w-4" aria-hidden="true" />
              {t('driver.dashboard.openScanner')}
            </Link>
          </div>
        }
      />

      {loading ? (
        <LoadingSpinner label={t('common.loading')} />
      ) : error ? (
        <Card>
          <EmptyState
            icon={<Bus className="h-6 w-6" aria-hidden="true" />}
            title={t('common.errorTitle')}
            description={error}
          />
        </Card>
      ) : trips.length === 0 ? (
        <Card>
          <EmptyState
            icon={<Bus className="h-6 w-6" aria-hidden="true" />}
            title={t('driver.dashboard.empty')}
            description={t('driver.dashboard.emptyDescription')}
          />
        </Card>
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          {trips.map((trip) => {
            const action = ACTION_FOR[trip.status];
            const busy = acting !== null;
            return (
              <Card key={trip.id}>
                <div className="flex items-start justify-between gap-3">
                  <div className="min-w-0">
                    <p className="text-base font-bold text-gray-900">
                      <span dir="ltr">{trip.routeCode}</span> · {trip.routeName}
                    </p>
                    <p className="mt-0.5 text-sm text-gray-500">
                      <span dir="ltr">{trip.busNumber}</span>
                      {' · '}
                      {t(`status.${trip.direction}`)}
                      {' · '}
                      <span dir="ltr">
                        {new Date(trip.scheduledStart).toLocaleTimeString([], {
                          hour: '2-digit',
                          minute: '2-digit',
                        })}
                      </span>
                    </p>
                  </div>
                  <StatusBadge value={trip.status} />
                </div>
                <p className="mt-2 text-sm text-gray-600">
                  {t('driver.dashboard.seats', {
                    boarded: trip.passengerCount,
                    capacity: trip.capacity,
                  })}
                </p>
                <div className="mt-3 flex flex-wrap gap-2">
                  {action ? (
                    <button
                      type="button"
                      className="btn-primary"
                      disabled={busy}
                      onClick={() => runAction(trip, action)}
                    >
                      {action === 'start' ? (
                        <Play className="h-4 w-4" aria-hidden="true" />
                      ) : action === 'complete' ? (
                        <Flag className="h-4 w-4" aria-hidden="true" />
                      ) : (
                        <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                      )}
                      {acting === `${trip.id}:${action}`
                        ? t('common.submitting')
                        : t(`driver.dashboard.${action}`)}
                    </button>
                  ) : null}
                  {trip.status !== 'COMPLETED' && trip.status !== 'CANCELLED' ? (
                    <button
                      type="button"
                      className="btn-secondary"
                      disabled={busy}
                      onClick={() => setCancelling(trip)}
                    >
                      <XCircle className="h-4 w-4" aria-hidden="true" />
                      {t('driver.dashboard.cancel')}
                    </button>
                  ) : null}
                  <Link to={`/driver/scan?tripId=${trip.id}`} className="btn-secondary">
                    <QrCode className="h-4 w-4" aria-hidden="true" />
                    {t('driver.dashboard.scan')}
                  </Link>
                  {trip.status === 'BOARDING' || trip.status === 'IN_PROGRESS' ? (
                    <button
                      type="button"
                      className={
                        sharingTripId === trip.id
                          ? 'btn-danger'
                          : 'btn-secondary'
                      }
                      onClick={() => {
                        lastPostRef.current = 0;
                        setSharingTripId(sharingTripId === trip.id ? null : trip.id);
                      }}
                    >
                      <LocateFixed className="h-4 w-4" aria-hidden="true" />
                      {sharingTripId === trip.id ? (
                        <span className="flex items-center gap-1.5">
                          <span className="relative flex h-2 w-2">
                            <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-red-400 opacity-75" />
                            <span className="relative inline-flex h-2 w-2 rounded-full bg-red-500" />
                          </span>
                          {t('driver.dashboard.stopSharing')}
                        </span>
                      ) : (
                        t('driver.dashboard.shareLocation')
                      )}
                    </button>
                  ) : null}
                </div>
              </Card>
            );
          })}
        </div>
      )}

      <ConfirmDialog
        open={Boolean(cancelling)}
        title={t('driver.dashboard.cancelTitle')}
        message={t('driver.dashboard.cancelMessage')}
        danger
        loading={acting !== null}
        confirmLabel={t('driver.dashboard.cancel')}
        onConfirm={confirmCancel}
        onClose={() => setCancelling(null)}
      />
    </div>
  );
}
