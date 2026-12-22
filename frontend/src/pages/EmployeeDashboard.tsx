import { IdCard } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useResource, useSimpleList } from '../hooks/useData';
import { PageHeader } from '../components/PageHeader';
import { Card } from '../components/Card';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { StatusBadge } from '../components/StatusBadge';
import type { Employee } from '../types';

interface Ride {
  boardingId: string;
  tripId: string;
  routeCode: string;
  busNumber: string;
  direction: string;
  boardedAt: string;
}

export function EmployeeDashboard() {
  const { t } = useTranslation();
  const { data: profile, loading: profileLoading } = useResource<Employee>('/employees/me');
  const { items: rides, loading: ridesLoading } = useSimpleList<Ride>('/boarding/my-rides');

  return (
    <div>
      <PageHeader title={t('employee.dashboard.title')} subtitle={t('employee.dashboard.subtitle')} />
      <div className="grid gap-4 md:grid-cols-2">
        <Card>
          {profileLoading ? (
            <LoadingSpinner label={t('common.loading')} />
          ) : !profile ? (
            <EmptyState
              icon={<IdCard className="h-6 w-6" aria-hidden="true" />}
              title={t('employee.dashboard.empty')}
              description={t('employee.dashboard.emptyDescription')}
            />
          ) : (
            <div>
              <div className="flex items-start justify-between gap-3">
                <div className="min-w-0">
                  <p className="truncate text-base font-bold text-gray-900">{profile.fullName}</p>
                  <p className="mt-0.5 text-sm text-gray-500" dir="ltr">
                    {profile.employeeNumber}
                  </p>
                </div>
                <StatusBadge
                  value={profile.transportEligible && profile.active ? 'ACTIVE' : 'INACTIVE'}
                />
              </div>
              <dl className="mt-4 space-y-2 text-sm">
                <div className="flex justify-between gap-3">
                  <dt className="text-gray-500">{t('fields.department')}</dt>
                  <dd className="font-medium text-gray-800">
                    {profile.departmentName ?? profile.departmentId}
                  </dd>
                </div>
                <div className="flex justify-between gap-3">
                  <dt className="text-gray-500">{t('fields.email')}</dt>
                  <dd className="truncate font-medium text-gray-800" dir="ltr">
                    {profile.email}
                  </dd>
                </div>
                <div className="flex justify-between gap-3">
                  <dt className="text-gray-500">{t('employee.dashboard.eligibility')}</dt>
                  <dd className="font-medium text-gray-800">
                    {profile.transportEligible
                      ? t('employee.dashboard.eligible')
                      : t('employee.dashboard.notEligible')}
                  </dd>
                </div>
              </dl>
            </div>
          )}
        </Card>
        <Card>
          <h2 className="mb-2 text-sm font-semibold text-gray-700">{t('employee.dashboard.recentRides')}</h2>
          {ridesLoading ? (
            <LoadingSpinner label={t('common.loading')} />
          ) : rides.length === 0 ? (
            <EmptyState
              icon={<IdCard className="h-6 w-6" aria-hidden="true" />}
              title={t('employee.dashboard.noRides')}
              description={t('employee.dashboard.noRidesDescription')}
            />
          ) : (
            <ul className="max-h-[320px] divide-y divide-gray-50 overflow-y-auto">
              {rides.map((ride) => (
                <li key={ride.boardingId} className="flex items-center justify-between gap-3 py-2.5 text-sm">
                  <div className="min-w-0">
                    <p className="truncate font-medium text-gray-800">
                      <span dir="ltr">{ride.routeCode}</span> · <span dir="ltr">{ride.busNumber}</span>
                    </p>
                    <p className="truncate text-xs text-gray-400" dir="ltr">
                      {new Date(ride.boardedAt).toLocaleString([], {
                        dateStyle: 'medium',
                        timeStyle: 'short',
                      })}
                    </p>
                  </div>
                  <StatusBadge value={ride.direction} />
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>
    </div>
  );
}

export default EmployeeDashboard;
