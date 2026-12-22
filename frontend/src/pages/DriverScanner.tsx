import { useEffect, useMemo, useState } from 'react';
import type { FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import { CheckCircle2, QrCode, RefreshCw, ScanLine, UserRound, XCircle } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { api, getErrorMessage } from '../api/client';
import { useSimpleList } from '../hooks/useData';
import { useDebouncedValue } from '../hooks/useDebounced';
import { useToast } from '../contexts/ToastContext';
import { PageHeader } from '../components/PageHeader';
import { Card } from '../components/Card';
import { EmptyState } from '../components/EmptyState';
import { LoadingSpinner } from '../components/LoadingSpinner';
import { StatusBadge } from '../components/StatusBadge';
import { FormField, TextInput } from '../components/FormField';
import { QrCameraScanner } from '../components/QrCameraScanner';
import type { BoardingRow, Employee, ScanResult, Trip } from '../types';

type ScanMode = 'qr' | 'employee';

function todayIso(): string {
  return new Date().toISOString().slice(0, 10);
}

export default function DriverScanner() {
  const { t } = useTranslation();
  const toast = useToast();
  const [params] = useSearchParams();
  const [tripId, setTripId] = useState<string>(params.get('tripId') ?? '');
  const [token, setToken] = useState('');
  const [scanning, setScanning] = useState(false);
  const [last, setLast] = useState<ScanResult | null>(null);
  const [mode, setMode] = useState<ScanMode>('qr');
  const [empQuery, setEmpQuery] = useState('');
  const [empResults, setEmpResults] = useState<Employee[]>([]);
  const [empSearching, setEmpSearching] = useState(false);
  const [empSelected, setEmpSelected] = useState<Employee | null>(null);
  const debouncedQuery = useDebouncedValue(empQuery, 350);

  const { items: trips, loading: tripsLoading } = useSimpleList<Trip>(
    `/trips/my-trips?date=${todayIso()}`,
  );
  const openTrips = useMemo(
    () => trips.filter((trip) => trip.status === 'BOARDING' || trip.status === 'IN_PROGRESS'),
    [trips],
  );

  useEffect(() => {
    if (!tripId && openTrips.length === 1) setTripId(openTrips[0].id);
  }, [openTrips, tripId]);

  const { items: log, loading: logLoading, reload: reloadLog } = useSimpleList<BoardingRow>(
    tripId ? `/boarding/trips/${tripId}` : null,
  );

  const onScan = async (event: FormEvent) => {
    event.preventDefault();
    if (!tripId || !token.trim()) return;
    await submitToken(token.trim());
    setToken('');
  };

  const submitToken = async (rawToken: string) => {
    if (!tripId || !rawToken || scanning) return;
    setScanning(true);
    try {
      const res = await api.post('/boarding/scan', { tripId, token: rawToken });
      const data = res.data?.data as ScanResult;
      setLast(data);
      reloadLog();
    } catch (error) {
      toast.error(getErrorMessage(error));
    } finally {
      setScanning(false);
    }
  };

  useEffect(() => {
    const query = debouncedQuery.trim();
    if (mode !== 'employee' || query.length < 2) {
      setEmpResults([]);
      return;
    }
    let cancelled = false;
    setEmpSearching(true);
    api
      .get('/employees/search-eligible', { params: { q: query } })
      .then((res) => {
        if (!cancelled) setEmpResults((res.data?.data as Employee[]) ?? []);
      })
      .catch((err) => {
        if (!cancelled) toast.error(getErrorMessage(err));
      })
      .finally(() => {
        if (!cancelled) setEmpSearching(false);
      });
    return () => {
      cancelled = true;
    };
  }, [debouncedQuery, mode, toast]);

  const onBoardEmployee = async () => {
    if (!tripId || !empSelected) return;
    setScanning(true);
    try {
      const res = await api.post('/boarding/employee', {
        tripId,
        employeeId: empSelected.id,
      });
      setLast(res.data?.data as ScanResult);
      setEmpSelected(null);
      setEmpQuery('');
      reloadLog();
    } catch (error) {
      toast.error(getErrorMessage(error));
    } finally {
      setScanning(false);
    }
  };

  return (
    <div>
      <PageHeader
        title={t('scan.title')}
        subtitle={t('scan.subtitle')}
        actions={
          <button type="button" className="btn-secondary" onClick={reloadLog} disabled={!tripId}>
            <RefreshCw className="h-4 w-4" aria-hidden="true" />
            {t('common.refresh')}
          </button>
        }
      />

      <div className="grid gap-4 lg:grid-cols-2">
        <Card>
          {tripsLoading ? (
            <LoadingSpinner label={t('common.loading')} />
          ) : openTrips.length === 0 ? (
            <EmptyState
              icon={<QrCode className="h-6 w-6" aria-hidden="true" />}
              title={t('scan.noOpenTrip')}
              description={t('scan.noOpenTripDescription')}
            />
          ) : (
            <>
              <div className="mb-3 flex gap-2" role="tablist" aria-label={t('scan.title')}>
                {(['qr', 'employee'] as ScanMode[]).map((value) => (
                  <button
                    key={value}
                    type="button"
                    role="tab"
                    aria-selected={mode === value}
                    onClick={() => {
                      setMode(value);
                      setLast(null);
                    }}
                    className={`flex flex-1 items-center justify-center gap-2 rounded-lg px-3 py-2 text-sm font-semibold transition ${
                      mode === value
                        ? 'bg-primary-600 text-white'
                        : 'bg-gray-100 text-gray-600 hover:bg-gray-200'
                    }`}
                  >
                    {value === 'qr' ? (
                      <QrCode className="h-4 w-4" aria-hidden="true" />
                    ) : (
                      <UserRound className="h-4 w-4" aria-hidden="true" />
                    )}
                    {t(`scan.modes.${value}`)}
                  </button>
                ))}
              </div>
              {mode === 'qr' ? (
            <>
              <QrCameraScanner onDecode={(text) => void submitToken(text)} disabled={!tripId} />
              <form className="flex flex-col gap-3" onSubmit={onScan} noValidate>
              <FormField label={t('scan.trip')} htmlFor="scan-trip" required>
                <select
                  id="scan-trip"
                  className="w-full rounded-lg border border-gray-200 px-3 py-2 text-sm"
                  value={tripId}
                  onChange={(e) => {
                    setTripId(e.target.value);
                    setLast(null);
                  }}
                >
                  <option value="">{t('common.selectOption')}</option>
                  {openTrips.map((trip) => (
                    <option key={trip.id} value={trip.id}>
                      {trip.routeCode} · {t(`status.${trip.direction}`)} · {trip.busNumber} (
                      {trip.status})
                    </option>
                  ))}
                </select>
              </FormField>
              <FormField label={t('scan.token')} htmlFor="scan-token" required>
                <TextInput
                  id="scan-token"
                  dir="ltr"
                  autoComplete="off"
                  placeholder={t('scan.tokenPlaceholder')}
                  value={token}
                  onChange={(e) => setToken(e.target.value)}
                />
              </FormField>
              <button type="submit" className="btn-primary" disabled={scanning || !tripId || !token.trim()}>
                <ScanLine className="h-4 w-4" aria-hidden="true" />
                {scanning ? t('common.submitting') : t('scan.scan')}
              </button>
            </form>
              </>
              ) : (
            <div className="flex flex-col gap-3">
              <FormField label={t('scan.trip')} htmlFor="scan-trip-emp" required>
                <select
                  id="scan-trip-emp"
                  className="w-full rounded-lg border border-gray-200 px-3 py-2 text-sm"
                  value={tripId}
                  onChange={(e) => {
                    setTripId(e.target.value);
                    setLast(null);
                  }}
                >
                  <option value="">{t('common.selectOption')}</option>
                  {openTrips.map((trip) => (
                    <option key={trip.id} value={trip.id}>
                      {trip.routeCode} · {t(`status.${trip.direction}`)} · {trip.busNumber} (
                      {trip.status})
                    </option>
                  ))}
                </select>
              </FormField>
              <FormField label={t('scan.employee')} htmlFor="scan-employee" required>
                <TextInput
                  id="scan-employee"
                  autoComplete="off"
                  placeholder={t('scan.employeePlaceholder')}
                  value={empQuery}
                  onChange={(e) => {
                    setEmpQuery(e.target.value);
                    setEmpSelected(null);
                  }}
                />
              </FormField>
              {empSearching ? (
                <LoadingSpinner label={t('common.loading')} />
              ) : empResults.length > 0 ? (
                <ul className="max-h-[180px] divide-y divide-gray-50 overflow-y-auto rounded-lg border border-gray-100">
                  {empResults.map((employee) => (
                    <li key={employee.id}>
                      <button
                        type="button"
                        onClick={() => setEmpSelected(employee)}
                        className={`flex w-full items-center justify-between gap-3 px-3 py-2 text-start text-sm transition ${
                          empSelected?.id === employee.id ? 'bg-primary-50' : 'hover:bg-gray-50'
                        }`}
                      >
                        <span className="font-medium text-gray-800">{employee.fullName}</span>
                        <span dir="ltr" className="text-xs text-gray-400">
                          {employee.employeeNumber}
                        </span>
                      </button>
                    </li>
                  ))}
                </ul>
              ) : debouncedQuery.trim().length >= 2 ? (
                <p className="text-sm text-gray-500">{t('scan.noEmployees')}</p>
              ) : null}
              <button
                type="button"
                className="btn-primary"
                disabled={scanning || !tripId || !empSelected}
                onClick={onBoardEmployee}
              >
                <UserRound className="h-4 w-4" aria-hidden="true" />
                {scanning
                  ? t('common.submitting')
                  : empSelected
                    ? t('scan.boardEmployee', { name: empSelected.fullName })
                    : t('scan.boardEmployeeIdle')}
              </button>
            </div>
              )}
            </>
          )}

          {last ? (
            <div
              className={`mt-4 rounded-xl border-2 p-4 text-center ${
                last.result === 'APPROVED'
                  ? 'border-green-500 bg-green-50'
                  : 'border-red-500 bg-red-50'
              }`}
              role="status"
            >
              {last.result === 'APPROVED' ? (
                <>
                  <CheckCircle2 className="mx-auto h-10 w-10 text-green-600" aria-hidden="true" />
                  <p className="mt-1 text-lg font-bold text-green-800">{t('scan.approved')}</p>
                  <p className="mt-1 text-sm font-semibold text-green-900">{last.passengerName}</p>
                  <p className="text-xs text-green-700" dir="ltr">
                    {last.reference} · {t(`status.${last.direction}`)}
                  </p>
                </>
              ) : (
                <>
                  <XCircle className="mx-auto h-10 w-10 text-red-600" aria-hidden="true" />
                  <p className="mt-1 text-lg font-bold text-red-800">{t('scan.denied')}</p>
                  <p className="mt-1 text-sm font-mono text-red-700" dir="ltr">
                    {last.denialCode}
                  </p>
                </>
              )}
            </div>
          ) : null}
        </Card>

        <Card>
          <h2 className="mb-3 text-sm font-semibold text-gray-700">{t('scan.recentScans')}</h2>
          {!tripId ? (
            <EmptyState
              icon={<ScanLine className="h-6 w-6" aria-hidden="true" />}
              title={t('scan.pickTrip')}
              description={t('scan.pickTripDescription')}
            />
          ) : logLoading ? (
            <LoadingSpinner label={t('common.loading')} />
          ) : log.length === 0 ? (
            <EmptyState
              icon={<ScanLine className="h-6 w-6" aria-hidden="true" />}
              title={t('common.noDataTitle')}
              description={t('common.noDataDescription')}
            />
          ) : (
            <ul className="max-h-[420px] divide-y divide-gray-50 overflow-y-auto">
              {log.map((row) => (
                <li key={row.boardingId} className="flex items-center justify-between gap-3 py-2.5 text-sm">
                  <div className="min-w-0">
                    <p className="truncate font-medium text-gray-800">
                      {row.result === 'APPROVED' ? row.passengerName : t('scan.denied')}
                    </p>
                    <p className="truncate text-xs text-gray-400" dir="ltr">
                      {row.result === 'APPROVED'
                        ? row.reference
                        : row.denialCode}{' '}
                      · {new Date(row.boardedAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                    </p>
                  </div>
                  <StatusBadge value={row.result} />
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>
    </div>
  );
}
