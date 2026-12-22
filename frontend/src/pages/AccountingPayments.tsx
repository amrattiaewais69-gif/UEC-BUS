import { useState } from 'react';
import { Check, Eye, X } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage, getServerFieldErrors } from '../api/client';
import { usePagedList, useResource } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { PageHeader } from '../components/PageHeader';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { Modal } from '../components/Modal';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { StatusBadge } from '../components/StatusBadge';
import { FormField, TextArea, TextInput } from '../components/FormField';
import { PAYMENT_STATUSES } from '../types';
import type { Payment } from '../types';

export default function AccountingPaymentsPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [sort, setSort] = useState('createdAt,desc');
  const [q, setQ] = useState('');
  const [status, setStatus] = useState('');
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<Payment>('/payments', {
    page,
    size,
    sort,
    q,
    params: { status: status || undefined },
  });

  const [viewing, setViewing] = useState<Payment | null>(null);
  const detail = useResource<Payment>(viewing ? `/payments/${viewing.id}` : null);

  const [confirming, setConfirming] = useState<Payment | null>(null);
  const [amount, setAmount] = useState('');
  const [reference, setReference] = useState('');
  const [notes, setNotes] = useState('');
  const [confirmErrors, setConfirmErrors] = useState<Record<string, string>>({});

  const [rejecting, setRejecting] = useState<Payment | null>(null);
  const [rejectError, setRejectError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const openConfirm = (payment: Payment) => {
    setConfirming(payment);
    setAmount(String(payment.amount ?? ''));
    setReference(payment.reference ?? '');
    setNotes('');
    setConfirmErrors({});
  };

  const submitConfirm = async () => {
    if (!confirming) return;
    const parsed = Number(amount);
    if (!amount || Number.isNaN(parsed)) {
      setConfirmErrors({ amount: t('accounting.payments.amountRequired') });
      return;
    }
    setBusy(true);
    try {
      await api.post(`/payments/${confirming.id}/confirm`, {
        amount: parsed,
        reference: reference.trim() || undefined,
        notes: notes.trim() || undefined,
      });
      toast.success(t('accounting.payments.confirmed'));
      setConfirming(null);
      reload();
    } catch (err) {
      setConfirmErrors(getServerFieldErrors(err));
      toast.error(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const submitReject = async (reason?: string) => {
    if (!rejecting) return;
    if (!reason || !reason.trim()) {
      setRejectError(t('accounting.payments.notesRequired'));
      return;
    }
    setBusy(true);
    setRejectError(null);
    try {
      await api.post(`/payments/${rejecting.id}/reject`, { notes: reason.trim() });
      toast.success(t('accounting.payments.rejected'));
      setRejecting(null);
      reload();
    } catch (err) {
      setRejectError(getErrorMessage(err));
      toast.error(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const columns: Column<Payment>[] = [
    {
      key: 'payer',
      header: t('accounting.payments.payer'),
      render: (row) => (
        <span className="font-medium text-gray-800">{row.payerName ?? row.studentName ?? row.studentId ?? '—'}</span>
      ),
    },
    {
      key: 'amount',
      header: t('fields.amount'),
      sortKey: 'amount',
      align: 'end',
      render: (row) => (
        <span dir="ltr" className="font-semibold text-gray-800">
          {row.amount} {row.currency ?? ''}
        </span>
      ),
    },
    { key: 'reference', header: t('accounting.payments.referenceLabel'), render: (row) => <span dir="ltr">{row.reference ?? '—'}</span> },
    { key: 'createdAt', header: t('common.createdAt'), sortKey: 'createdAt', render: (row) => <span dir="ltr">{row.createdAt ?? '—'}</span> },
    { key: 'status', header: t('common.status'), sortKey: 'status', render: (row) => <StatusBadge value={row.status} /> },
  ];

  const canDecide = (row: Payment) => row.status === 'UNVERIFIED';

  const detailData = detail.data;

  return (
    <div>
      <PageHeader title={t('accounting.payments.title')} subtitle={t('accounting.payments.subtitle')} />

      <DataTable<Payment>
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
              {PAYMENT_STATUSES.map((value) => (
                <option key={value} value={value}>
                  {t(`status.${value}`)}
                </option>
              ))}
            </select>
          </label>
        }
        rowActions={(row) => (
          <>
            <button
              type="button"
              className="rounded-lg p-1.5 text-gray-400 hover:bg-gray-100 hover:text-gray-700"
              onClick={() => setViewing(row)}
              aria-label={t('common.search')}
              title={t('common.search')}
            >
              <Eye className="h-4 w-4" aria-hidden="true" />
            </button>
            {canDecide(row) ? (
              <>
                <button
                  type="button"
                  className="rounded-lg p-1.5 text-green-600 hover:bg-green-50"
                  onClick={() => openConfirm(row)}
                  aria-label={t('accounting.payments.confirm')}
                  title={t('accounting.payments.confirm')}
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
                  aria-label={t('accounting.payments.reject')}
                  title={t('accounting.payments.reject')}
                >
                  <X className="h-4 w-4" aria-hidden="true" />
                </button>
              </>
            ) : null}
          </>
        )}
      />

      <Modal
        open={Boolean(viewing)}
        onClose={() => setViewing(null)}
        title={t('accounting.payments.title')}
        footer={
          <button type="button" className="btn-secondary" onClick={() => setViewing(null)}>
            {t('common.close')}
          </button>
        }
      >
        {detail.loading ? (
          <p className="text-sm text-gray-500">{t('common.loading')}</p>
        ) : detailData ? (
          <dl className="divide-y divide-gray-50 text-sm">
            <div className="flex items-center justify-between gap-3 py-2">
              <dt className="text-gray-500">{t('accounting.payments.payer')}</dt>
              <dd className="font-medium text-gray-800">
                {detailData.payerName ?? detailData.studentName ?? detailData.studentId ?? '—'}
              </dd>
            </div>
            <div className="flex items-center justify-between gap-3 py-2">
              <dt className="text-gray-500">{t('fields.amount')}</dt>
              <dd className="font-semibold text-gray-800" dir="ltr">
                {detailData.amount} {detailData.currency ?? ''}
              </dd>
            </div>
            <div className="flex items-center justify-between gap-3 py-2">
              <dt className="text-gray-500">{t('accounting.payments.referenceLabel')}</dt>
              <dd className="font-medium text-gray-800" dir="ltr">
                {detailData.reference ?? '—'}
              </dd>
            </div>
            <div className="flex items-center justify-between gap-3 py-2">
              <dt className="text-gray-500">{t('common.status')}</dt>
              <dd>
                <StatusBadge value={detailData.status} />
              </dd>
            </div>
            <div className="flex items-start justify-between gap-3 py-2">
              <dt className="text-gray-500">{t('common.notes')}</dt>
              <dd className="max-w-[60%] text-end font-medium text-gray-800">{detailData.notes ?? '—'}</dd>
            </div>
          </dl>
        ) : (
          <p className="text-sm text-gray-500">{t('common.noDataTitle')}</p>
        )}
      </Modal>

      <Modal
        open={Boolean(confirming)}
        onClose={() => setConfirming(null)}
        title={t('accounting.payments.confirmTitle')}
        footer={
          <>
            <button type="button" className="btn-secondary" onClick={() => setConfirming(null)} disabled={busy}>
              {t('common.cancel')}
            </button>
            <button type="button" className="btn-primary" onClick={submitConfirm} disabled={busy}>
              {busy ? t('common.submitting') : t('accounting.payments.confirm')}
            </button>
          </>
        }
      >
        <div className="flex flex-col gap-4">
          {confirming && confirming.expectedAmount != null ? (
            <p className="rounded-lg bg-primary-50 px-3 py-2 text-sm text-primary-900" role="status">
              {t('accounting.payments.expectedAmount')}{' '}
              <strong dir="ltr">
                {confirming.expectedAmount} {confirming.currency ?? 'EGP'}
              </strong>
              {' · '}
              {t('accounting.payments.mismatchHint')}
            </p>
          ) : null}
          <FormField
            label={t('fields.amount')}
            htmlFor="payment-amount"
            required
            error={confirmErrors.amount ?? null}
          >
            <TextInput
              id="payment-amount"
              type="number"
              min={0}
              step="0.01"
              dir="ltr"
              value={amount}
              invalid={Boolean(confirmErrors.amount)}
              onChange={(e) => setAmount(e.target.value)}
            />
          </FormField>
          <FormField
            label={t('accounting.payments.referenceLabel')}
            htmlFor="payment-reference"
            error={confirmErrors.reference ?? null}
          >
            <TextInput
              id="payment-reference"
              dir="ltr"
              value={reference}
              invalid={Boolean(confirmErrors.reference)}
              onChange={(e) => setReference(e.target.value)}
            />
          </FormField>
          <FormField label={t('common.notes')} htmlFor="payment-notes" error={confirmErrors.notes ?? null}>
            <TextArea id="payment-notes" value={notes} onChange={(e) => setNotes(e.target.value)} />
          </FormField>
        </div>
      </Modal>

      <ConfirmDialog
        open={Boolean(rejecting)}
        title={t('accounting.payments.rejectTitle')}
        message={t('accounting.payments.notesRequired')}
        danger
        loading={busy}
        requireReason
        reasonLabel={t('common.notes')}
        reasonError={rejectError}
        confirmLabel={t('accounting.payments.reject')}
        onConfirm={submitReject}
        onClose={() => setRejecting(null)}
      />
    </div>
  );
}
