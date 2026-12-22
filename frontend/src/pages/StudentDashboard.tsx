import { Link } from 'react-router-dom';
import { ArrowRight, CalendarCheck, IdCard, QrCode, UserRound } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { PageHeader } from '../components/PageHeader';
import { Card, StatCard } from '../components/Card';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { StatusBadge } from '../components/StatusBadge';
import { useResource, useSimpleList } from '../hooks/useData';
import type { Faculty, Student, Subscription, TransportApplication } from '../types';

function normalizeMany<T>(data: T[] | T | null): T[] {
  if (!data) return [];
  return Array.isArray(data) ? data : [data];
}

export default function StudentDashboard() {
  const { t } = useTranslation();

  const profile = useResource<Student>('/students/me');
  const subscriptions = useResource<Subscription[] | Subscription>('/subscriptions/me');
  const applications = useResource<TransportApplication[] | TransportApplication>(
    '/transport/applications/me',
  );
  const faculties = useSimpleList<Faculty>('/faculties?page=0&size=500');

  const loading = profile.loading || subscriptions.loading || applications.loading;
  const error = profile.error ?? subscriptions.error ?? applications.error;

  const student = profile.data;
  const latestSub = normalizeMany<Subscription>(subscriptions.data)[0] ?? null;
  const latestApp = normalizeMany<TransportApplication>(applications.data)[0] ?? null;
  const facultyName = student
    ? faculties.items.find((faculty) => faculty.id === student.facultyId)?.name ?? student.facultyId
    : '';

  if (loading) return <LoadingSpinner label={t('common.loading')} />;

  return (
    <div>
      <PageHeader
        title={t('student.dashboard.title')}
        subtitle={t('student.dashboard.subtitle')}
        actions={
          <Link to="/student/application" className="btn-primary">
            {t('student.dashboard.applyNow')}
            <ArrowRight className="h-4 w-4 rtl:rotate-180" aria-hidden="true" />
          </Link>
        }
      />

      {error ? (
        <p role="alert" className="mb-4 rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700">
          {error}
        </p>
      ) : null}

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard
          label={t('student.dashboard.profileCard')}
          value={student?.fullName ?? '—'}
          hint={student?.studentNumber}
          icon={<UserRound className="h-5 w-5" aria-hidden="true" />}
        />
        <StatCard
          label={t('student.dashboard.subscriptionCard')}
          value={latestSub ? <StatusBadge value={latestSub.status} /> : t('common.no')}
          hint={latestSub?.routeName ?? latestSub?.periodName ?? undefined}
          tone={latestSub ? 'green' : 'slate'}
          icon={<CalendarCheck className="h-5 w-5" aria-hidden="true" />}
        />
        <StatCard
          label={t('student.dashboard.applicationCard')}
          value={latestApp ? <StatusBadge value={latestApp.status} /> : t('common.no')}
          hint={latestApp?.routeName ?? undefined}
          tone={latestApp ? 'primary' : 'slate'}
          icon={<IdCard className="h-5 w-5" aria-hidden="true" />}
        />
        <StatCard
          label={t('student.dashboard.qrCard')}
          value={<span className="text-base font-semibold text-gray-400">{t('student.dashboard.qrPlaceholder')}</span>}
          tone="slate"
          icon={<QrCode className="h-5 w-5" aria-hidden="true" />}
        />
      </div>

      <div className="mt-6 grid gap-4 lg:grid-cols-3">
        <Card title={t('student.dashboard.profileCard')} className="lg:col-span-1">
          {student ? (
            <dl className="divide-y divide-gray-50 text-sm">
              <div className="flex items-center justify-between gap-3 py-2">
                <dt className="text-gray-500">{t('fields.fullName')}</dt>
                <dd className="font-medium text-gray-800">{student.fullName}</dd>
              </div>
              <div className="flex items-center justify-between gap-3 py-2">
                <dt className="text-gray-500">{t('fields.studentNumber')}</dt>
                <dd className="font-medium text-gray-800" dir="ltr">
                  {student.studentNumber}
                </dd>
              </div>
              <div className="flex items-center justify-between gap-3 py-2">
                <dt className="text-gray-500">{t('fields.faculty')}</dt>
                <dd className="font-medium text-gray-800">{facultyName}</dd>
              </div>
              <div className="flex items-center justify-between gap-3 py-2">
                <dt className="text-gray-500">{t('fields.mobile')}</dt>
                <dd className="font-medium text-gray-800" dir="ltr">
                  {student.mobile || '—'}
                </dd>
              </div>
              <div className="flex items-center justify-between gap-3 py-2">
                <dt className="text-gray-500">{t('fields.email')}</dt>
                <dd className="truncate font-medium text-gray-800" dir="ltr">
                  {student.email}
                </dd>
              </div>
            </dl>
          ) : (
            <EmptyState title={t('common.noDataTitle')} description={t('common.noDataDescription')} />
          )}
        </Card>

        <Card
          title={t('student.dashboard.subscriptionCard')}
          className="lg:col-span-1"
          actions={
            <Link to="/student/subscriptions" className="text-xs font-medium text-primary-600 hover:underline">
              {t('student.dashboard.viewSubscriptions')}
            </Link>
          }
        >
          {latestSub ? (
            <dl className="divide-y divide-gray-50 text-sm">
              <div className="flex items-center justify-between gap-3 py-2">
                <dt className="text-gray-500">{t('fields.status')}</dt>
                <dd>
                  <StatusBadge value={latestSub.status} />
                </dd>
              </div>
              <div className="flex items-center justify-between gap-3 py-2">
                <dt className="text-gray-500">{t('fields.route')}</dt>
                <dd className="font-medium text-gray-800">{latestSub.routeName ?? '—'}</dd>
              </div>
              <div className="flex items-center justify-between gap-3 py-2">
                <dt className="text-gray-500">{t('fields.period')}</dt>
                <dd className="font-medium text-gray-800">{latestSub.periodName ?? '—'}</dd>
              </div>
              <div className="flex items-center justify-between gap-3 py-2">
                <dt className="text-gray-500">{t('student.dashboard.bus')}</dt>
                <dd className="font-medium text-gray-800">{latestSub.busNumber ?? '—'}</dd>
              </div>
              <div className="flex items-center justify-between gap-3 py-2">
                <dt className="text-gray-500">{t('student.dashboard.pickupPoint')}</dt>
                <dd className="font-medium text-gray-800">{latestSub.pickupPointName ?? '—'}</dd>
              </div>
              <div className="flex items-center justify-between gap-3 py-2">
                <dt className="text-gray-500">{t('student.dashboard.seat')}</dt>
                <dd className="font-medium text-gray-800">{latestSub.seatNumber ?? '—'}</dd>
              </div>
            </dl>
          ) : (
            <EmptyState
              title={t('student.dashboard.noSubscription')}
              description={t('student.dashboard.noSubscriptionDescription')}
              action={
                <Link to="/student/application" className="btn-primary">
                  {t('student.dashboard.applyNow')}
                </Link>
              }
            />
          )}
        </Card>

        <Card title={t('student.dashboard.qrCard')} className="lg:col-span-1">
          <div className="flex flex-col items-center justify-center gap-3 rounded-xl border-2 border-dashed border-gray-200 px-4 py-8 text-center">
            <QrCode className="h-16 w-16 text-gray-300" aria-hidden="true" />
            <p className="text-sm font-semibold text-gray-500">{t('student.dashboard.qrPlaceholder')}</p>
            <p className="max-w-xs text-xs text-gray-400">{t('student.dashboard.qrHint')}</p>
          </div>
        </Card>
      </div>
    </div>
  );
}
