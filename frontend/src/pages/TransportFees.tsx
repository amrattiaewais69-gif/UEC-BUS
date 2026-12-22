import { useState } from 'react';
import type { FormEvent } from 'react';
import { Pencil, Plus } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage, getServerFieldErrors } from '../api/client';
import { usePagedList, useSimpleList } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { useAuth } from '../contexts/AuthContext';
import { PageHeader } from '../components/PageHeader';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { Modal } from '../components/Modal';
import { StatusBadge } from '../components/StatusBadge';
import { Checkbox, FormField, Select, TextInput } from '../components/FormField';
import type { BusRoute, RouteFee, SubscriptionPeriod } from '../types';

export default function TransportFeesPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const { user } = useAuth();
  const canManage = user?.permissions.includes('SUBSCRIPTION_MANAGE') ?? false;

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [routeFilter, setRouteFilter] = useState('');
  const [periodFilter, setPeriodFilter] = useState('');
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<RouteFee>(
    '/route-fees',
    {
      page,
      size,
      sort: 'id,desc',
      params: {
        routeId: routeFilter || undefined,
        periodId: periodFilter || undefined,
      },
    },
  );
  const { items: routes } = useSimpleList<BusRoute>('/routes?size=200');
  const { items: periods } = useSimpleList<SubscriptionPeriod>('/subscription-periods?size=200');

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<RouteFee | null>(null);
  const [routeId, setRouteId] = useState('');
  const [periodId, setPeriodId] = useState('');
  const [amount, setAmount] = useState('');
  const [currency, setCurrency] = useState('EGP');
  const [active, setActive] = useState(true);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);

  const openCreate = () => {
    setEditing(null);
    setRouteId(routeFilter);
    setPeriodId(periodFilter);
    setAmount('');
    setCurrency('EGP');
    setActive(true);
    setErrors({});
    setFormOpen(true);
  };

  const openEdit = (row: RouteFee) => {
    setEditing(row);
    setRouteId(row.routeId);
    setPeriodId(row.periodId);
    setAmount(String(row.amount));
    setCurrency(row.currency);
    setActive(row.active);
    setErrors({});
    setFormOpen(true);
  };

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const next: Record<string, string> = {};
    if (!routeId) next.routeId = t('common.required');
    if (!periodId) next.periodId = t('common.required');
    const parsed = Number(amount);
    if (!amount || Number.isNaN(parsed) || parsed < 0) next.amount = t('fees.amountRequired');
    setErrors(next);
    if (Object.keys(next).length > 0) return;
    setSaving(true);
    try {
      await api.post('/route-fees', {
        routeId,
        periodId,
        amount: parsed,
        currency: currency.trim().toUpperCase().slice(0, 3) || 'EGP',
        active,
      });
      toast.success(t('common.saved'));
      setFormOpen(false);
      reload();
    } catch (err) {
      setErrors(getServerFieldErrors(err));
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const columns: Column<RouteFee>[] = [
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
      key: 'period',
      header: t('fields.period'),
      render: (row) => <span>{row.periodName}</span>,
    },
    {
      key: 'amount',
      header: t('fields.amount'),
      align: 'end',
      render: (row) => (
        <span dir="ltr" className="font-semibold text-gray-900">
          {row.amount} {row.currency}
        </span>
      ),
    },
    {
      key: 'status',
      header: t('common.status'),
      render: (row) => <StatusBadge value={row.active ? 'ACTIVE' : 'INACTIVE'} />,
    },
  ];

  return (
    <div>
      <PageHeader
        title={t('fees.title')}
        subtitle={t('fees.subtitle')}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <select
              aria-label={t('fields.route')}
              className="rounded-lg border border-gray-200 px-2 py-1.5 text-sm"
              value={routeFilter}
              onChange={(e) => {
                setRouteFilter(e.target.value);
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
            <select
              aria-label={t('fields.period')}
              className="rounded-lg border border-gray-200 px-2 py-1.5 text-sm"
              value={periodFilter}
              onChange={(e) => {
                setPeriodFilter(e.target.value);
                setPage(0);
              }}
            >
              <option value="">{t('common.all')}</option>
              {periods.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name}
                </option>
              ))}
            </select>
            {canManage ? (
              <button type="button" className="btn-primary" onClick={openCreate}>
                <Plus className="h-4 w-4" aria-hidden="true" />
                {t('fees.setFee')}
              </button>
            ) : null}
          </div>
        }
      />

      <DataTable<RouteFee>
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
          rowActions={
            canManage
              ? (row) => (
                  <button
                    type="button"
                    className="rounded-lg p-1.5 text-gray-400 hover:bg-gray-100 hover:text-gray-700"
                    onClick={() => openEdit(row)}
                    aria-label={t('common.edit')}
                    title={t('common.edit')}
                  >
                    <Pencil className="h-4 w-4" aria-hidden="true" />
                  </button>
                )
              : undefined
          }
        />

      <Modal
        open={formOpen}
        onClose={() => setFormOpen(false)}
        title={editing ? t('fees.editFee') : t('fees.setFee')}
        footer={
          <>
            <button type="button" className="btn-secondary" onClick={() => setFormOpen(false)} disabled={saving}>
              {t('common.cancel')}
            </button>
            <button type="submit" form="fee-form" className="btn-primary" disabled={saving}>
              {saving ? t('common.saving') : t('common.save')}
            </button>
          </>
        }
      >
        <form id="fee-form" className="grid gap-4 sm:grid-cols-2" onSubmit={onSubmit} noValidate>
          <FormField label={t('fields.route')} htmlFor="fee-route" required error={errors.routeId ?? null}>
            <Select id="fee-route" value={routeId} onChange={(e) => setRouteId(e.target.value)}>
              <option value="">{t('common.selectOption')}</option>
              {routes.map((r) => (
                <option key={r.id} value={r.id}>
                  {r.routeCode} · {r.routeName}
                </option>
              ))}
            </Select>
          </FormField>
          <FormField label={t('fields.period')} htmlFor="fee-period" required error={errors.periodId ?? null}>
            <Select id="fee-period" value={periodId} onChange={(e) => setPeriodId(e.target.value)}>
              <option value="">{t('common.selectOption')}</option>
              {periods.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name}
                </option>
              ))}
            </Select>
          </FormField>
          <FormField label={t('fields.amount')} htmlFor="fee-amount" required error={errors.amount ?? null}>
            <TextInput
              id="fee-amount"
              type="number"
              min={0}
              step="0.01"
              dir="ltr"
              value={amount}
              invalid={Boolean(errors.amount)}
              onChange={(e) => setAmount(e.target.value)}
            />
          </FormField>
          <FormField label={t('fees.currency')} htmlFor="fee-currency">
            <TextInput
              id="fee-currency"
              dir="ltr"
              maxLength={3}
              value={currency}
              onChange={(e) => setCurrency(e.target.value)}
            />
          </FormField>
          <label htmlFor="fee-active" className="flex items-center gap-2 text-sm text-gray-700 sm:col-span-2">
            <Checkbox id="fee-active" checked={active} onChange={(e) => setActive(e.target.checked)} />
            {t('common.active')}
          </label>
          <p className="text-xs text-gray-500 sm:col-span-2">{t('fees.upsertHint')}</p>
        </form>
      </Modal>
    </div>
  );
}
