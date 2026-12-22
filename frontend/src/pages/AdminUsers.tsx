import { useState } from 'react';
import type { FormEvent } from 'react';
import { Pencil, Plus } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage, getServerFieldErrors } from '../api/client';
import { usePagedList, useSimpleList } from '../hooks/useData';
import { useToast } from '../contexts/ToastContext';
import { PageHeader } from '../components/PageHeader';
import { DataTable } from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { Modal } from '../components/Modal';
import { StatusBadge } from '../components/StatusBadge';
import { Checkbox, FormField, TextInput } from '../components/FormField';
import type { AppUser, RoleName } from '../types';

const FALLBACK_ROLES: RoleName[] = [
  'SUPER_ADMIN',
  'TRANSPORT_MANAGER',
  'TRANSPORT_SUPERVISOR',
  'ACCOUNTING',
  'DRIVER',
  'BUS_SUPERVISOR',
  'STUDENT',
  'EMPLOYEE',
  'ICT_ADMIN',
];

function normalizeRoles(data: unknown): string[] {
  if (Array.isArray(data)) {
    return data.map((item) => {
      if (typeof item === 'string') return item;
      if (item && typeof item === 'object') {
        const record = item as Record<string, unknown>;
        if (typeof record.name === 'string') return record.name;
        if (typeof record.authority === 'string') return record.authority;
        if (typeof record.code === 'string') return record.code;
      }
      return String(item);
    });
  }
  return FALLBACK_ROLES;
}

