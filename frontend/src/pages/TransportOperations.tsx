import { useEffect, useMemo, useState } from 'react';
import { Navigation, Radar } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useSimpleList } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { PageHeader } from '../components/PageHeader';
import { Card } from '../components/Card';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { StatusBadge } from '../components/StatusBadge';
import type { LiveBus, TrailPoint } from '../types';
import { api, getErrorMessage } from '../api/client';
import { useLiveMap } from '../hooks/useLiveMap';

export default function TransportOperationsPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const [selectedTripId, setSelectedTripId] = useState<string | null>(null);
  const [trail, setTrail] = useState<TrailPoint[]>([]);
  const [trailLoading, setTrailLoading] = useState(false);

  const { items: buses, loading, error, reload } = useSimpleList<LiveBus>('/buses/live');

  // live refresh every 10s
  useEffect(() => {
    const timer = window.setInterval(reload, 10000);
    return () => window.clearInterval(timer);
  }, [reload]);

  useEffect(() => {
    if (!selectedTripId) {
      setTrail([]);
      return;
    }
    let cancelled = false;
    setTrailLoading(true);
    api
      .get(`/trips/${selectedTripId}/track?limit=500`)
      .then((res) => {
        if (!cancelled) setTrail((res.data?.data as TrailPoint[]) ?? []);
      })
      .catch((err) => {
        if (!cancelled) toast.error(getErrorMessage(err));
      })
      .finally(() => {
        if (!cancelled) setTrailLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [selectedTripId, toast]);

  const markers = useMemo(
    () =>
      buses.map((bus) => ({
        lat: bus.latitude,
        lng: bus.longitude,
        color: (bus.stale ? 'gray' : 'red') as 'gray' | 'red',
        tooltip: `${bus.busNumber} · ${bus.routeCode ?? '?'} · ${
          bus.recordedAt ? new Date(bus.recordedAt).toLocaleTimeString() : '?'
        }`,
      })),
    [buses],
  );

  const { divRef } = useLiveMap({
    center: [30.0444, 31.2357],
    zoom: 11,
    markers,
    trail: useMemo(
      () =>
        trail.length > 1
          ? [
              {
                points: trail.map(
                  (p) => [p.latitude, p.longitude] as [number, number],
                ),
              },
            ]
          : [],
      [trail],
    ),
    followKey: selectedTripId ?? 'all',
  });

  return (
    <div>
      <PageHeader title={t('ops.title')} subtitle={t('ops.subtitle')} />
      <div className="grid gap-4 lg:grid-cols-5">
        <div className="lg:col-span-3">
          <Card>
            {loading && buses.length === 0 ? (
              <LoadingSpinner label={t('common.loading')} />
            ) : buses.length === 0 ? (
              <EmptyState
                icon={<Radar className="h-6 w-6" aria-hidden="true" />}
                title={t('ops.empty')}
                description={t('ops.emptyDescription')}
              />
            ) : (
              <div ref={divRef} dir="ltr" className="h-[480px] w-full overflow-hidden rounded-lg border border-gray-200" />
            )}
            {selectedTripId ? (
              <p className="mt-2 text-xs text-gray-500">
                {trailLoading ? t('common.loading') : t('ops.trailPoints', { count: trail.length })}
              </p>
            ) : null}
          </Card>
        </div>
        <div className="lg:col-span-2">
          <Card>
            <h2 className="mb-2 flex items-center gap-2 text-sm font-semibold text-gray-700">
              <Navigation className="h-4 w-4" aria-hidden="true" />
              {t('ops.liveBuses', { count: buses.length })}
            </h2>
            {error ? (
              <p className="text-sm text-red-600">{error}</p>
            ) : (
              <ul className="max-h-[480px] divide-y divide-gray-50 overflow-y-auto">
                {buses.map((bus) => {
                  const selected = selectedTripId === bus.tripId;
                  return (
                    <li key={bus.busId}>
                      <button
                        type="button"
                        disabled={!bus.tripId}
                        onClick={() => setSelectedTripId(selected ? null : (bus.tripId ?? null))}
                        className={`flex w-full items-center justify-between gap-3 rounded-lg px-2 py-2.5 text-start text-sm transition ${
                          selected ? 'bg-primary-50' : 'hover:bg-gray-50'
                        } ${!bus.tripId ? 'opacity-60' : ''}`}
                      >
                        <div className="min-w-0">
                          <p className="truncate font-semibold text-gray-800">
                            <span dir="ltr">{bus.busNumber}</span>
                            {' · '}
                            <span dir="ltr">{bus.routeCode ?? '?'}</span>
                          </p>
                          <p className="truncate text-xs text-gray-500">
                            {bus.driverName ?? t('ops.noDriver')}
                            {' · '}
                            <span dir="ltr">
                              {bus.recordedAt
                                ? new Date(bus.recordedAt).toLocaleTimeString()
                                : '?'}
                            </span>
                            {bus.speedKph != null ? (
                              <span dir="ltr"> · {bus.speedKph} km/h</span>
                            ) : null}
                          </p>
                        </div>
                        <span className="flex shrink-0 flex-col items-end gap-1">
                          {bus.tripStatus ? <StatusBadge value={bus.tripStatus} /> : null}
                          <StatusBadge value={bus.stale ? 'STALE' : 'LIVE'} />
                        </span>
                      </button>
                    </li>
                  );
                })}
              </ul>
            )}
          </Card>
        </div>
      </div>
    </div>
  );
}
