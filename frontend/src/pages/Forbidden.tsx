import { Link } from 'react-router-dom';
import { ShieldAlert } from 'lucide-react';
import { useTranslation } from 'react-i18next';

export default function Forbidden() {
  const { t } = useTranslation();
  return (
    <div className="flex min-h-[60vh] flex-col items-center justify-center gap-4 px-4 text-center">
      <div className="flex h-14 w-14 items-center justify-center rounded-full bg-amber-50 text-amber-600">
        <ShieldAlert className="h-7 w-7" aria-hidden="true" />
      </div>
      <div>
        <p className="text-sm font-semibold text-primary-600">403</p>
        <h1 className="mt-1 text-xl font-bold text-gray-800">{t('errors.forbiddenTitle')}</h1>
        <p className="mt-2 max-w-md text-sm text-gray-500">{t('errors.forbiddenDescription')}</p>
      </div>
      <Link to="/" className="btn-primary">
        {t('errors.goHome')}
      </Link>
    </div>
  );
}
