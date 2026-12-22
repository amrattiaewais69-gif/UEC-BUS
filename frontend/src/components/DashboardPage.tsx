import { useTranslation } from 'react-i18next';
import { Link } from 'react-router-dom';
import {
  Bus,
  CalendarCheck,
  ClipboardList,
  CreditCard,
  Gauge,
  GraduationCap,
  Armchair,
  UserRound,
  Wallet,
  UsersRound,
  Ticket,
  ArrowUpRight,
} from 'lucide-react';
import type { LucideIcon } from 'lucide-react';
import { useAuth } from '../contexts/AuthContext';
import type { RoleName } from '../types';
import { PageHeader } from '../components/PageHeader';
import { StatCard } from '../components/Card';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { useResource } from '../hooks/useData';
import type { DashboardSummary } from '../types';

interface StatDef {
  key: keyof DashboardSummary;
  labelKey: string;
  icon: LucideIcon;
  tone?: 'primary' | 'green' | 'amber' | 'red' | 'slate';
  /** Where the card navigates; omitted = not clickable. */
  to?: string;
  /** Roles allowed to follow the link (page guards); others see a plain card. */
  roles?: RoleName[];
}

const TRANSPORT: RoleName[] = [
  'SUPER_ADMIN',
  'TRANSPORT_MANAGER',
  'TRANSPORT_SUPERVISOR',
  'BUS_SUPERVISOR',
  'ICT_ADMIN',
];

const statDefs: StatDef[] = [
  { key: 'totalBuses', labelKey: 'stats.totalBuses', icon: Bus, to: '/transport/buses', roles: TRANSPORT },
  { key: 'activeBuses', labelKey: 'stats.activeBuses', icon: Bus, tone: 'green', to: '/transport/buses', roles: TRANSPORT },
  { key: 'tripsToday', labelKey: 'stats.tripsToday', icon: Gauge, tone: 'primary', to: '/transport/trips', roles: TRANSPORT },
  { key: 'boardingToday', labelKey: 'stats.boardingToday', icon: Ticket, tone: 'primary', to: '/transport/trips', roles: TRANSPORT },
  { key: 'activeSubscriptions', labelKey: 'stats.activeSubscriptions', icon: CalendarCheck, tone: 'green', to: '/transport/subscriptions', roles: TRANSPORT },
  { key: 'studentsSubscribed', labelKey: 'stats.studentsSubscribed', icon: GraduationCap, to: '/transport/students', roles: TRANSPORT },
  { key: 'employeesRiding', labelKey: 'stats.employeesRiding', icon: UserRound, to: '/transport/employees', roles: TRANSPORT },
  { key: 'waitingListSize', labelKey: 'stats.waitingList', icon: UsersRound, tone: 'amber', to: '/transport/waiting-list', roles: TRANSPORT },
  { key: 'occupiedSeats', labelKey: 'stats.occupiedSeats', icon: Armchair, tone: 'primary', to: '/transport/subscriptions', roles: TRANSPORT },
  { key: 'availableSeats', labelKey: 'stats.availableSeats', icon: Armchair, tone: 'green', to: '/transport/buses', roles: TRANSPORT },
  { key: 'pendingApplications', labelKey: 'stats.pendingApplications', icon: ClipboardList, tone: 'amber', to: '/transport/applications', roles: TRANSPORT },
  { key: 'pendingPayments', labelKey: 'stats.pendingPayments', icon: CreditCard, tone: 'amber', to: '/accounting/payments', roles: ['SUPER_ADMIN', 'ACCOUNTING'] },
];

interface DashboardPageProps {
  title: string;
  subtitle: string;
}

export function DashboardPage({ title, subtitle }: DashboardPageProps) {
  const { t } = useTranslation();
  const { user } = useAuth();
  const { data, loading, error, reload } = useResource<DashboardSummary>('/dashboard/summary');
  const userRoles = user?.roles ?? [];

  return (
    <div>
      <PageHeader
        title={title}
        subtitle={subtitle}
        actions={
          <button type="button" className="btn-secondary" onClick={reload}>
            {t('common.refresh')}
          </button>
        }
      />

      {loading ? (
        <LoadingSpinner label={t('common.loading')} />
      ) : error ? (
        <div className="rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700" role="alert">
          <p>{error}</p>
          <button type="button" className="btn-secondary mt-3" onClick={reload}>
            {t('common.retry')}
          </button>
        </div>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3 2xl:grid-cols-4">
          {statDefs.map((def) => {
            const Icon = def.icon;
            const clickable =
              def.to !== undefined &&
              (def.roles === undefined || def.roles.some((role) => userRoles.includes(role)));
            const card = (
              <StatCard
                key={def.key}
                label={t(def.labelKey)}
                value={data ? data[def.key] : 0}
                tone={def.tone}
                icon={<Icon className="h-5 w-5" aria-hidden="true" />}
              />
            );
            if (!clickable) return card;
            return (
              <Link
                key={def.key}
                to={def.to as string}
                className="group relative block rounded-xl transition duration-150 hover:-translate-y-0.5 hover:shadow-md focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary-600 focus-visible:ring-offset-2"
                aria-label={t(def.labelKey)}
              >
                {card}
                <ArrowUpRight
                  className="absolute end-3 top-3 h-4 w-4 text-gray-300 opacity-0 transition group-hover:text-primary-600 group-hover:opacity-100"
                  aria-hidden="true"
                />
              </Link>
            );
          })}
        </div>
      )}

      <div className="mt-6 grid gap-4 sm:grid-cols-2">
        <div className="card flex items-center gap-4 p-5">
          <div className="flex h-11 w-11 items-center justify-center rounded-lg bg-green-50 text-green-700">
            <Armchair className="h-5 w-5" aria-hidden="true" />
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wide text-gray-500">{t('stats.availableSeats')}</p>
            <p className="text-lg font-semibold text-gray-800">
              {data ? `${data.occupiedSeats} / ${data.occupiedSeats + data.availableSeats}` : '—'}
            </p>
          </div>
        </div>
        <div className="card flex items-center gap-4 p-5">
          <div className="flex h-11 w-11 items-center justify-center rounded-lg bg-primary-50 text-primary-800">
            <Wallet className="h-5 w-5" aria-hidden="true" />
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wide text-gray-500">{t('stats.pendingPayments')}</p>
            <p className="text-lg font-semibold text-gray-800">{data ? data.pendingPayments : '—'}</p>
          </div>
        </div>
      </div>
    </div>
  );
}

export default DashboardPage;
