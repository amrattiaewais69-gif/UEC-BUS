import { useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { GraduationCap } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { homePathFor, useAuth } from '../contexts/AuthContext';
import { getErrorMessage, getServerFieldErrors } from '../api/client';
import { useSimpleList } from '../hooks/useData';
import { FormField, Select, TextInput } from '../components/FormField';
import type { Faculty } from '../types';

export default function RegisterPage() {
  const { t } = useTranslation();
  const { register } = useAuth();
  const navigate = useNavigate();

  const { items: faculties, loading: facultiesLoading } = useSimpleList<Faculty>(
    '/faculties?size=200',
  );

  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [studentNumber, setStudentNumber] = useState('');
  const [facultyId, setFacultyId] = useState('');
  const [mobile, setMobile] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const set = (key: string, value: string) => {
    const setters: Record<string, (v: string) => void> = {
      fullName: setFullName,
      email: setEmail,
      password: setPassword,
      confirm: setConfirm,
      studentNumber: setStudentNumber,
      facultyId: setFacultyId,
      mobile: setMobile,
    };
    setters[key](value);
    setFieldErrors((prev) => {
      if (!prev[key]) return prev;
      const next = { ...prev };
      delete next[key];
      return next;
    });
  };

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const next: Record<string, string> = {};
    if (!fullName.trim()) next.fullName = t('auth.fullNameRequired');
    if (!email.trim()) next.email = t('auth.emailRequired');
    if (password.length < 10) next.password = t('auth.passwordTooShort');
    if (confirm !== password) next.confirm = t('auth.passwordMismatch');
    if (!studentNumber.trim()) next.studentNumber = t('auth.studentNumberRequired');
    if (!facultyId) next.facultyId = t('auth.facultyRequired');
    setFieldErrors(next);
    setFormError(null);
    if (Object.keys(next).length > 0) return;

    setLoading(true);
    try {
      const user = await register({
        email: email.trim(),
        password,
        fullName: fullName.trim(),
        studentNumber: studentNumber.trim(),
        facultyId,
        mobile: mobile.trim() || undefined,
      });
      navigate(homePathFor(user), { replace: true });
    } catch (error) {
      setFieldErrors(getServerFieldErrors(error));
      setFormError(getErrorMessage(error));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-gray-50 px-4 py-10">
      <div className="w-full max-w-lg">
        <div className="overflow-hidden rounded-2xl border border-gray-100 bg-white shadow-lg">
          <div className="border-b-4 border-gold-500 bg-navy px-6 py-8 text-center text-white">
            <span className="mx-auto flex h-16 items-center justify-center rounded-2xl bg-white px-4 py-2">
              <img src="/uec-logo-light.webp" alt="University of East Capital" className="h-12 w-auto object-contain" />
            </span>
            <h1 className="mt-4 text-xl font-bold">{t('auth.registerTitle')}</h1>
            <p className="mt-1 text-sm text-white/70">{t('auth.registerSubtitle')}</p>
          </div>

          <form className="grid gap-4 px-6 py-6 sm:grid-cols-2" onSubmit={onSubmit} noValidate>
            {formError ? (
              <div
                role="alert"
                className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700 sm:col-span-2"
              >
                {formError}
              </div>
            ) : null}

            <FormField
              label={t('auth.fullName')}
              htmlFor="reg-name"
              required
              error={fieldErrors.fullName ?? null}
              className="sm:col-span-2"
            >
              <TextInput
                id="reg-name"
                autoComplete="name"
                value={fullName}
                invalid={Boolean(fieldErrors.fullName)}
                onChange={(e) => set('fullName', e.target.value)}
              />
            </FormField>

            <FormField
              label={t('auth.email')}
              htmlFor="reg-email"
              required
              error={fieldErrors.email ?? null}
            >
              <TextInput
                id="reg-email"
                type="email"
                autoComplete="username"
                dir="ltr"
                placeholder="name@uec.edu.eg"
                value={email}
                invalid={Boolean(fieldErrors.email)}
                onChange={(e) => set('email', e.target.value)}
              />
            </FormField>

            <FormField
              label={t('fields.studentNumber')}
              htmlFor="reg-number"
              required
              error={fieldErrors.studentNumber ?? null}
            >
              <TextInput
                id="reg-number"
                dir="ltr"
                value={studentNumber}
                invalid={Boolean(fieldErrors.studentNumber)}
                onChange={(e) => set('studentNumber', e.target.value)}
              />
            </FormField>

            <FormField
              label={t('auth.password')}
              htmlFor="reg-password"
              required
              error={fieldErrors.password ?? null}
            >
              <TextInput
                id="reg-password"
                type="password"
                autoComplete="new-password"
                dir="ltr"
                value={password}
                invalid={Boolean(fieldErrors.password)}
                onChange={(e) => set('password', e.target.value)}
              />
            </FormField>

            <FormField
              label={t('auth.confirmPassword')}
              htmlFor="reg-confirm"
              required
              error={fieldErrors.confirm ?? null}
            >
              <TextInput
                id="reg-confirm"
                type="password"
                autoComplete="new-password"
                dir="ltr"
                value={confirm}
                invalid={Boolean(fieldErrors.confirm)}
                onChange={(e) => set('confirm', e.target.value)}
              />
            </FormField>

            <FormField
              label={t('fields.faculty')}
              htmlFor="reg-faculty"
              required
              error={fieldErrors.facultyId ?? null}
            >
              <Select
                id="reg-faculty"
                value={facultyId}
                disabled={facultiesLoading}
                onChange={(e) => set('facultyId', e.target.value)}
              >
                <option value="">{t('common.selectOption')}</option>
                {faculties.map((f) => (
                  <option key={f.id} value={f.id}>
                    {f.name}
                  </option>
                ))}
              </Select>
            </FormField>

            <FormField label={t('fields.mobile')} htmlFor="reg-mobile">
              <TextInput
                id="reg-mobile"
                type="tel"
                autoComplete="tel"
                dir="ltr"
                value={mobile}
                onChange={(e) => set('mobile', e.target.value)}
              />
            </FormField>

            <p className="flex items-start gap-2 text-xs text-gray-500 sm:col-span-2">
              <GraduationCap className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              {t('auth.registerHint')}
            </p>

            <button type="submit" className="btn-primary w-full py-2.5 sm:col-span-2" disabled={loading}>
              {loading ? t('auth.registering') : t('auth.register')}
            </button>
          </form>
        </div>

        <p className="mt-4 text-center text-sm text-gray-500">
          {t('auth.haveAccount')}{' '}
          <Link to="/login" className="font-semibold text-primary-700 hover:underline">
            {t('auth.signIn')}
          </Link>
        </p>
      </div>
    </div>
  );
}
