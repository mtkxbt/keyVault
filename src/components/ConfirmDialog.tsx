import React, {useEffect} from 'react';
import {Loader2} from 'lucide-react';

interface ConfirmDialogProps {
  open: boolean;
  title: string;
  description: string;
  confirmLabel?: string;
  cancelLabel?: string;
  isBusy?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

export const ConfirmDialog: React.FC<ConfirmDialogProps> = ({
  open,
  title,
  description,
  confirmLabel = 'Delete',
  cancelLabel = 'Cancel',
  isBusy = false,
  onConfirm,
  onCancel,
}) => {
  useEffect(() => {
    if (!open) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !isBusy) {
        onCancel();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, isBusy, onCancel]);

  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-backdrop p-4 animate-modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-labelledby="confirm-dialog-title"
      onClick={() => {
        if (!isBusy) onCancel();
      }}
    >
      <div
        className="w-full max-w-sm rounded-[18px] border border-border-hairline bg-surface p-6 shadow-md space-y-5 animate-modal-panel"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="space-y-2">
          <h3
            id="confirm-dialog-title"
            className="text-[17px] font-semibold leading-[1.375] tracking-[-0.022em] text-ink"
          >
            {title}
          </h3>
          <p className="text-[14px] text-ink-muted leading-relaxed">
            {description}
          </p>
        </div>

        <div className="grid grid-cols-2 gap-2.5">
          <button
            type="button"
            disabled={isBusy}
            onClick={onCancel}
            className="min-h-[40px] rounded-full border border-border-hairline bg-surface px-4 text-[14px] font-semibold text-ink-secondary hover:bg-surface-subtle disabled:opacity-60 transition-colors active:scale-95"
          >
            {cancelLabel}
          </button>
          <button
            type="button"
            disabled={isBusy}
            onClick={onConfirm}
            aria-label={isBusy ? confirmLabel : undefined}
            className="min-h-[40px] inline-flex items-center justify-center rounded-full bg-danger-fill px-4 text-[14px] font-semibold text-white hover:opacity-90 disabled:opacity-60 transition-opacity active:scale-95"
          >
            {isBusy ? (
              <Loader2 className="w-4 h-4 animate-spin" />
            ) : (
              <span>{confirmLabel}</span>
            )}
          </button>
        </div>
      </div>
    </div>
  );
};
