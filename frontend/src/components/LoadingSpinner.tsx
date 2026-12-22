interface LoadingSpinnerProps {
  label?: string;
  className?: string;
}

export function LoadingSpinner({ label, className = '' }: LoadingSpinnerProps) {
  return (
    <div className={`flex items-center justify-center gap-3 py-10 ${className}`} role="status">
      <span
        className={`h-8 w-8 animate-spin rounded-full border-2 border-gray-200 border-t-primary-600 ${className}`}
        aria-hidden="true"
      />
      {label ? <span className="text-sm text-gray-500">{label}</span> : null}
    </div>
  );
}

export default LoadingSpinner;
