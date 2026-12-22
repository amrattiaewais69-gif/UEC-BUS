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
import type { Department, Employee } from '../types';

interface EmployeeFormState {
  employeeNumber: string;
  fullName: string;
  departmentId: string;
  mobile: string;
  email: string;
  transportEligible: boolean;
  active: boolean;
}

const emptyForm: EmployeeFormState = {
  employeeNumber: '',
  fullName: '',
  departmentId: '',
  mobile: '',
  email: '',
  transportEligible: true,
  active: true,
};

export default function TransportEmployeesPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [sort, setSort] = useState('employeeNumber,asc');
  const [q, setQ] = useState('');
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<Employee>('/employees', {
    page,
    size,
    sort,
    q,
  });

  const departments = useSimpleList<Department>('/departments?page=0&size=500');

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Employee | null>(null);
  const [form, setForm] = useState<EmployeeFormState>(emptyForm);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);
  const [deleting, setDeleting] = useState<Employee | null>(null);
  const [deleteLoading, setDeleteLoading] = useState(false);

  const set = (key: keyof EmployeeFormState, value: string | boolean) => {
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

  const openEdit = (employee: Employee) => {
    setEditing(employee);
    setForm({
      employeeNumber: employee.employeeNumber,
      fullName: employee.fullName,
      departmentId: employee.departmentId,
      mobile: employee.mobile ?? '',
      email: employee.email ?? '',
      transportEligible: employee.transportEligible,
      active: employee.active,
    });
    setErrors({});
    setFormOpen(true);
  };

  const validate = (): boolean => {
    const next: Record<string, string> = {};
    if (!form.employeeNumber.trim()) next.employeeNumber = t('transport.employees.numberRequired');
    if (!form.fullName.trim()) next.fullName = t('transport.employees.nameRequired');
    if (!form.departmentId) next.departmentId = t('transport.employees.departmentRequired');
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (!validate()) return;
    setSaving(true);
    const payload = {
      employeeNumber: form.employeeNumber.trim(),
      fullName: form.fullName.trim(),
      departmentId: form.departmentId,
      mobile: form.mobile.trim(),
      email: form.email.trim(),
      transportEligible: form.transportEligible,
      active: form.active,
    };
    try {
      if (editing) {
        await api.put(`/employees/${editing.id}`, payload);
        toast.success(t('common.updated'));
      } else {
        await api.post('/employees', payload);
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
      await api.delete(`/employees/${deleting.id}`);
      toast.success(t('common.deleted'));
      setDeleting(null);
      reload();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setDeleteLoading(false);
    }
  };

  const departmentName = (id: string) => departments.items.find((dep) => dep.id === id)?.name ?? id;

  const columns: Column<Employee>[] = [
    {
      key: 'employeeNumber',
      header: t('fields.employeeNumber'),
      sortKey: 'employeeNumber',
      render: (row) => <span dir="ltr">{row.employeeNumber}</span>,
    },
    { key: 'fullName', header: t('fields.fullName'), sortKey: 'fullName', render: (row) => <span className="font-medium text-gray-800">{row.fullName}</span> },
    { key: 'department', header: t('fields.department'), render: (row) => departmentName(row.departmentId) },
    { key: 'mobile', header: t('fields.mobile'), render: (row) => <span dir="ltr">{row.mobile || '—'}</span> },
    { key: 'eligible', header: t('fields.transportEligible'), render: (row) => <StatusBadge value={row.transportEligible ? 'ACTIVE' : 'INACTIVE'} /> },
    { key: 'active', header: t('common.status'), render: (row) => <StatusBadge value={row.active ? 'ACTIVE' : 'INACTIVE'} /> },
  ];

  return (
    <div>
      <PageHeader
        title={t('transport.employees.title')}
        subtitle={t('transport.employees.subtitle')}
        actions={
          <button type="button" className="btn-primary" onClick={openCreate}>
            <Plus className="h-4 w-4" aria-hidden="true" />
            {t('transport.employees.create')}
          </button>
        }
      />

      <DataTable<Employee>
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
        title={editing ? t('transport.employees.edit') : t('transport.employees.create')}
        footer={
          <>
            <button type="button" className="btn-secondary" onClick={() => setFormOpen(false)} disabled={saving}>
              {t('common.cancel')}
            </button>
            <button type="submit" form="employee-form" className="btn-primary" disabled={saving}>
              {saving ? t('common.saving') : t('common.save')}
            </button>
          </>
        }
      >
        <form id="employee-form" className="grid gap-4" onSubmit={onSubmit} noValidate>
          <FormField label={t('fields.employeeNumber')} htmlFor="employee-number" required error={errors.employeeNumber ?? null}>
            <TextInput
              id="employee-number"
              dir="ltr"
              value={form.employeeNumber}
              invalid={Boolean(errors.employeeNumber)}
              onChange={(e) => set('employeeNumber', e.target.value)}
            />
          </FormField>
          <FormField label={t('fields.fullName')} htmlFor="employee-name" required error={errors.fullName ?? null}>
            <TextInput
              id="employee-name"
              value={form.fullName}
              invalid={Boolean(errors.fullName)}
              onChange={(e) => set('fullName', e.target.value)}
            />
          </FormField>
          <FormField label={t('fields.department')} htmlFor="employee-department" required error={errors.departmentId ?? null}>
            <Select
              id="employee-department"
              value={form.departmentId}
              invalid={Boolean(errors.departmentId)}
              onChange={(e) => set('departmentId', e.target.value)}
            >
              <option value="">{t('common.selectOption')}</option>
              {departments.items.map((department) => (
                <option key={department.id} value={department.id}>
                  {department.name}
                </option>
              ))}
            </Select>
          </FormField>
          <div className="grid gap-4 sm:grid-cols-2">
            <FormField label={t('fields.mobile')} htmlFor="employee-mobile">
              <TextInput id="employee-mobile" type="tel" dir="ltr" value={form.mobile} onChange={(e) => set('mobile', e.target.value)} />
            </FormField>
            <FormField label={t('fields.email')} htmlFor="employee-email">
              <TextInput id="employee-email" type="email" dir="ltr" value={form.email} onChange={(e) => set('email', e.target.value)} />
            </FormField>
          </div>
          <div className="flex flex-wrap gap-4">
            <label htmlFor="employee-eligible" className="flex items-center gap-2 text-sm text-gray-700">
              <Checkbox
                id="employee-eligible"
                checked={form.transportEligible}
                onChange={(e) => set('transportEligible', e.target.checked)}
              />
              {t('fields.transportEligible')}
            </label>
            <label htmlFor="employee-active" className="flex items-center gap-2 text-sm text-gray-700">
              <Checkbox id="employee-active" checked={form.active} onChange={(e) => set('active', e.target.checked)} />
              {t('common.active')}
            </label>
          </div>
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
