import { useState } from 'react';
import type { FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { KeyRound } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../contexts/AuthContext';
import { useToast } from '../contexts/ToastContext';
import { getErrorMessage } from '../api/client';
import { PageHeader } from '../components/PageHeader';
import { Card } from '../components/Card';
import { FormField, TextInput } from '../components/FormField';

export default function ChangePasswordPage() {
  const { t } = useTranslation();
  const { changePassword } = useAuth();
  const { success } = useToast();
  const navigate = useNavigate();

  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [confirm, setConfirm] = useState('');
  const [fieldErrors, setFieldErrors] = useState<{ current?: string; next?: string; confirm?: string }>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const errors: { current?: string; next?: string; confirm?: string } = {};
    if (!current) errors.current = t('auth.currentPasswordRequired');
    if (!next) errors.next = t('auth.passwordRequired');
    else if (next.length < 10) errors.next = t('auth.passwordTooShort');
    if (!confirm) errors.confirm = t('auth.passwordRequired');
    else if (next && confirm !== next) errors.confirm = t('auth.passwordMismatch');
    setFieldErrors(errors);
    setFormError(null);
    if (Object.keys(errors).length > 0) return;

    setLoading(true);
    try {
      await changePassword(current, next);
      success(t('auth.passwordChanged'));
      navigate('/', { replace: true });
    } catch (error) {
      setFormError(getErrorMessage(error));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="mx-auto w-full max-w-xl">
      <PageHeader title={t('auth.changePasswordTitle')} subtitle={t('auth.changePasswordSubtitle')} />
      <Card>
        <form className="flex flex-col gap-4 p-6" onSubmit={onSubmit} noValidate>
          {formError ? (
            <div role="alert" className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700">
              {formError}
            </div>
          ) : null}

          <FormField label={t('auth.currentPassword')} htmlFor="cp-current" required error={fieldErrors.current ?? null}>
            <div className="relative">
              <KeyRound
                className="pointer-events-none absolute start-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-400"
                aria-hidden="true"
              />
              <TextInput
                id="cp-current"
                type="password"
                autoComplete="current-password"
                dir="ltr"
                className="input-base ps-9"
                value={current}
                invalid={Boolean(fieldErrors.current)}
                onChange={(e) => setCurrent(e.target.value)}
              />
            </div>
          </FormField>

          <FormField label={t('auth.newPassword')} htmlFor="cp-next" required error={fieldErrors.next ?? null}>
            <TextInput
              id="cp-next"
              type="password"
              autoComplete="new-password"
              dir="ltr"
              className="input-base"
              value={next}
              invalid={Boolean(fieldErrors.next)}
              onChange={(e) => setNext(e.target.value)}
            />
          </FormField>

          <FormField label={t('auth.confirmPassword')} htmlFor="cp-confirm" required error={fieldErrors.confirm ?? null}>
            <TextInput
              id="cp-confirm"
              type="password"
              autoComplete="new-password"
              dir="ltr"
              className="input-base"
              value={confirm}
              invalid={Boolean(fieldErrors.confirm)}
              onChange={(e) => setConfirm(e.target.value)}
            />
          </FormField>

          <button type="submit" className="btn-primary mt-1 w-full py-2.5" disabled={loading}>
            {loading ? t('auth.changingPassword') : t('auth.changePasswordTitle')}
          </button>
        </form>
      </Card>
    </div>
  );
}
