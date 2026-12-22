import { useMemo } from 'react';
import { NavLink } from 'react-router-dom';
import {
  Bus,
  Building2,
  BarChart3,
  FileUp,
  CalendarRange,
  ClipboardList,
  CreditCard,
  Gauge,
  GraduationCap,
  Route as RouteIcon,
  QrCode,
  ScanLine,
  Navigation,
  Radar,
  ScrollText,
  BookOpen,
  Settings,
  Users,
  UsersRound,
  Wallet,
  Wrench,
  IdCard,
  ListOrdered,
} from 'lucide-react';
import type { LucideIcon } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../contexts/AuthContext';
import type { RoleName } from '../types';

interface NavItem {
  to: string;
  labelKey: string;
  icon: LucideIcon;
  roles: RoleName[];
  end?: boolean;
}

interface NavSection {
  titleKey: string;
  items: NavItem[];
}

const TRANSPORT_ROLES: RoleName[] = [
  'SUPER_ADMIN',
  'TRANSPORT_MANAGER',
  'TRANSPORT_SUPERVISOR',
  'BUS_SUPERVISOR',
  'ICT_ADMIN',
];
const REPORT_ROLES: RoleName[] = [
  'SUPER_ADMIN',
  'TRANSPORT_MANAGER',
  'TRANSPORT_SUPERVISOR',
  'BUS_SUPERVISOR',
];
const IMPORT_ROLES: RoleName[] = ['SUPER_ADMIN', 'TRANSPORT_MANAGER', 'TRANSPORT_SUPERVISOR'];
const ACCOUNTING_ROLES: RoleName[] = ['SUPER_ADMIN', 'ACCOUNTING'];
const ADMIN_ROLES: RoleName[] = ['SUPER_ADMIN', 'ICT_ADMIN'];

export const navSections: NavSection[] = [
  {
    titleKey: 'nav.sectionTransport',
    items: [
      { to: '/transport/dashboard', labelKey: 'nav.dashboard', icon: Gauge, roles: TRANSPORT_ROLES, end: true },
      { to: '/transport/routes', labelKey: 'nav.routes', icon: RouteIcon, roles: TRANSPORT_ROLES },
      { to: '/transport/reference', labelKey: 'nav.reference', icon: Building2, roles: TRANSPORT_ROLES },
      { to: '/transport/buses', labelKey: 'nav.buses', icon: Bus, roles: TRANSPORT_ROLES },
      { to: '/transport/drivers', labelKey: 'nav.drivers', icon: Wrench, roles: TRANSPORT_ROLES },
      { to: '/transport/students', labelKey: 'nav.students', icon: GraduationCap, roles: TRANSPORT_ROLES },
      { to: '/transport/employees', labelKey: 'nav.employees', icon: Building2, roles: TRANSPORT_ROLES },
      { to: '/transport/periods', labelKey: 'nav.periods', icon: CalendarRange, roles: TRANSPORT_ROLES },
      { to: '/transport/applications', labelKey: 'nav.applications', icon: ClipboardList, roles: TRANSPORT_ROLES },
      { to: '/transport/subscriptions', labelKey: 'nav.subscriptions', icon: UsersRound, roles: TRANSPORT_ROLES },
      { to: '/transport/trips', labelKey: 'nav.trips', icon: CalendarRange, roles: TRANSPORT_ROLES },
      { to: '/transport/reports', labelKey: 'nav.reports', icon: BarChart3, roles: REPORT_ROLES },
      { to: '/transport/import', labelKey: 'nav.import', icon: FileUp, roles: IMPORT_ROLES },
      { to: '/transport/operations', labelKey: 'nav.operations', icon: Radar, roles: TRANSPORT_ROLES },
      { to: '/transport/fees', labelKey: 'nav.fees', icon: Wallet, roles: TRANSPORT_ROLES },
      { to: '/transport/waiting-list', labelKey: 'nav.waitingList', icon: ListOrdered, roles: TRANSPORT_ROLES },
    ],
  },
  {
    titleKey: 'nav.sectionAccounting',
    items: [
      { to: '/accounting/payments', labelKey: 'nav.payments', icon: CreditCard, roles: ACCOUNTING_ROLES, end: true },
      { to: '/accounting/students', labelKey: 'nav.students', icon: GraduationCap, roles: ACCOUNTING_ROLES },
    ],
  },
  {
    titleKey: 'nav.sectionAdministration',
    items: [
      { to: '/admin/dashboard', labelKey: 'nav.dashboard', icon: Gauge, roles: ADMIN_ROLES, end: true },
      { to: '/admin/users', labelKey: 'nav.users', icon: Users, roles: ADMIN_ROLES },
      { to: '/admin/audit', labelKey: 'nav.audit', icon: ScrollText, roles: ADMIN_ROLES },
      { to: '/admin/settings', labelKey: 'nav.settings', icon: Settings, roles: ADMIN_ROLES },
    ],
  },
  {
    titleKey: 'nav.sectionStudent',
    items: [
      { to: '/student/dashboard', labelKey: 'nav.dashboard', icon: Gauge, roles: ['STUDENT'], end: true },
      { to: '/student/application', labelKey: 'nav.myApplication', icon: ClipboardList, roles: ['STUDENT'] },
      { to: '/student/subscriptions', labelKey: 'nav.mySubscriptions', icon: Wallet, roles: ['STUDENT'] },
      { to: '/student/qr', labelKey: 'nav.myQr', icon: QrCode, roles: ['STUDENT'] },
      { to: '/student/bus', labelKey: 'nav.myBus', icon: Navigation, roles: ['STUDENT'] },
    ],
  },
  {
    titleKey: 'nav.sectionOther',
    items: [
      { to: '/driver/dashboard', labelKey: 'nav.dashboard', icon: Bus, roles: ['DRIVER'], end: true },
      { to: '/driver/scan', labelKey: 'nav.scan', icon: ScanLine, roles: ['DRIVER'] },
      { to: '/employee/dashboard', labelKey: 'nav.dashboard', icon: IdCard, roles: ['EMPLOYEE'], end: true },
    ],
  },
];

