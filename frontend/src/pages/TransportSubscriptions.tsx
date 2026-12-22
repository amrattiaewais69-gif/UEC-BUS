import { useState } from 'react';
import { Bus as BusIcon, QrCode, UserRound } from 'lucide-react';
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
import { FormField, Select, TextArea } from '../components/FormField';
import { SUBSCRIPTION_STATUSES } from '../types';
import type { Bus, QrIssueResult, RouteStop, Subscription } from '../types';

export default function TransportSubscriptionsPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const { user } = useAuth();
  const canQr = user?.permissions.includes('QR_MANAGE') ?? false;

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [sort, setSort] = useState('id,desc');
  const [q, setQ] = useState('');
  const [status, setStatus] = useState('');
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<Subscription>('/subscriptions', {
    page,
    size,
    sort,
    q,
    params: { status: status || undefined },
  });

  const buses = useSimpleList<Bus>('/buses?page=0&size=500');

  const [assigning, setAssigning] = useState<Subscription | null>(null);
  const [assignBus, setAssignBus] = useState('');
  const [assignPickup, setAssignPickup] = useState('');
  const [assignErrors, setAssignErrors] = useState<Record<string, string>>({});

  const [statusTarget, setStatusTarget] = useState<Subscription | null>(null);
  const [newStatus, setNewStatus] = useState('');
  const [statusReason, setStatusReason] = useState('');
  const [statusErrors, setStatusErrors] = useState<Record<string, string>>({});

  const [busy, setBusy] = useState(false);

  const [qrTarget, setQrTarget] = useState<Subscription | null>(null);
  const [qrResult, setQrResult] = useState<QrIssueResult | null>(null);
  const [qrBusy, setQrBusy] = useState(false);

  const openQr = (subscription: Subscription) => {
    setQrTarget(subscription);
    setQrResult(null);
  };

  const confirmIssue = async () => {
    if (!qrTarget) return;
    setQrBusy(true);
    try {
      const res = await api.post('/qr/issue', { subscriptionId: qrTarget.id });
      setQrResult(res.data?.data as QrIssueResult);
      toast.success(t('qr.issued'));
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setQrBusy(false);
    }
  };

  const confirmRotate = async () => {
    if (!qrResult) return;
    setQrBusy(true);
    try {
      const res = await api.post(`/qr/${qrResult.id}/rotate`, {});
      setQrResult(res.data?.data as QrIssueResult);
      toast.success(t('qr.rotated'));
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setQrBusy(false);
    }
  };

  const confirmRevoke = async () => {
    if (!qrResult) return;
    setQrBusy(true);
    try {
      await api.post(`/qr/${qrResult.id}/revoke`, { reason: 'MANUAL_REVOKE' });
      toast.success(t('qr.revoked'));
      setQrTarget(null);
      setQrResult(null);
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setQrBusy(false);
    }
  };

  const stops = useSimpleList<RouteStop>(assigning?.routeId ? `/routes/${assigning.routeId}/stops` : null);

  const openAssign = (subscription: Subscription) => {
    setAssigning(subscription);
    setAssignBus(subscription.busId ?? '');
    setAssignPickup(subscription.pickupPointId ?? '');
    setAssignErrors({});
  };

  const confirmAssign = async () => {
    if (!assigning) return;
    const nextErrors: Record<string, string> = {};
    if (!assignBus) nextErrors.busId = t('transport.subscriptions.busRequired');
    if (!assignPickup) nextErrors.pickupPointId = t('transport.subscriptions.pickupRequired');
    setAssignErrors(nextErrors);
    if (Object.keys(nextErrors).length > 0) return;

    setBusy(true);
    try {
      await api.put(`/subscriptions/${assigning.id}/assign`, {
        busId: assignBus,
        pickupPointId: assignPickup,
      });
      toast.success(t('transport.subscriptions.assigned'));
      setAssigning(null);
      reload();
    } catch (err) {
      setAssignErrors(getServerFieldErrors(err));
      toast.error(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const openStatus = (subscription: Subscription) => {
    setStatusTarget(subscription);
    setNewStatus(subscription.status);
    setStatusReason('');
    setStatusErrors({});
  };

  const confirmStatus = async () => {
    if (!statusTarget) return;
    if (!newStatus) {
      setStatusErrors({ status: t('common.required') });
      return;
    }
    setBusy(true);
    try {
      await api.put(`/subscriptions/${statusTarget.id}/status`, {
        status: newStatus,
        reason: statusReason.trim() || undefined,
      });
      toast.success(t('transport.subscriptions.statusChanged'));
      setStatusTarget(null);
      reload();
    } catch (err) {
      setStatusErrors(getServerFieldErrors(err));
      toast.error(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const columns: Column<Subscription>[] = [
    {
      key: 'subscriber',
      header: t('transport.subscriptions.subscriber'),
      render: (row) => (
        <span className="inline-flex items-center gap-2 font-medium text-gray-800">
          <UserRound className="h-4 w-4 text-primary-600" aria-hidden="true" />
          {row.subscriberName ?? row.studentName ?? row.studentId ?? '—'}
        </span>
      ),
    },
    { key: 'route', header: t('fields.route'), render: (row) => row.routeName ?? row.routeId },
    { key: 'period', header: t('fields.period'), render: (row) => row.periodName ?? row.periodId ?? '—' },
    {
      key: 'bus',
      header: t('transport.subscriptions.bus'),
      render: (row) =>
        row.busNumber ? (
          <span className="inline-flex items-center gap-2" dir="ltr">
            <BusIcon className="h-4 w-4 text-primary-600" aria-hidden="true" />
            {row.busNumber}
          </span>
        ) : (
          '—'
        ),
    },
    { key: 'pickup', header: t('transport.subscriptions.pickupPoint'), render: (row) => row.pickupPointName ?? '—' },
    { key: 'seat', header: t('transport.subscriptions.seat'), render: (row) => <span dir="ltr">{row.seatNumber ?? '—'}</span> },
    { key: 'status', header: t('common.status'), render: (row) => <StatusBadge value={row.status} /> },
  ];

  return (
    <div>
      <PageHeader title={t('transport.subscriptions.title')} subtitle={t('transport.subscriptions.subtitle')} />

      <DataTable<Subscription>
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
        toolbar={
          <label className="flex items-center gap-2 text-sm text-gray-600">
            <span className="sr-only sm:not-sr-only">{t('common.status')}</span>
            <select
              className="rounded-lg border border-gray-300 bg-white px-3 py-2 text-sm"
              value={status}
              onChange={(e) => {
                setStatus(e.target.value);
                setPage(0);
              }}
              aria-label={t('common.status')}
            >
              <option value="">{t('fields.allStatuses')}</option>
              {SUBSCRIPTION_STATUSES.map((value) => (
                <option key={value} value={value}>
                  {t(`status.${value}`)}
                </option>
              ))}
            </select>
          </label>
        }
        rowActions={(row) => (
          <>
            <button type="button" className="btn-secondary px-2.5 py-1 text-xs" onClick={() => openAssign(row)}>
              {t('transport.subscriptions.assign')}
            </button>
            <button type="button" className="btn-secondary px-2.5 py-1 text-xs" onClick={() => openStatus(row)}>
              {t('transport.subscriptions.changeStatus')}
            </button>
            {canQr && row.status === 'ACTIVE' ? (
              <button
                type="button"
                className="inline-flex items-center gap-1 rounded-lg bg-primary-50 px-2.5 py-1 text-xs font-semibold text-primary-800 hover:bg-primary-100"
                onClick={() => openQr(row)}
              >
                <QrCode className="h-3.5 w-3.5" aria-hidden="true" />
                {t('qr.issue')}
              </button>
            ) : null}
          </>
        )}
      />

      <Modal
        open={Boolean(assigning)}
        onClose={() => setAssigning(null)}
        title={t('transport.subscriptions.assignTitle')}
        footer={
          <>
            <button type="button" className="btn-secondary" onClick={() => setAssigning(null)} disabled={busy}>
              {t('common.cancel')}
            </button>
            <button type="button" className="btn-primary" onClick={confirmAssign} disabled={busy}>
              {busy ? t('common.saving') : t('common.save')}
            </button>
          </>
        }
      >
        <div className="flex flex-col gap-4">
          <p className="text-sm text-gray-600">
            {assigning?.subscriberName ?? assigning?.studentName ?? ''} — {assigning?.routeName ?? ''}
          </p>
          <FormField label={t('transport.subscriptions.bus')} htmlFor="assign-bus" required error={assignErrors.busId ?? null}>
            <Select
              id="assign-bus"
              value={assignBus}
              invalid={Boolean(assignErrors.busId)}
              onChange={(e) => setAssignBus(e.target.value)}
            >
              <option value="">{t('common.selectOption')}</option>
              {buses.items
                .filter((bus) => bus.active !== false)
                .map((bus) => (
                  <option key={bus.id} value={bus.id}>
                    {bus.busNumber} — {bus.plateNumber}
                  </option>
                ))}
            </Select>
          </FormField>
          <FormField
            label={t('transport.subscriptions.pickupPoint')}
            htmlFor="assign-pickup"
            required
            error={assignErrors.pickupPointId ?? null}
          >
            <Select
              id="assign-pickup"
              value={assignPickup}
              invalid={Boolean(assignErrors.pickupPointId)}
              onChange={(e) => setAssignPickup(e.target.value)}
            >
              <option value="">{t('common.selectOption')}</option>
              {(stops.items ?? []).map((stop) => (
                <option key={stop.id} value={stop.id}>
                  {stop.sequence}. {stop.stopName}
                </option>
              ))}
            </Select>
          </FormField>
        </div>
      </Modal>

      <Modal
        open={Boolean(statusTarget)}
        onClose={() => setStatusTarget(null)}
        title={t('transport.subscriptions.changeStatusTitle')}
        footer={
          <>
            <button type="button" className="btn-secondary" onClick={() => setStatusTarget(null)} disabled={busy}>
              {t('common.cancel')}
            </button>
            <button type="button" className="btn-primary" onClick={confirmStatus} disabled={busy}>
              {busy ? t('common.saving') : t('common.save')}
            </button>
          </>
        }
      >
        <div className="flex flex-col gap-4">
          <FormField label={t('common.status')} htmlFor="status-value" required error={statusErrors.status ?? null}>
            <Select
              id="status-value"
              value={newStatus}
              invalid={Boolean(statusErrors.status)}
              onChange={(e) => setNewStatus(e.target.value)}
            >
              <option value="">{t('common.selectOption')}</option>
              {SUBSCRIPTION_STATUSES.map((value) => (
                <option key={value} value={value}>
                  {t(`status.${value}`)}
                </option>
              ))}
            </Select>
          </FormField>
          <FormField
            label={t('transport.subscriptions.reasonOptional')}
            htmlFor="status-reason"
            error={statusErrors.reason ?? null}
          >
            <TextArea id="status-reason" value={statusReason} onChange={(e) => setStatusReason(e.target.value)} />
          </FormField>
        </div>
      </Modal>
      <Modal
        open={Boolean(qrTarget)}
        onClose={() => {
          setQrTarget(null);
          setQrResult(null);
        }}
        title={t('qr.issueTitle')}
        footer={
          <>
            <button
              type="button"
              className="btn-secondary"
              onClick={() => {
                setQrTarget(null);
                setQrResult(null);
              }}
              disabled={qrBusy}
            >
              {t('common.close')}
            </button>
            {!qrResult ? (
              <button type="button" className="btn-primary" onClick={confirmIssue} disabled={qrBusy}>
                {qrBusy ? t('common.submitting') : t('qr.issue')}
              </button>
            ) : (
              <>
                <button type="button" className="btn-secondary" onClick={confirmRevoke} disabled={qrBusy}>
                  {t('qr.revoke')}
                </button>
                <button type="button" className="btn-primary" onClick={confirmRotate} disabled={qrBusy}>
                  {t('qr.rotate')}
                </button>
              </>
            )}
          </>
        }
      >
        {!qrResult ? (
          <p className="text-sm text-gray-600">{t('qr.issueConfirm')}</p>
        ) : (
          <div className="flex flex-col items-center gap-3">
            <img
              src={qrResult.qrImageDataUrl}
              alt={t('qr.imageAlt')}
              width={240}
              height={240}
              className="rounded-lg border border-gray-200"
            />
            <p className="text-xs text-gray-500" dir="ltr">
              ref {qrResult.tokenPrefix}
            </p>
            <p className="rounded-lg bg-amber-50 px-3 py-2 text-center text-xs font-medium text-amber-800">
              {t('qr.oneTimeWarning')}
            </p>
            <p className="w-full break-all rounded-lg bg-gray-50 px-3 py-2 text-center font-mono text-xs text-gray-700" dir="ltr">
              {qrResult.rawToken}
            </p>
          </div>
        )}
      </Modal>
    </div>
  );
}
