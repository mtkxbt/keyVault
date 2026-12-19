import React from 'react';
import {AlertTriangle, CheckCircle2, X} from 'lucide-react';

interface InlineErrorAlertProps {
  message: string;
}

export const InlineErrorAlert: React.FC<InlineErrorAlertProps> = ({
  message,
}) => (
  <div
    role="alert"
    className="flex items-start gap-2 rounded-[11px] bg-danger-soft p-3 text-xs font-semibold text-danger"
  >
    <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
    <span>{message}</span>
  </div>
);

interface DismissibleBannerProps {
  variant: 'status' | 'error';
  message: string;
  onDismiss: () => void;
}

export const DismissibleBanner: React.FC<DismissibleBannerProps> = ({
  variant,
  message,
  onDismiss,
}) => {
  const isError = variant === 'error';
  return (
    <div
      role={isError ? 'alert' : 'status'}
      className={`flex items-center justify-between gap-3 rounded-[14px] border border-border-hairline p-4 text-xs shadow-sm ${
        isError
          ? 'bg-danger-soft font-semibold text-danger'
          : 'bg-primary-soft font-medium text-accent-ink'
      }`}
    >
      <div className="flex items-start gap-2.5 min-w-0">
        {isError ? (
          <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
        ) : (
          <CheckCircle2 className="w-4 h-4 shrink-0 mt-0.5" />
        )}
        <span>{message}</span>
      </div>
      <button
        type="button"
        onClick={onDismiss}
        aria-label={isError ? 'Close error message' : 'Close message'}
        className={`h-7 w-7 inline-flex items-center justify-center rounded-[8px] hover:bg-surface/40 transition-colors shrink-0 active:scale-95 ${
          isError ? 'text-danger' : 'text-accent-ink'
        }`}
      >
        <X className="w-3.5 h-3.5" />
      </button>
    </div>
  );
};
