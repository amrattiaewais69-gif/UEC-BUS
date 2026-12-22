import { useEffect, useMemo, useState } from 'react';
import { Bus, Clock3 } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useResource, useSimpleList } from '../hooks/useData';
import { PageHeader } from '../components/PageHeader';
import { Card } from '../components/Card';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { StatusBadge } from '../components/StatusBadge';
import { FormField, Select } from '../components/FormField';
import type { BusPosition, BusRoute, EtaResult, RouteStop, Subscription } from '../types';
import { useLiveMap } from '../hooks/useLiveMap';

function normalizeMany<T>(data: T[] | T | null): T[] {
  if (!data) return [];
  return Array.isArray(data) ? data : [data];
}

export default function StudentBusPage() {
  const { t } = useTranslation();
  const { data: subs } = useResource<Subscription[] | Subscription>('/subscriptions/me');
  const subscriptions = useMemo(
    () => normalizeMany<Subscription>(subs).filter((s) => s.status === 'ACTIVE' && s.routeId),
    [subs],
  );
  const [subscriptionId, setSubscriptionId] = useState('');

  const selected = subscriptions.find((s) => s.id === subscriptionId)
    ?? subscriptions[0]
    ?? null;
  useEffect(() => {
    if (!subscriptionId && subscriptions.length > 0) setSubscriptionId(subscriptions[0].id);
  }, [subscriptions, subscriptionId]);

  const busId = selected?.busId ?? null;
  const routeId = selected?.routeId ?? null;
  const position = useResource<BusPosition>(busId ? `/buses/${busId}/location` : null);
  const eta = useResource<EtaResult>(routeId ? `/routes/${routeId}/eta` : null);
  const { items: stops } = useSimpleList<RouteStop>(
    routeId ? `/routes/${routeId}/stops?size=200` : null,
  );
  const { items: routes } = useSimpleList<BusRoute>('/routes?size=200');
  const routeName = routes.find((r) => r.id === routeId)?.routeName ?? selected?.routeName ?? '';

  // live refresh every 15s
  useEffect(() => {
    if (!busId) return;
    const timer = window.setInterval(() => {
      position.reload();
      eta.reload();
    }, 15000);
    return () => window.clearInterval(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [busId, routeId]);

  const { divRef } = useLiveMap({
    center: [30.0444, 31.2357],
    zoom: 11,
    followKey: busId ?? 'none',
    markers: useMemo(() => {
      const marks: { lat: number; lng: number; color: 'red' | 'blue'; tooltip: string }[] = [];
      stops.forEach((stop) => {
        if (typeof stop.latitude === 'number' && typeof stop.longitude === 'number') {
          marks.push({ lat: stop.latitude, lng: stop.longitude, color: 'blue', tooltip: stop.stopName });
        }
      });
      const pos = position.data;
      if (pos) {
        marks.push({
          lat: pos.latitude,
          lng: pos.longitude,
          color: 'red',
          tooltip: `${pos.busNumber} · ${t('bus.lastUpdate')}: ${new Date(pos.recordedAt).toLocaleTimeString()}`,
        });
      }
      return marks;
    }, [stops, position.data, t]),
    trail: [],
  });

  return (
    <div>
      <PageHeader title={t('bus.myTitle')} subtitle={t('bus.mySubtitle')} />

      {subscriptions.length === 0 ? (
        <Card>
          <EmptyState
            icon={<Bus className="h-6 w-6" aria-hidden="true" />}
            title={t('bus.noSubscription')}
            description={t('bus.noSubscriptionDescription')}
          />
        </Card>
      ) : (
        <div className="grid gap-4 lg:grid-cols-5">
          <div className="lg:col-span-3">
            <Card>
              <div ref={divRef} dir="ltr" className="h-[420px] w-full overflow-hidden rounded-lg border border-gray-200" />
              <p className="mt-2 text-xs text-gray-500">
                {position.data
                  ? t('bus.tracking', {
                      bus: position.data.busNumber,
                      route: routeName,
                      time: new Date(position.data.recordedAt).toLocaleTimeString(),
                    })
                  : t('bus.waitingFix')}
              </p>
            </Card>
          </div>
          <div className="flex flex-col gap-4 lg:col-span-2">
            <Card>
              <FormField label={t('bus.subscription')} htmlFor="bus-sub">
                <Select id="bus-sub" value={selected?.id ?? ''} onChange={(e) => setSubscriptionId(e.target.value)}>
                  {subscriptions.map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.routeName ?? s.routeId} · {s.periodName ?? ''}
                    </option>
                  ))}
                </Select>
              </FormField>
              {!busId ? (
                <p className="mt-2 text-sm text-amber-700">{t('bus.noBusAssigned')}</p>
              ) : position.loading && !position.data ? (
                <LoadingSpinner label={t('common.loading')} />
              ) : position.data ? (
                <div className="mt-2 flex items-center gap-2 text-sm">
                  <StatusBadge value={position.data.stale ? 'STALE' : 'LIVE'} />
                  <span className="text-gray-600" dir="ltr">
                    {position.data.speedKph != null ? `${position.data.speedKph} km/h` : ''}
                  </span>
                </div>
              ) : null}
            </Card>
            <Card>
              <h2 className="mb-2 flex items-center gap-2 text-sm font-semibold text-gray-700">
                <Clock3 className="h-4 w-4" aria-hidden="true" />
                {t('bus.etaTitle')}
              </h2>
              {!eta.data || eta.data.stops.length === 0 ? (
                <p className="text-sm text-gray-500">{t('bus.noEta')}</p>
              ) : (
                <ul className="divide-y divide-gray-50">
                  {eta.data.stops.map((stop) => (
                    <li key={stop.stopId} className="flex items-center justify-between gap-3 py-2 text-sm">
                      <span className="font-medium text-gray-800">
                        <span className="me-1 text-xs text-gray-400">#{stop.sequence}</span>
                        {stop.stopName}
                      </span>
                      <span className="flex items-center gap-2">
                        {stop.etaMinutes != null ? (
                          <span dir="ltr" className="font-semibold text-primary-800">
                            {stop.etaMinutes}&prime;
                          </span>
                        ) : (
                          <span className="text-gray-400">—</span>
                        )}
                        <StatusBadge value={stop.confidence} />
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </Card>
          </div>
        </div>
      )}
    </div>
  );
}
