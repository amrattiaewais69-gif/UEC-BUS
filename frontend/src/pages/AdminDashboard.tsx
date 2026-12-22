import { useTranslation } from 'react-i18next';
import { DashboardPage } from '../components/DashboardPage';

export default function AdminDashboard() {
  const { t } = useTranslation();
  return <DashboardPage title={t('admin.dashboard.title')} subtitle={t('admin.dashboard.subtitle')} />;
}