interface SidebarProps {
  open: boolean;
  onNavigate?: () => void;
}

export function Sidebar({ open, onNavigate }: SidebarProps) {
  const { t, i18n } = useTranslation();
  const { user } = useAuth();
  const rtl = typeof document !== 'undefined' && document.dir === 'rtl';

  const visibleSections = useMemo(() => {
    if (!user) return [];
    const roles = user.roles;
    return navSections
      .map((section) => ({
        ...section,
        items: section.items.filter((item) => item.roles.some((role) => roles.includes(role))),
      }))
      .filter((section) => section.items.length > 0);
  }, [user]);

  const hiddenClass = rtl ? 'translate-x-full' : '-translate-x-full';

  return (
    <>
      {open ? (
        <div
          className="fixed inset-0 z-30 bg-gray-900/40 lg:hidden"
          onClick={onNavigate}
          aria-hidden="true"
        />
      ) : null}
      <aside
        id="app-sidebar"
        className={`fixed inset-y-0 start-0 z-40 flex w-64 flex-col bg-primary-600 text-white transition-transform duration-200 lg:translate-x-0 ${
          open ? 'translate-x-0' : hiddenClass
        }`}
        aria-label={t('common.appFullName')}
      >
        <div className="flex items-center gap-3 px-5 py-5">
          <span className="flex h-10 w-14 shrink-0 items-center justify-center overflow-hidden rounded-xl bg-white px-1">
            <img src="/uec-logo-light.webp" alt="UEC" className="h-8 w-auto object-contain" />
          </span>
          <div className="min-w-0">
            <p className="truncate text-sm font-bold">{t('common.appName')}</p>
            <p className="truncate text-xs text-white/60">{t('common.appFullName')}</p>
          </div>
        </div>

        <nav className="flex-1 overflow-y-auto px-3 pb-6" aria-label={t('nav.home')}>
          {visibleSections.map((section) => (
            <div key={section.titleKey} className="mb-4">
              <p className="px-3 py-2 text-[11px] font-semibold uppercase tracking-wider text-white/40">
                {t(section.titleKey)}
              </p>
              <ul className="space-y-1">
                {section.items.map((item) => (
                  <li key={item.to}>
                    <NavLink
                      to={item.to}
                      end={item.end}
                      onClick={onNavigate}
                      className={({ isActive }) =>
                        `flex min-h-[42px] items-center gap-3 rounded-lg px-3 text-sm transition ${
                          isActive
                            ? 'bg-white/15 font-semibold text-white shadow-[inset_3px_0_0_0_#c5a358]'
                            : 'text-white/70 hover:bg-white/10 hover:text-white'
                        }`
                      }
                    >
                      <item.icon className="h-5 w-5 shrink-0" aria-hidden="true" />
                      <span className="truncate">{t(item.labelKey)}</span>
                    </NavLink>
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </nav>

        <div className="border-t border-white/10 px-5 py-4">
          <a
            href="/help/index.html"
            target="_blank"
            rel="noopener noreferrer"
            className="mb-3 flex items-center justify-center gap-2 rounded-lg bg-gold-500 px-3 py-2.5 text-sm font-bold text-navy transition hover:bg-gold-400"
          >
            <BookOpen className="h-5 w-5 shrink-0" aria-hidden="true" />
            {t('nav.userGuide')}
          </a>
          <p className="text-xs text-white/50">
            {t('common.appName')} · {i18n.language.toUpperCase()}
          </p>
        </div>
      </aside>
    </>
  );
}

export default Sidebar;
