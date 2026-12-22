import { useState } from 'react';
import { Check, X } from 'lucide-react';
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
import { FormField, Select, TextArea } from '../components/FormField';
import { APPLICATION_STATUSES } from '../types';
import type { RouteStop, TransportApplication } from '../types';

export default function TransportApplicationsPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [sort, setSort] = useState('createdAt,desc');
  const [q, setQ] = useState('');
  const [status, setStatus] = useState('');
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<TransportApplication>(
    '/transport/applications',
    { page, size, sort, q, params: { status: status || undefined } },
  );

  const [approving, setApproving] = useState<TransportApplication | null>(null);
  const [approvePickup, setApprovePickup] = useState('');
  const [approveNotes, setApproveNotes] = useState('');
  const [approveErrors, setApproveErrors] = useState<Record<string, string>>({});
  const [rejecting, setRejecting] = useState<TransportApplication | null>(null);
  const [busy, setBusy] = useState(false);
  const [rejectError, setRejectError] = useState<string | null>(null);

  const stops = useSimpleList<RouteStop>(
    approving?.routeId ? `/routes/${approving.routeId}/stops` : null,
  );

  const openApprove = (application: TransportApplication) => {
    setApproving(application);
    setApprovePickup(application.pickupPointId ?? '');
    setApproveNotes('');
    setApproveErrors({});
  };

  const closeApprove = () => setApproving(null);

  const confirmApprove = async () => {
    if (!approving) return;
    setBusy(true);
    try {
      await api.post(`/transport/applications/${approving.id}/approve`, {
        pickupPointId: approvePickup || undefined,
        notes: approveNotes.trim() || undefined,
      });
      toast.success(t('transport.applications.approved'));
      setApproving(null);
      reload();
    } catch (err) {
      setApproveErrors(getServerFieldErrors(err));
      toast.error(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const confirmReject = async (reason?: string) => {
    if (!rejecting) return;
    if (!reason || !reason.trim()) {
      setRejectError(t('transport.applications.rejectReasonRequired'));
      return;
    }
    setBusy(true);
    setRejectError(null);
    try {
      await api.post(`/transport/applications/${rejecting.id}/reject`, { reason: reason.trim() });
      toast.success(t('transport.applications.rejected'));
      setRejecting(null);
      reload();
    } catch (err) {
      setRejectError(getErrorMessage(err));
      toast.error(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const columns: Column<TransportApplication>[] = [
    {
      key: 'applicant',
      header: t('transport.applications.applicant'),
      render: (row) => (
        <span className="font-medium text-gray-800">{row.applicantName ?? row.studentName ?? row.studentId ?? '—'}</span>
      ),
    },
    { key: 'route', header: t('fields.route'), render: (row) => row.routeName ?? row.routeId },
    { key: 'period', header: t('fields.period'), render: (row) => row.periodName ?? row.periodId },
    {
      key: 'pickup',
      header: t('fields.pickupPoint'),
      render: (row) =>
        row.customPickupRequested ? (
          <span className="text-amber-700">{t('transport.applications.customPickup')}</span>
        ) : (
          (row.pickupPointName ?? '—')
        ),
    },
    { key: 'createdAt', header: t('transport.applications.submitted'), sortKey: 'createdAt', render: (row) => <span dir="ltr">{row.createdAt ?? '—'}</span> },
    { key: 'status', header: t('common.status'), sortKey: 'status', render: (row) => <StatusBadge value={row.status} /> },
  ];

  const canDecide = (row: TransportApplication) =>
    row.status === 'PENDING_TRANSPORT_REVIEW' || row.status === 'WAITLISTED';

  return (
    <div>
      <PageHeader title={t('transport.applications.title')} subtitle={t('transport.applications.subtitle')} />

      <DataTable<TransportApplication>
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
              {APPLICATION_STATUSES.map((value) => (
                <option key={value} value={value}>
                  {t(`status.${value}`)}
                </option>
              ))}
            </select>
          </label>
        }
        rowActions={(row) =>
          canDecide(row) ? (
            <>
              <button
                type="button"
                className="rounded-lg p-1.5 text-green-600 hover:bg-green-50"
                onClick={() => openApprove(row)}
                aria-label={t('transport.applications.approve')}
                title={t('transport.applications.approve')}
              >
                <Check className="h-4 w-4" aria-hidden="true" />
              </button>
              <button
                type="button"
                className="rounded-lg p-1.5 text-red-600 hover:bg-red-50"
                onClick={() => {
                  setRejecting(row);
                  setRejectError(null);
                }}
                aria-label={t('transport.applications.reject')}
                title={t('transport.applications.reject')}
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </button>
            </>
          ) : (
            <span className="text-xs text-gray-400">—</span>
          )
        }
      />

      <Modal
        open={Boolean(approving)}
        onClose={closeApprove}
        title={t('transport.applications.approveTitle')}
        footer={
          <>
            <button type="button" className="btn-secondary" onClick={closeApprove} disabled={busy}>
              {t('common.cancel')}
            </button>
            <button type="button" className="btn-primary" onClick={confirmApprove} disabled={busy}>
              {busy ? t('common.submitting') : t('transport.applications.approve')}
            </button>
          </>
        }
      >
        <div className="flex flex-col gap-4">
          <p className="text-sm text-gray-600">
            <span className="font-medium text-gray-800">
              {approving?.applicantName ?? approving?.studentName ?? ''}
            </span>
            {' — '}
            {approving?.routeName ?? approving?.routeId}
          </p>
          <FormField
            label={t('fields.pickupPoint')}
            htmlFor="approve-pickup"
            error={approveErrors.pickupPointId ?? null}
          >
            <Select
              id="approve-pickup"
              value={approvePickup}
              invalid={Boolean(approveErrors.pickupPointId)}
              onChange={(e) => setApprovePickup(e.target.value)}
            >
              <option value="">{t('common.selectOption')}</option>
              {(stops.items ?? []).map((stop) => (
                <option key={stop.id} value={stop.id}>
                  {stop.sequence}. {stop.stopName}
                </option>
              ))}
            </Select>
          </FormField>
          <FormField label={t('transport.applications.approveNotes')} htmlFor="approve-notes">
            <TextArea id="approve-notes" value={approveNotes} onChange={(e) => setApproveNotes(e.target.value)} />
          </FormField>
        </div>
      </Modal>

      <ConfirmDialog
        open={Boolean(rejecting)}
        title={t('transport.applications.rejectTitle')}
        message={t('transport.applications.rejectReason')}
        danger
        loading={busy}
        requireReason
        reasonLabel={t('transport.applications.rejectReason')}
        reasonError={rejectError}
        confirmLabel={t('transport.applications.reject')}
        onConfirm={confirmReject}
        onClose={() => setRejecting(null)}
      />
    </div>
  );
}
