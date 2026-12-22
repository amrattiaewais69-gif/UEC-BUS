import { useState } from 'react';
import type { FormEvent } from 'react';
import { Pencil, Plus, Trash2 } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage, getServerFieldErrors } from '../api/client';
import { usePagedList, useSimpleList } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { PageHeader } from '../components/PageHeader';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { Modal } from '../components/Modal';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { StatusBadge } from '../components/StatusBadge';
import { Checkbox, FormField, Select, TextInput } from '../components/FormField';
import type { Faculty, Student } from '../types';

interface StudentFormState {
  studentNumber: string;
  fullName: string;
  facultyId: string;
  mobile: string;
  email: string;
  active: boolean;
}

const emptyForm: StudentFormState = {
  studentNumber: '',
  fullName: '',
  facultyId: '',
  mobile: '',
  email: '',
  active: true,
};

export default function TransportStudentsPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [sort, setSort] = useState('studentNumber,asc');
  const [q, setQ] = useState('');
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<Student>('/students', {
    page,
    size,
    sort,
    q,
  });

  const faculties = useSimpleList<Faculty>('/faculties?page=0&size=500');

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Student | null>(null);
  const [form, setForm] = useState<StudentFormState>(emptyForm);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);
  const [deleting, setDeleting] = useState<Student | null>(null);
  const [deleteLoading, setDeleteLoading] = useState(false);

  const set = (key: keyof StudentFormState, value: string | boolean) => {
    setForm((prev) => ({ ...prev, [key]: value }));
    setErrors((prev) => {
      if (!prev[key]) return prev;
      const next = { ...prev };
      delete next[key];
      return next;
    });
  };

  const openCreate = () => {
    setEditing(null);
    setForm(emptyForm);
    setErrors({});
    setFormOpen(true);
  };

  const openEdit = (student: Student) => {
    setEditing(student);
    setForm({
      studentNumber: student.studentNumber,
      fullName: student.fullName,
      facultyId: student.facultyId,
      mobile: student.mobile ?? '',
      email: student.email ?? '',
      active: student.active,
    });
    setErrors({});
    setFormOpen(true);
  };

  const validate = (): boolean => {
    const next: Record<string, string> = {};
    if (!form.studentNumber.trim()) next.studentNumber = t('transport.students.numberRequired');
    if (!form.fullName.trim()) next.fullName = t('transport.students.nameRequired');
    if (!form.facultyId) next.facultyId = t('transport.students.facultyRequired');
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (!validate()) return;
    setSaving(true);
    const payload = {
      studentNumber: form.studentNumber.trim(),
      fullName: form.fullName.trim(),
      facultyId: form.facultyId,
      mobile: form.mobile.trim(),
      email: form.email.trim(),
      active: form.active,
    };
    try {
      if (editing) {
        await api.put(`/students/${editing.id}`, payload);
        toast.success(t('common.updated'));
      } else {
        await api.post('/students', payload);
        toast.success(t('common.created'));
      }
      setFormOpen(false);
      reload();
    } catch (err) {
      setErrors(getServerFieldErrors(err));
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const confirmDelete = async () => {
    if (!deleting) return;
    setDeleteLoading(true);
    try {
      await api.delete(`/students/${deleting.id}`);
      toast.success(t('common.deleted'));
      setDeleting(null);
      reload();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setDeleteLoading(false);
    }
  };

  const facultyName = (id: string) => faculties.items.find((faculty) => faculty.id === id)?.name ?? id;

  const columns: Column<Student>[] = [
    {
      key: 'studentNumber',
      header: t('fields.studentNumber'),
      sortKey: 'studentNumber',
      render: (row) => <span dir="ltr">{row.studentNumber}</span>,
    },
    { key: 'fullName', header: t('fields.fullName'), sortKey: 'fullName', render: (row) => <span className="font-medium text-gray-800">{row.fullName}</span> },
    { key: 'faculty', header: t('fields.faculty'), render: (row) => facultyName(row.facultyId) },
    { key: 'mobile', header: t('fields.mobile'), render: (row) => <span dir="ltr">{row.mobile || '—'}</span> },
    { key: 'email', header: t('fields.email'), render: (row) => <span dir="ltr">{row.email || '—'}</span> },
    { key: 'active', header: t('common.status'), render: (row) => <StatusBadge value={row.active ? 'ACTIVE' : 'INACTIVE'} /> },
  ];

  return (
    <div>
      <PageHeader
        title={t('transport.students.title')}
        subtitle={t('transport.students.subtitle')}
        actions={
          <button type="button" className="btn-primary" onClick={openCreate}>
            <Plus className="h-4 w-4" aria-hidden="true" />
            {t('transport.students.create')}
          </button>
        }
      />

      <DataTable<Student>
        columns={columns}
        rows={items}
        loading={loading}
        error={error}
        onRetry={reload}
        page={page}
        size={size}
        totalElements={totalElements}
        totalPages={totalPages}
        onPageChange={setPage}
        onSizeChange={(next) => {
          setSize(next);
          setPage(0);
        }}
        query={q}
        onQueryChange={(value) => {
          setQ(value);
          setPage(0);
        }}
        sort={sort}
        onSortChange={setSort}
        getRowKey={(row) => row.id}
        rowActions={(row) => (
          <>
            <button
              type="button"
              className="rounded-lg p-1.5 text-gray-400 hover:bg-gray-100 hover:text-gray-700"
              onClick={() => openEdit(row)}
              aria-label={t('common.edit')}
              title={t('common.edit')}
            >
              <Pencil className="h-4 w-4" aria-hidden="true" />
            </button>
            <button
              type="button"
              className="rounded-lg p-1.5 text-gray-400 hover:bg-red-50 hover:text-red-600"
              onClick={() => setDeleting(row)}
              aria-label={t('common.delete')}
              title={t('common.delete')}
            >
              <Trash2 className="h-4 w-4" aria-hidden="true" />
            </button>
          </>
        )}
      />

      <Modal
        open={formOpen}
        onClose={() => setFormOpen(false)}
        title={editing ? t('transport.students.edit') : t('transport.students.create')}
        footer={
          <>
            <button type="button" className="btn-secondary" onClick={() => setFormOpen(false)} disabled={saving}>
              {t('common.cancel')}
            </button>
            <button type="submit" form="student-form" className="btn-primary" disabled={saving}>
              {saving ? t('common.saving') : t('common.save')}
            </button>
          </>
        }
      >
        <form id="student-form" className="grid gap-4" onSubmit={onSubmit} noValidate>
          <FormField label={t('fields.studentNumber')} htmlFor="student-number" required error={errors.studentNumber ?? null}>
            <TextInput
              id="student-number"
              dir="ltr"
              value={form.studentNumber}
              invalid={Boolean(errors.studentNumber)}
              onChange={(e) => set('studentNumber', e.target.value)}
            />
          </FormField>
          <FormField label={t('fields.fullName')} htmlFor="student-name" required error={errors.fullName ?? null}>
            <TextInput
              id="student-name"
              value={form.fullName}
              invalid={Boolean(errors.fullName)}
              onChange={(e) => set('fullName', e.target.value)}
            />
          </FormField>
          <FormField label={t('fields.faculty')} htmlFor="student-faculty" required error={errors.facultyId ?? null}>
            <Select
              id="student-faculty"
              value={form.facultyId}
              invalid={Boolean(errors.facultyId)}
              onChange={(e) => set('facultyId', e.target.value)}
            >
              <option value="">{t('common.selectOption')}</option>
              {faculties.items.map((faculty) => (
                <option key={faculty.id} value={faculty.id}>
                  {faculty.name}
                </option>
              ))}
            </Select>
          </FormField>
          <div className="grid gap-4 sm:grid-cols-2">
            <FormField label={t('fields.mobile')} htmlFor="student-mobile">
              <TextInput id="student-mobile" type="tel" dir="ltr" value={form.mobile} onChange={(e) => set('mobile', e.target.value)} />
            </FormField>
            <FormField label={t('fields.email')} htmlFor="student-email">
              <TextInput id="student-email" type="email" dir="ltr" value={form.email} onChange={(e) => set('email', e.target.value)} />
            </FormField>
          </div>
          <label htmlFor="student-active" className="flex items-center gap-2 text-sm text-gray-700">
            <Checkbox id="student-active" checked={form.active} onChange={(e) => set('active', e.target.checked)} />
            {t('common.active')}
          </label>
        </form>
      </Modal>

      <ConfirmDialog
        open={Boolean(deleting)}
        title={t('common.deleteConfirmTitle', { name: deleting?.fullName ?? '' })}
        message={t('common.deleteConfirmMessage')}
        danger
        loading={deleteLoading}
        confirmLabel={t('common.delete')}
        onConfirm={confirmDelete}
        onClose={() => setDeleting(null)}
      />
    </div>
  );
}
