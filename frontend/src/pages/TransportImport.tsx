import { useState } from 'react';
import type { ChangeEvent } from 'react';
import { CheckCircle2, Download, FileUp, Upload, XCircle } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage } from '../api/client';
import { useToast } from '../contexts/ToastContext';
import { useAuth } from '../contexts/AuthContext';
import { PageHeader } from '../components/PageHeader';
import { Card } from '../components/Card';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { StatusBadge } from '../components/StatusBadge';

type ImportKind = 'students' | 'employees' | 'buses' | 'routes';

interface RowError {
  field: string;
  message: string;
}

interface PreviewRow {
  line: number;
  data: Record<string, string | null>;
  valid: boolean;
  errors: RowError[];
}

interface PreviewResult {
  type: string;
  total: number;
  valid: number;
  invalid: number;
  columns: string[];
  rows: PreviewRow[];
}

const TEMPLATES: Record<ImportKind, string> = {
  students: 'studentNumber,fullName,facultyCode,mobile,email,active\nS2026001,Ahmed Ali,ENG,+201000000000,ahmed@uec.edu.eg,true\n',
  employees:
    'employeeNumber,fullName,departmentCode,mobile,email,transportEligible,active\nE2026001,Mona Hassan,CS,,mona@uec.edu.eg,false,true\n',
  buses: 'busNumber,plateNumber,capacity,driverNumber,gpsDeviceId,active\nBUS-101,EG-12345,50,,,true\n',
  routes:
    'routeCode,routeName,origin,destination,arrivalTime,durationMinutes,direction\nRX1,Nasr City,Nasr City,Campus,07:30,45,BIDIRECTIONAL\n',
};

const KIND_PERMISSION: Record<ImportKind, string> = {
  students: 'STUDENT_MANAGE',
  employees: 'EMPLOYEE_MANAGE',
  buses: 'BUS_MANAGE',
  routes: 'ROUTE_MANAGE',
};

