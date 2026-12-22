import { useEffect, useState } from 'react';
import { Save } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage } from '../api/client';
import { useResource } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { PageHeader } from '../components/PageHeader';
import { Card } from '../components/Card';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { FormField, TextInput } from '../components/FormField';
import type { Setting } from '../types';

export default function AdminSettingsPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const { data, loading, error, reload } = useResource<Setting[]>('/settings');
  const [draft, setDraft] = useState<Setting[]>([]);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (data) setDraft(Array.isArray(data) ? data : [data]);
  }, [data]);

  const updateValue = (index: number, value: string) => {
    setDraft((prev) => prev.map((item, i) => (i === index ? { ...item, value } : item)));
  };

  const save = async () => {
    setSaving(true);
    try {
      await api.put('/settings', draft);
      toast.success(t('admin.settings.saved'));
      reload();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="mx-auto max-w-4xl">
      <PageHeader
        title={t('admin.settings.title')}
        subtitle={t('admin.settings.subtitle')}
        actions={
          <button type="button" className="btn-primary" onClick={save} disabled={saving || loading}>
            <Save className="h-4 w-4" aria-hidden="true" />
            {saving ? t('common.saving') : t('admin.settings.saveAll')}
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
      ) : draft.length === 0 ? (
        <Card>
          <EmptyState title={t('admin.settings.empty')} description={t('common.noDataDescription')} />
        </Card>
      ) : (
        <Card>
          <div className="flex flex-col gap-4">
            {draft.map((setting, index) => (
              <FormField
                key={setting.key}
                label={setting.description ? `${setting.key} — ${setting.description}` : setting.key}
                htmlFor={`setting-${setting.key}`}
              >
                <TextInput
                  id={`setting-${setting.key}`}
                  dir="ltr"
                  value={setting.value ?? ''}
                  onChange={(e) => updateValue(index, e.target.value)}
                />
              </FormField>
            ))}
          </div>
        </Card>
      )}
    </div>
  );
}
