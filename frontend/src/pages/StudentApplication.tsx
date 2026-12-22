import { useMemo, useState } from 'react';
import type { FormEvent } from 'react';
import { ClipboardList, Send } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage, getServerFieldErrors } from '../api/client';
import { useResource, useSimpleList } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { PageHeader } from '../components/PageHeader';
import { Card } from '../components/Card';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { StatusBadge } from '../components/StatusBadge';
import { Checkbox, FormField, Select, TextArea, TextInput } from '../components/FormField';
import type { BusRoute, RouteStop, SubscriptionPeriod, TransportApplication } from '../types';
import type { RouteFee } from '../types';

interface FormState {
  periodId: string;
  routeId: string;
  pickupPointId: string;
  customPickupRequested: boolean;
  customLocation: string;
  customAddress: string;
  notes: string;
  mobile: string;
}

const initialForm: FormState = {
  periodId: '',
  routeId: '',
  pickupPointId: '',
  customPickupRequested: false,
  customLocation: '',
  customAddress: '',
  notes: '',
  mobile: '',
};

function normalizeMany<T>(data: T[] | T | null): T[] {
  if (!data) return [];
  return Array.isArray(data) ? data : [data];
}

export default function StudentApplicationPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [form, setForm] = useState<FormState>(initialForm);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [submitting, setSubmitting] = useState(false);
  const [done, setDone] = useState(false);

  const periods = useSimpleList<SubscriptionPeriod>('/subscription-periods?page=0&size=500');
  const routes = useSimpleList<BusRoute>('/routes?page=0&size=500');
  const stops = useResource<RouteStop[]>(form.routeId ? `/routes/${form.routeId}/stops` : null);
  const fee = useResource<RouteFee>(
    form.routeId && form.periodId
      ? `/route-fees/lookup?routeId=${form.routeId}&periodId=${form.periodId}`
      : null,
  );
  const myApplications = useResource<TransportApplication[] | TransportApplication>(
    '/transport/applications/me',
  );

  const stopOptions = useMemo(() => stops.data ?? [], [stops.data]);
  const applications = normalizeMany<TransportApplication>(myApplications.data);

  const set = <K extends keyof FormState>(key: K, value: FormState[K]) => {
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
    if (!form.periodId) next.periodId = t('student.application.periodRequired');
    if (!form.routeId) next.routeId = t('student.application.routeRequired');
    if (!form.customPickupRequested && !form.pickupPointId) {
      next.pickupPointId = t('student.application.pickupRequired');
    }
    if (form.customPickupRequested && !form.customLocation.trim()) {
      next.customLocation = t('student.application.customLocationRequired');
    }
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (!validate()) return;
    setSubmitting(true);
    try {
      await api.post('/transport/applications', {
        periodId: form.periodId,
        routeId: form.routeId,
        pickupPointId: form.customPickupRequested ? undefined : form.pickupPointId,
        customPickupRequested: form.customPickupRequested,
        customLocation: form.customPickupRequested ? form.customLocation.trim() : undefined,
        customAddress: form.customPickupRequested ? form.customAddress.trim() : undefined,
        notes: form.notes.trim() || undefined,
        mobile: form.mobile.trim() || undefined,
      });
      toast.success(t('student.application.success'));
      setForm(initialForm);
      setErrors({});
      setDone(true);
      myApplications.reload();
    } catch (error) {
      setErrors(getServerFieldErrors(error));
      toast.error(getErrorMessage(error));
    } finally {
      setSubmitting(false);
    }
  };

  if (periods.loading || routes.loading) return <LoadingSpinner label={t('common.loading')} />;

  return (
    <div className="mx-auto max-w-3xl">
      <PageHeader title={t('student.application.title')} subtitle={t('student.application.subtitle')} />

      <Card>
        <form className="flex flex-col gap-4" onSubmit={onSubmit} noValidate>
          <div className="grid gap-4 sm:grid-cols-2">
            <FormField
              label={t('fields.period')}
              htmlFor="app-period"
              required
              error={errors.periodId ?? null}
            >
              <Select
                id="app-period"
                value={form.periodId}
                invalid={Boolean(errors.periodId)}
                onChange={(e) => set('periodId', e.target.value)}
              >
                <option value="">{t('common.selectOption')}</option>
                {periods.items.map((period) => (
                  <option key={period.id} value={period.id}>
                    {period.name} ({period.startDate} → {period.endDate})
                  </option>
                ))}
              </Select>
            </FormField>

            <FormField label={t('fields.route')} htmlFor="app-route" required error={errors.routeId ?? null}>
              <Select
                id="app-route"
                value={form.routeId}
                invalid={Boolean(errors.routeId)}
                onChange={(e) => {
                  set('routeId', e.target.value);
                  set('pickupPointId', '');
                }}
              >
                <option value="">{t('common.selectOption')}</option>
                {routes.items.map((route) => (
                  <option key={route.id} value={route.id}>
                    {route.routeCode} – {route.routeName}
                  </option>
                ))}
              </Select>
            </FormField>
          </div>

          {form.routeId && form.periodId ? (
            <div
              className="rounded-lg border border-primary-100 bg-primary-50 px-4 py-3 text-sm text-primary-900"
              role="status"
            >
              {fee.loading ? (
                <span>{t('common.loading')}</span>
              ) : fee.data ? (
                <span>
                  {t('student.application.feeLabel')}{' '}
                  <strong dir="ltr">
                    {fee.data.amount} {fee.data.currency}
                  </strong>
                </span>
              ) : (
                <span>{t('student.application.feeUnpriced')}</span>
              )}
            </div>
          ) : null}

          <label
            htmlFor="app-custom"
            className="flex items-start gap-3 rounded-lg border border-gray-200 bg-gray-50 px-4 py-3"
          >
            <Checkbox
              id="app-custom"
              checked={form.customPickupRequested}
              onChange={(e) => set('customPickupRequested', e.target.checked)}
            />
            <span className="text-sm text-gray-700">{t('fields.customPickup')}</span>
          </label>

          {!form.customPickupRequested ? (
            <FormField
              label={t('fields.pickupPoint')}
              htmlFor="app-pickup"
              required
              error={errors.pickupPointId ?? null}
            >
              <Select
                id="app-pickup"
                value={form.pickupPointId}
                disabled={!form.routeId || stops.loading}
                invalid={Boolean(errors.pickupPointId)}
                onChange={(e) => set('pickupPointId', e.target.value)}
              >
                <option value="">
                  {form.routeId ? t('student.application.pickupPlaceholder') : t('common.selectOption')}
                </option>
                {stopOptions
                  .filter((stop) => stop.active !== false)
                  .map((stop) => (
                    <option key={stop.id} value={stop.id}>
                      {stop.sequence}. {stop.stopName}
                    </option>
                  ))}
              </Select>
            </FormField>
          ) : (
            <div className="grid gap-4 sm:grid-cols-2">
              <FormField
                label={t('fields.customLocation')}
                htmlFor="app-custom-location"
                required
                error={errors.customLocation ?? null}
              >
                <TextInput
                  id="app-custom-location"
                  value={form.customLocation}
                  invalid={Boolean(errors.customLocation)}
                  onChange={(e) => set('customLocation', e.target.value)}
                />
              </FormField>
              <FormField label={t('fields.customAddress')} htmlFor="app-custom-address">
                <TextInput
                  id="app-custom-address"
                  value={form.customAddress}
                  onChange={(e) => set('customAddress', e.target.value)}
                />
              </FormField>
            </div>
          )}

          <div className="grid gap-4 sm:grid-cols-2">
            <FormField label={t('fields.mobile')} htmlFor="app-mobile">
              <TextInput
                id="app-mobile"
                type="tel"
                dir="ltr"
                value={form.mobile}
                onChange={(e) => set('mobile', e.target.value)}
              />
            </FormField>
            <FormField label={t('common.notes')} htmlFor="app-notes">
              <TextArea id="app-notes" value={form.notes} onChange={(e) => set('notes', e.target.value)} />
            </FormField>
          </div>

          <div className="flex justify-end">
            <button type="submit" className="btn-primary" disabled={submitting}>
              <Send className="h-4 w-4" aria-hidden="true" />
              {submitting ? t('common.submitting') : t('student.application.submit')}
            </button>
          </div>
        </form>
      </Card>

      <div className="mt-6">
        <h2 className="mb-3 text-sm font-semibold text-gray-700">{t('student.application.myApplications')}</h2>
        <Card bodyClassName="p-0">
          {myApplications.loading ? (
            <LoadingSpinner label={t('common.loading')} />
          ) : applications.length === 0 ? (
            <EmptyState
              icon={<ClipboardList className="h-6 w-6" aria-hidden="true" />}
              title={done ? t('common.noDataTitle') : t('student.application.noApplications')}
              description={t('student.application.noApplicationsDescription')}
            />
          ) : (
            <ul className="divide-y divide-gray-50">
              {applications.map((application) => (
                <li key={application.id} className="flex flex-wrap items-center justify-between gap-3 px-5 py-3 text-sm">
                  <div className="min-w-0">
                    <p className="truncate font-medium text-gray-800">
                      {application.routeName ?? application.routeId}
                    </p>
                    <p className="truncate text-xs text-gray-400">
                      {application.periodName ?? application.periodId}
                      {application.pickupPointName ? ` · ${application.pickupPointName}` : ''}
                      {application.createdAt ? ` · ${application.createdAt}` : ''}
                    </p>
                  </div>
                  <StatusBadge value={application.status} />
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>
    </div>
  );
}
