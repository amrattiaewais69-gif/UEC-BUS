import type { ReactNode } from 'react';

interface CardProps {
  title?: string;
  actions?: ReactNode;
  children: ReactNode;
  className?: string;
  bodyClassName?: string;
}

export function Card({ title, actions, children, className = '', bodyClassName = '' }: CardProps) {
  return (
    <section className={`card ${className}`}>
      {title || actions ? (
        <header className="flex items-center justify-between gap-3 border-b border-gray-100 px-5 py-4">
          {title ? <h2 className="text-sm font-semibold text-primary-900">{title}</h2> : <span />}
          {actions ? <div className="flex items-center gap-2">{actions}</div> : null}
        </header>
      ) : null}
      <div className={`p-5 ${bodyClassName}`}>{children}</div>
    </section>
  );
}

interface StatCardProps {
  label: string;
  value: ReactNode;
  icon?: ReactNode;
  hint?: string;
  tone?: 'primary' | 'green' | 'amber' | 'red' | 'slate';
}

const toneClasses: Record<string, string> = {
  primary: 'bg-primary-50 text-primary-800',
  green: 'bg-green-50 text-green-700',
  amber: 'bg-amber-50 text-amber-700',
  red: 'bg-red-50 text-red-700',
  slate: 'bg-gray-100 text-gray-600',
};

export function StatCard({ label, value, icon, hint, tone = 'primary' }: StatCardProps) {
  return (
    <div className="card flex items-start gap-4 p-5">
      {icon ? (
        <div className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-lg ${toneClasses[tone]}`}>
          {icon}
        </div>
      ) : null}
      <div className="min-w-0">
        <p className="truncate text-xs font-medium uppercase tracking-wide text-gray-500">{label}</p>
        <p className="mt-1 text-2xl font-bold text-primary-900">{value}</p>
        {hint ? <p className="mt-1 text-xs text-gray-400">{hint}</p> : null}
      </div>
    </div>
  );
}

export default Card;