export default function AdminUsersPage() {
  const { t } = useTranslation();
  const toast = useToast();

  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [sort, setSort] = useState('email,asc');
  const [q, setQ] = useState('');
  const { items, loading, error, totalElements, totalPages, reload } = usePagedList<AppUser>('/users', {
    page,
    size,
    sort,
    q,
  });

  const rolesResult = useSimpleList<unknown>('/roles');
  const availableRoles = rolesResult.items.length > 0 ? normalizeRoles(rolesResult.items) : FALLBACK_ROLES;

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<AppUser | null>(null);
  const [email, setEmail] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [password, setPassword] = useState('');
  const [selectedRoles, setSelectedRoles] = useState<string[]>([]);
  const [enabled, setEnabled] = useState(true);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);

  const openCreate = () => {
    setEditing(null);
    setEmail('');
    setDisplayName('');
    setPassword('');
    setSelectedRoles([]);
    setEnabled(true);
    setErrors({});
    setFormOpen(true);
  };

  const openEdit = (user: AppUser) => {
    setEditing(user);
    setEmail(user.email);
    setDisplayName(user.displayName);
    setPassword('');
    setSelectedRoles(user.roles ?? []);
    setEnabled(user.enabled);
    setErrors({});
    setFormOpen(true);
  };

  const toggleRole = (role: string) => {
    setSelectedRoles((prev) => (prev.includes(role) ? prev.filter((r) => r !== role) : [...prev, role]));
    setErrors((prev) => {
      if (!prev.roles) return prev;
      const next = { ...prev };
      delete next.roles;
      return next;
    });
  };

  const validate = (forCreate: boolean): boolean => {
    const next: Record<string, string> = {};
    if (forCreate && !email.trim()) next.email = t('admin.users.emailRequired');
    if (forCreate && !password) next.password = t('admin.users.passwordRequired');
    if (!displayName.trim()) next.displayName = t('admin.users.displayNameRequired');
    if (selectedRoles.length === 0) next.roles = t('admin.users.rolesRequired');
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const isCreate = !editing;
    if (!validate(isCreate)) return;
    setSaving(true);
    try {
      if (editing) {
        await api.put(`/users/${editing.id}`, {
          displayName: displayName.trim(),
          roles: selectedRoles,
          enabled,
        });
        toast.success(t('common.updated'));
      } else {
        await api.post('/users', {
          email: email.trim(),
          displayName: displayName.trim(),
          password,
          roles: selectedRoles,
        });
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

  const columns: Column<AppUser>[] = [
    {
      key: 'displayName',
      header: t('fields.displayName'),
      sortKey: 'displayName',
      render: (row) => <span className="font-medium text-gray-800">{row.displayName}</span>,
    },
    { key: 'email', header: t('fields.email'), sortKey: 'email', render: (row) => <span dir="ltr">{row.email}</span> },
    {
      key: 'roles',
      header: t('fields.roles'),
      render: (row) => (
        <div className="flex flex-wrap gap-1">
          {(row.roles ?? []).map((role) => (
            <StatusBadge key={role} value={role} tone="purple" />
          ))}
        </div>
      ),
    },
    { key: 'enabled', header: t('common.status'), render: (row) => <StatusBadge value={row.enabled ? 'ACTIVE' : 'DISABLED'} /> },
  ];

  return (
    <div>
      <PageHeader
        title={t('admin.users.title')}
        subtitle={t('admin.users.subtitle')}
        actions={
          <button type="button" className="btn-primary" onClick={openCreate}>
            <Plus className="h-4 w-4" aria-hidden="true" />
            {t('admin.users.create')}
          </button>
        }
      />

      <DataTable<AppUser>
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
          <button
            type="button"
            className="rounded-lg p-1.5 text-gray-400 hover:bg-gray-100 hover:text-gray-700"
            onClick={() => openEdit(row)}
            aria-label={t('common.edit')}
            title={t('common.edit')}
          >
            <Pencil className="h-4 w-4" aria-hidden="true" />
          </button>
        )}
      />

      <Modal
        open={formOpen}
        onClose={() => setFormOpen(false)}
        title={editing ? t('admin.users.edit') : t('admin.users.create')}
        footer={
          <>
            <button type="button" className="btn-secondary" onClick={() => setFormOpen(false)} disabled={saving}>
              {t('common.cancel')}
            </button>
            <button type="submit" form="user-form" className="btn-primary" disabled={saving}>
              {saving ? t('common.saving') : t('common.save')}
            </button>
          </>
        }
      >
        <form id="user-form" className="flex flex-col gap-4" onSubmit={onSubmit} noValidate>
          <FormField label={t('fields.email')} htmlFor="user-email" required error={errors.email ?? null}>
            <TextInput
              id="user-email"
              type="email"
              dir="ltr"
              value={email}
              disabled={Boolean(editing)}
              invalid={Boolean(errors.email)}
              onChange={(e) => setEmail(e.target.value)}
            />
          </FormField>
          <FormField label={t('fields.displayName')} htmlFor="user-name" required error={errors.displayName ?? null}>
            <TextInput
              id="user-name"
              value={displayName}
              invalid={Boolean(errors.displayName)}
              onChange={(e) => setDisplayName(e.target.value)}
            />
          </FormField>
          {!editing ? (
            <FormField label={t('fields.password')} htmlFor="user-password" required error={errors.password ?? null}>
              <TextInput
                id="user-password"
                type="password"
                autoComplete="new-password"
                dir="ltr"
                value={password}
                invalid={Boolean(errors.password)}
                onChange={(e) => setPassword(e.target.value)}
              />
            </FormField>
          ) : null}

          <fieldset aria-describedby={errors.roles ? 'user-roles-error' : undefined}>
            <legend className="mb-2 text-sm font-medium text-gray-700">
              {t('fields.roles')}
              <span className="ms-1 text-red-500" aria-hidden="true">
                *
              </span>
            </legend>
            <div className="grid gap-2 sm:grid-cols-2">
              {availableRoles.map((role) => (
                <label
                  key={role}
                  className="flex min-h-[40px] items-center gap-2 rounded-lg border border-gray-200 px-3 py-2 text-sm text-gray-700 hover:bg-gray-50"
                >
                  <Checkbox
                    id={`role-${role}`}
                    checked={selectedRoles.includes(role)}
                    onChange={() => toggleRole(role)}
                  />
                  <span>{role}</span>
                </label>
              ))}
            </div>
            {errors.roles ? (
              <p id="user-roles-error" role="alert" className="mt-1 text-xs font-medium text-red-600">
                {errors.roles}
              </p>
            ) : null}
          </fieldset>

          {editing ? (
            <label htmlFor="user-enabled" className="flex items-center gap-2 text-sm text-gray-700">
              <Checkbox id="user-enabled" checked={enabled} onChange={(e) => setEnabled(e.target.checked)} />
              {t('fields.enabled')}
            </label>
          ) : null}
        </form>
      </Modal>
    </div>
  );
}
