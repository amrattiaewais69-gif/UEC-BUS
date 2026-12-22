import { useTranslation } from 'react-i18next';
import { DashboardPage } from '../components/DashboardPage';

export default function TransportDashboard() {
  const { t } = useTranslation();
  return <DashboardPage title={t('transport.dashboard.title')} subtitle={t('transport.dashboard.subtitle')} />;
}
