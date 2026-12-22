import { useTranslation } from 'react-i18next';

type Tone = 'green' | 'amber' | 'red' | 'blue' | 'slate' | 'purple';

const toneMap: Record<Tone, string> = {
  green: 'bg-green-100 text-green-800',
  amber: 'bg-amber-100 text-amber-800',
  red: 'bg-red-100 text-red-800',
  blue: 'bg-primary-100 text-primary-800',
  slate: 'bg-gray-100 text-gray-700',
  purple: 'bg-purple-100 text-purple-800',
};

const statusTone: Record<string, Tone> = {
  AVAILABLE: 'green',
  ACTIVE: 'green',
  APPROVED: 'green',
  CONFIRMED: 'green',
  PAID: 'green',
  ASSIGNED: 'blue',
  ON_TRIP: 'blue',
  BIDIRECTIONAL: 'blue',
  PENDING: 'amber',
  WAITLISTED: 'amber',
  PENDING_TRANSPORT_REVIEW: 'amber',
  PENDING_PAYMENT: 'amber',
  PAYMENT_PENDING_VERIFICATION: 'amber',
  WAITING_LIST: 'amber',
  UNVERIFIED: 'amber',
  MAINTENANCE: 'amber',
  PAUSED: 'amber',
  SUSPENDED: 'red',
  EXPIRED: 'slate',
  REFUNDED: 'slate',
  REJECTED: 'red',
  CANCELLED: 'red',
  FAILED: 'red',
  OUT_OF_SERVICE: 'red',
  MORNING_TO_UNIVERSITY: 'purple',
  RETURN_FROM_UNIVERSITY: 'slate',
};

export function toneForStatus(value: string): Tone {
  return statusTone[value] ?? 'slate';
}

interface StatusBadgeProps {
  value: string;
  tone?: Tone;
}

export function StatusBadge({ value, tone }: StatusBadgeProps) {
  const { t } = useTranslation();
  if (!value) return null;
  const resolved: Tone = tone ?? toneForStatus(value);
  const label = t(`status.${value}`, { defaultValue: value });
  return (
    <span
      className={`inline-flex items-center whitespace-nowrap rounded-full px-2.5 py-0.5 text-xs font-medium ${toneMap[resolved]}`}
    >
      {label}
    </span>
  );
}

export default StatusBadge;
