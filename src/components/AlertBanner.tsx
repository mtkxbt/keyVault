import React from 'react';
import {createPortal} from 'react-dom';
import {AlertTriangle, CheckCircle2, X} from 'lucide-react';

interface InlineErrorAlertProps {
  message: string;
}

export const InlineErrorAlert: React.FC<InlineErrorAlertProps> = ({
  message,
}) => (
  <div
    role="alert"
    className="flex items-center gap-3 rounded-[11px] bg-danger-soft p-3 text-[13px] font-semibold leading-relaxed text-danger"
  >
    <AlertTriangle className="w-4 h-4 shrink-0" />
    <span className="leading-none">{message}</span>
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
  const toast = (
    <div className="fixed bottom-6 inset-x-4 z-50 flex justify-center pointer-events-none">
      <div
        role={isError ? 'alert' : 'status'}
        className="pointer-events-auto w-full max-w-md flex items-center justify-between gap-3 rounded-[14px] border border-border-hairline bg-surface px-4 py-3 text-[14px] shadow-md animate-modal-panel"
      >
        <div className="flex items-center gap-2 min-w-0">
          {isError ? (
            <AlertTriangle className="w-4 h-4 text-danger shrink-0" />
          ) : (
            <CheckCircle2 className="w-4 h-4 text-accent-ink shrink-0" />
          )}
          <span
            className={`leading-none ${
              isError ? 'font-semibold text-danger' : 'font-medium text-ink'
            }`}
          >
            {message}
          </span>
        </div>
        <button
          type="button"
          onClick={onDismiss}
          aria-label={isError ? 'Close error message' : 'Close message'}
          className="h-7 w-7 inline-flex items-center justify-center rounded-[8px] text-ink-muted hover:text-ink hover:bg-surface-subtle transition-colors shrink-0 active:scale-95"
        >
          <X className="w-3.5 h-3.5" />
        </button>
      </div>
    </div>
  );

  if (typeof document === 'undefined') return toast;
  return createPortal(toast, document.body);
};
