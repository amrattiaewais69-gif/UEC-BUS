import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { AlertTriangle } from 'lucide-react';
import Modal from './Modal';
import { FormField, TextArea } from './FormField';

interface ConfirmDialogProps {
  open: boolean;
  title: string;
  message: string;
  confirmLabel?: string;
  cancelLabel?: string;
  danger?: boolean;
  loading?: boolean;
  /** When true the user must provide a non-empty reason before confirming. */
  requireReason?: boolean;
  reasonLabel?: string;
  reasonError?: string | null;
  onConfirm: (reason?: string) => void;
  onClose: () => void;
}

export function ConfirmDialog({
  open,
  title,
  message,
  confirmLabel,
  cancelLabel,
  danger,
  loading,
  requireReason,
  reasonLabel,
  reasonError,
  onConfirm,
  onClose,
}: ConfirmDialogProps) {
  const { t } = useTranslation();
  const [reason, setReason] = useState('');
  const [touched, setTouched] = useState(false);

  useEffect(() => {
    if (open) {
      setReason('');
      setTouched(false);
    }
  }, [open]);

  const trimmed = reason.trim();
  const localError = requireReason && touched && !trimmed ? t('common.required') : null;
  const canConfirm = !requireReason || trimmed.length > 0;

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={title}
      size="sm"
      footer={
        <>
          <button type="button" className="btn-secondary" onClick={onClose} disabled={loading}>
            {cancelLabel ?? t('common.cancel')}
          </button>
          <button
            type="button"
            className={danger ? 'btn-danger' : 'btn-primary'}
            disabled={loading || !canConfirm}
            onClick={() => {
              setTouched(true);
              if (!canConfirm) return;
              onConfirm(requireReason ? trimmed : undefined);
            }}
          >
            {loading ? t('common.submitting') : (confirmLabel ?? t('common.confirm'))}
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-4">
        <div className="flex items-start gap-3">
          <span
            className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-full ${
              danger ? 'bg-red-50 text-red-600' : 'bg-primary-50 text-primary-800'
            }`}
          >
            <AlertTriangle className="h-5 w-5" aria-hidden="true" />
          </span>
          <p className="text-sm text-gray-600">{message}</p>
        </div>
        {requireReason ? (
          <FormField
            label={reasonLabel ?? t('common.reason')}
            htmlFor="confirm-reason"
            required
            error={localError ?? reasonError ?? null}
          >
            <TextArea
              id="confirm-reason"
              value={reason}
              invalid={Boolean(localError ?? reasonError)}
              onChange={(e) => setReason(e.target.value)}
              onBlur={() => setTouched(true)}
            />
          </FormField>
        ) : null}
      </div>
    </Modal>
  );
}

export default ConfirmDialog;
