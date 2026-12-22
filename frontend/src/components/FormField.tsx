import type { ReactNode } from 'react';
import { AlertCircle } from 'lucide-react';

export const inputClass = 'input-base';

interface FormFieldProps {
  label: string;
  htmlFor: string;
  error?: string | null;
  hint?: string;
  required?: boolean;
  children: ReactNode;
  className?: string;
}

/** Label + control + inline (incl. server envelope) field error. */
export function FormField({ label, htmlFor, error, hint, required, children, className = '' }: FormFieldProps) {
  const describedBy = error ? `${htmlFor}-error` : hint ? `${htmlFor}-hint` : undefined;
  return (
    <div className={`flex flex-col gap-1.5 ${className}`}>
      <label htmlFor={htmlFor} className="text-sm font-medium text-gray-700">
        {label}
        {required ? (
          <span className="ms-1 text-red-500" aria-hidden="true">
            *
          </span>
        ) : null}
      </label>
      <div aria-describedby={describedBy}>{children}</div>
      {hint && !error ? (
        <p id={`${htmlFor}-hint`} className="text-xs text-gray-400">
          {hint}
        </p>
      ) : null}
      {error ? (
        <p id={`${htmlFor}-error`} role="alert" className="flex items-start gap-1 text-xs font-medium text-red-600">
          <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          <span>{error}</span>
        </p>
      ) : null}
    </div>
  );
}

interface ControlProps {
  id: string;
  invalid?: boolean;
}

export function TextInput({ id, invalid, ...rest }: ControlProps & React.InputHTMLAttributes<HTMLInputElement>) {
  return <input id={id} aria-invalid={invalid || undefined} className={inputClass} {...rest} />;
}

export function TextArea({ id, invalid, ...rest }: ControlProps & React.TextareaHTMLAttributes<HTMLTextAreaElement>) {
  return <textarea id={id} aria-invalid={invalid || undefined} className={`${inputClass} min-h-[80px]`} {...rest} />;
}

export function Select({ id, invalid, children, ...rest }: ControlProps & React.SelectHTMLAttributes<HTMLSelectElement>) {
  return (
    <select id={id} aria-invalid={invalid || undefined} className={inputClass} {...rest}>
      {children}
    </select>
  );
}

export function Checkbox({ id, ...rest }: React.InputHTMLAttributes<HTMLInputElement>) {
  return (
    <input
      id={id}
      type="checkbox"
      className="h-4 w-4 rounded border-gray-300 text-primary-800 focus:ring-primary-600"
      {...rest}
    />
  );
}

export default FormField;
