import { useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { Lock, Mail } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { homePathFor, useAuth } from '../contexts/AuthContext';
import { getErrorMessage } from '../api/client';
import { FormField, TextInput } from '../components/FormField';

export default function LoginPage() {
  const { t } = useTranslation();
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const [email, setEmail] = useState(() => {
    try {
      return localStorage.getItem('utms.email') ?? '';
    } catch {
      return '';
    }
  });
  const [password, setPassword] = useState('');
  const [fieldErrors, setFieldErrors] = useState<{ email?: string; password?: string }>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const from = (location.state as { from?: string } | null)?.from;

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const nextErrors: { email?: string; password?: string } = {};
    if (!email.trim()) nextErrors.email = t('auth.emailRequired');
    if (!password) nextErrors.password = t('auth.passwordRequired');
    setFieldErrors(nextErrors);
    setFormError(null);
    if (Object.keys(nextErrors).length > 0) return;

    setLoading(true);
    try {
      const user = await login(email.trim(), password);
      navigate(from && from !== '/login' ? from : homePathFor(user), { replace: true });
    } catch (error) {
      setFormError(getErrorMessage(error));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-gray-50 px-4 py-10">
      <div className="w-full max-w-md">
        <div className="overflow-hidden rounded-2xl border border-gray-100 bg-white shadow-lg">
          <div className="border-b-4 border-gold-500 bg-navy px-6 py-8 text-center text-white">
            <span className="mx-auto flex h-16 items-center justify-center rounded-2xl bg-white px-4 py-2">
              <img src="/uec-logo-light.webp" alt="University of East Capital" className="h-12 w-auto object-contain" />
            </span>
            <h1 className="mt-4 text-xl font-bold">{t('auth.signInTitle')}</h1>
            <p className="mt-1 text-sm text-white/70">{t('auth.signInSubtitle')}</p>
          </div>

          <form className="flex flex-col gap-4 px-6 py-6" onSubmit={onSubmit} noValidate>
            {formError ? (
              <div role="alert" className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700">
                {formError}
              </div>
            ) : null}

            <FormField label={t('auth.email')} htmlFor="login-email" required error={fieldErrors.email ?? null}>
              <div className="relative">
                <Mail
                  className="pointer-events-none absolute start-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-400"
                  aria-hidden="true"
                />
                <TextInput
                  id="login-email"
                  type="email"
                  autoComplete="username"
                  dir="ltr"
                  className="input-base ps-9"
                  value={email}
                  invalid={Boolean(fieldErrors.email)}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="name@university.edu"
                />
              </div>
            </FormField>

            <FormField label={t('auth.password')} htmlFor="login-password" required error={fieldErrors.password ?? null}>
              <div className="relative">
                <Lock
                  className="pointer-events-none absolute start-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-400"
                  aria-hidden="true"
                />
                <TextInput
                  id="login-password"
                  type="password"
                  autoComplete="current-password"
                  dir="ltr"
                  className="input-base ps-9"
                  value={password}
                  invalid={Boolean(fieldErrors.password)}
                  onChange={(e) => setPassword(e.target.value)}
                />
              </div>
            </FormField>

            <button type="submit" className="btn-primary mt-1 w-full py-2.5" disabled={loading}>
              {loading ? t('auth.signingIn') : t('auth.signIn')}
            </button>

            <p className="text-center text-sm text-gray-500">
              {t('auth.noAccount')}{' '}
              <Link to="/register" className="font-semibold text-primary-700 hover:underline">
                {t('auth.register')}
              </Link>
            </p>

            <p className="text-center text-sm text-gray-500">
              <a
                href="/help/index.html"
                target="_blank"
                rel="noopener noreferrer"
                className="font-semibold text-primary-700 hover:underline"
              >
                {t('nav.userGuide')}
              </a>
            </p>
          </form>
        </div>

        <p className="mt-4 text-center text-xs text-gray-400">{t('common.appFullName')}</p>
      </div>
    </div>
  );
}