export default function TransportImportPage() {
  const { t } = useTranslation();
  const toast = useToast();
  const { user } = useAuth();
  const [kind, setKind] = useState<ImportKind>('students');
  const [file, setFile] = useState<File | null>(null);
  const [preview, setPreview] = useState<PreviewResult | null>(null);
  const [working, setWorking] = useState<'preview' | 'commit' | null>(null);
  const [commitSummary, setCommitSummary] = useState<{ created: number; skipped: number } | null>(
    null,
  );

  const canManage = (user?.permissions ?? []).includes(KIND_PERMISSION[kind]);

  const onFile = (event: ChangeEvent<HTMLInputElement>) => {
    setFile(event.target.files?.[0] ?? null);
    setPreview(null);
    setCommitSummary(null);
  };

  const downloadTemplate = () => {
    const blob = new Blob(['\uFEFF' + TEMPLATES[kind]], { type: 'text/csv;charset=utf-8' });
    const url = window.URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `${kind}-template.csv`;
    document.body.appendChild(link);
    link.click();
    link.remove();
    window.URL.revokeObjectURL(url);
  };

  const runPreview = async () => {
    if (!file) {
      toast.error(t('import.pickFile'));
      return;
    }
    const form = new FormData();
    form.append('file', file);
    setWorking('preview');
    try {
      const res = await api.post(`/imports/${kind}/preview`, form);
      setPreview(res.data?.data as PreviewResult);
      setCommitSummary(null);
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setWorking(null);
    }
  };

  const runCommit = async () => {
    if (!file) return;
    const form = new FormData();
    form.append('file', file);
    setWorking('commit');
    try {
      const res = await api.post(`/imports/${kind}/commit`, form);
      const data = res.data?.data as { created: number; skipped: number };
      setCommitSummary({ created: data.created, skipped: data.skipped });
      toast.success(t('import.committed', { created: data.created, skipped: data.skipped }));
      setPreview(null);
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setWorking(null);
    }
  };

  const kinds: ImportKind[] = ['students', 'employees', 'buses', 'routes'];

  return (
    <div>
      <PageHeader
        title={t('import.title')}
        subtitle={t('import.subtitle')}
        actions={
          <button type="button" className="btn-secondary" onClick={downloadTemplate}>
            <Download className="h-4 w-4" aria-hidden="true" />
            {t('import.template')}
          </button>
        }
      />

      <div className="mb-4 flex flex-wrap gap-2" role="tablist" aria-label={t('import.title')}>
        {kinds.map((value) => (
          <button
            key={value}
            type="button"
            role="tab"
            aria-selected={kind === value}
            onClick={() => {
              setKind(value);
              setFile(null);
              setPreview(null);
              setCommitSummary(null);
            }}
            className={`rounded-lg px-4 py-2 text-sm font-semibold transition ${
              kind === value ? 'bg-primary-600 text-white' : 'bg-gray-100 text-gray-600 hover:bg-gray-200'
            }`}
          >
            {t(`import.tabs.${value}`)}
          </button>
        ))}
      </div>

      {!canManage ? (
        <Card>
          <EmptyState
            icon={<FileUp className="h-6 w-6" aria-hidden="true" />}
            title={t('import.forbidden')}
            description={t('import.forbiddenDescription')}
          />
        </Card>
      ) : (
        <>
          <Card>
            <div className="flex flex-wrap items-center gap-3">
              <label className="flex-1 cursor-pointer rounded-lg border-2 border-dashed border-gray-200 px-4 py-6 text-center text-sm text-gray-500 hover:border-primary-300">
                <input type="file" accept=".csv,text/csv" className="sr-only" onChange={onFile} />
                {file ? <span dir="ltr">{file.name}</span> : t('import.pickFileHint')}
              </label>
              <button
                type="button"
                className="btn-secondary"
                disabled={!file || working !== null}
                onClick={runPreview}
              >
                <Upload className="h-4 w-4" aria-hidden="true" />
                {working === 'preview' ? t('common.submitting') : t('import.preview')}
              </button>
              <button
                type="button"
                className="btn-primary"
                disabled={!preview || preview.valid === 0 || working !== null}
                onClick={runCommit}
              >
                {working === 'commit' ? t('common.submitting') : t('import.commit')}
              </button>
            </div>
            <p className="mt-2 text-xs text-gray-500">{t('import.hint')}</p>
          </Card>

          {working === 'preview' ? (
            <div className="mt-4">
              <Card>
                <LoadingSpinner label={t('common.loading')} />
              </Card>
            </div>
          ) : null}

          {commitSummary ? (
            <Card>
              <p className="flex items-center gap-2 text-sm font-semibold text-gray-800" role="status">
                <CheckCircle2 className="h-5 w-5 text-green-600" aria-hidden="true" />
                {t('import.committed', { created: commitSummary.created, skipped: commitSummary.skipped })}
              </p>
            </Card>
          ) : null}

          {preview ? (
            <Card>
              <p className="mb-3 text-sm text-gray-600" role="status">
                {t('import.previewSummary', {
                  total: preview.total,
                  valid: preview.valid,
                  invalid: preview.invalid,
                })}
              </p>
              <div className="max-h-[420px] overflow-auto">
                <table className="w-full text-sm">
                  <thead>
                    <tr className="border-b border-gray-100 text-start text-xs text-gray-400">
                      <th className="px-2 py-2 text-start">#</th>
                      {preview.columns.map((column) => (
                        <th key={column} className="px-2 py-2 text-start font-semibold" dir="ltr">
                          {column}
                        </th>
                      ))}
                      <th className="px-2 py-2 text-start">{t('common.status')}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {preview.rows.map((row) => (
                      <tr key={row.line} className="border-b border-gray-50">
                        <td className="px-2 py-2 text-gray-400" dir="ltr">
                          {row.line}
                        </td>
                        {preview.columns.map((column) => (
                          <td key={column} className="max-w-[160px] truncate px-2 py-2 text-gray-700">
                            {row.data[column] ?? '—'}
                          </td>
                        ))}
                        <td className="px-2 py-2">
                          {row.valid ? (
                            <StatusBadge value="ACTIVE" />
                          ) : (
                            <span className="flex items-center gap-1 text-xs text-red-600">
                              <XCircle className="h-4 w-4" aria-hidden="true" />
                              {row.errors.map((e) => `${e.field}: ${e.message}`).join('; ')}
                            </span>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Card>
          ) : null}
        </>
      )}
    </div>
  );
}
