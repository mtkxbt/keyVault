import React, {useEffect, useRef, useState} from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Loader2,
  Usb,
} from 'lucide-react';
import {
  VaultCorruptionError,
  isValidNumericPin,
  unlockVaultEnvelope,
} from '../crypto/vaultCrypto';
import type {
  ImportMode,
  ImportVaultResult,
  SealedVaultEnvelope,
  VaultSecret,
} from '../types/vault';
import {
  cancelUsbSync,
  exchangeUsbVault,
  getIncomingPinThrottleUntil,
  recordIncomingPinFailure,
  resetIncomingPinThrottle,
  usbSyncErrorMessage,
} from '../utils/usbSync';
import {pinDigitsMessage} from '../constants/pinMessages';
import {mergeVaultSecrets} from '../utils/vaultMerge';
import {InlineErrorAlert} from './AlertBanner';
import {ConfirmDialog} from './ConfirmDialog';
import {NumericPinInput} from './NumericPinInput';

interface UsbSyncDialogProps {
  open: boolean;
  localEnvelope: SealedVaultEnvelope | null;
  localSecrets: VaultSecret[];
  isUnlocked: boolean;
  onClose: () => void;
  onImportEnvelope: (
    envelope: SealedVaultEnvelope,
    pin: string,
    mode: ImportMode,
  ) => Promise<ImportVaultResult>;
}

type SyncPhase =
  | 'connecting'
  | 'pin'
  | 'verifying'
  | 'preview'
  | 'applying'
  | 'done'
  | 'error';

interface SyncPreview {
  remoteCount: number;
  localCount: number;
  addedCount: number;
  skippedCount: number;
  totalCount: number;
  canMerge: boolean;
}

function countLabel(count: number): string {
  return count === 1 ? '1 entry' : `${count} entries`;
}

export const UsbSyncDialog: React.FC<UsbSyncDialogProps> = ({
  open,
  localEnvelope,
  localSecrets,
  isUnlocked,
  onClose,
  onImportEnvelope,
}) => {
  const [phase, setPhase] = useState<SyncPhase>('connecting');
  const [attempt, setAttempt] = useState(0);
  const [remoteEnvelope, setRemoteEnvelope] =
    useState<SealedVaultEnvelope | null>(null);
  const [pin, setPin] = useState('');
  const [pinError, setPinError] = useState<string | null>(null);
  const [throttleUntil, setThrottleUntil] = useState<number | null>(null);
  const [throttleRemaining, setThrottleRemaining] = useState(0);
  const [verifiedPin, setVerifiedPin] = useState<string | null>(null);
  const [preview, setPreview] = useState<SyncPreview | null>(null);
  const [mode, setMode] = useState<ImportMode>('merge');
  const [confirmReplace, setConfirmReplace] = useState(false);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [statusText, setStatusText] = useState('Connecting...');
  const runTokenRef = useRef(0);
  const exchangeInFlightRef = useRef<number | null>(null);
  const exchangeCompletedRef = useRef(false);

  const resetDialogState = () => {
    setRemoteEnvelope(null);
    setPin('');
    setVerifiedPin(null);
    setPreview(null);
    setConfirmReplace(false);
    setErrorMessage(null);
    setPinError(null);
    setStatusMessage(null);
  };

  /** Successful sync: exchange or import finished; do not cancel USB. */
  const completeSyncSuccess = () => {
    exchangeCompletedRef.current = true;
    exchangeInFlightRef.current = null;
    runTokenRef.current += 1;
    resetDialogState();
    onClose();
  };

  const dismissDialog = () => {
    runTokenRef.current += 1;
    if (exchangeInFlightRef.current !== null) {
      exchangeInFlightRef.current = null;
      cancelUsbSync();
    }
    resetDialogState();
    onClose();
  };

  const handleClose = () => {
    if (phase === 'verifying' || phase === 'applying') return;
    dismissDialog();
  };

  useEffect(() => {
    if (!open) return;
    const token = ++runTokenRef.current;
    setPhase('connecting');
    setStatusText('Connecting...');
    setRemoteEnvelope(null);
    setPin('');
    setPinError(null);
    const activeThrottle = getIncomingPinThrottleUntil();
    setThrottleUntil(activeThrottle > 0 ? activeThrottle : null);
    setVerifiedPin(null);
    setPreview(null);
    setMode(localEnvelope && isUnlocked ? 'merge' : 'replace');
    setStatusMessage(null);
    setErrorMessage(null);
    setConfirmReplace(false);

    exchangeCompletedRef.current = false;
    exchangeInFlightRef.current = token;
    void exchangeUsbVault(localEnvelope)
      .then((result) => {
        if (exchangeInFlightRef.current === token) {
          exchangeInFlightRef.current = null;
        }
        if (token !== runTokenRef.current) return;
        exchangeCompletedRef.current = true;
        if (!result.remoteHasVault || !result.remoteEnvelope) {
          if (localEnvelope) {
            completeSyncSuccess();
          } else {
            setErrorMessage(
              'Other device has no vault yet.',
            );
            setPhase('error');
          }
          return;
        }
        setRemoteEnvelope(result.remoteEnvelope);
        setMode(localEnvelope && isUnlocked ? 'merge' : 'replace');
        setPhase('pin');
      })
      .catch((error: unknown) => {
        if (exchangeInFlightRef.current === token) {
          exchangeInFlightRef.current = null;
        }
        if (token !== runTokenRef.current) return;
        const message = usbSyncErrorMessage(error);
        if (/cancel/i.test(message)) {
          return;
        }
        setErrorMessage(message);
        setPhase('error');
      });

    return () => {
      runTokenRef.current += 1;
      if (
        exchangeInFlightRef.current === token &&
        !exchangeCompletedRef.current
      ) {
        exchangeInFlightRef.current = null;
        cancelUsbSync();
      }
    };
  }, [open, attempt]);

  useEffect(() => {
    if (!throttleUntil) {
      setThrottleRemaining(0);
      return;
    }
    const tick = () => {
      const remaining = Math.max(
        0,
        Math.ceil((throttleUntil - Date.now()) / 1000),
      );
      setThrottleRemaining(remaining);
      if (remaining === 0) {
        setThrottleUntil(null);
      }
    };
    tick();
    const timer = window.setInterval(tick, 500);
    return () => window.clearInterval(timer);
  }, [throttleUntil]);

  useEffect(() => {
    if (!open) return;
    const abortOnBackground = () => {
      if (exchangeCompletedRef.current) return;
      runTokenRef.current += 1;
      if (exchangeInFlightRef.current !== null) {
        exchangeInFlightRef.current = null;
        cancelUsbSync();
      }
      setRemoteEnvelope(null);
      setPin('');
      setVerifiedPin(null);
      setPreview(null);
      setConfirmReplace(false);
      setErrorMessage(null);
      setPinError(null);
      onClose();
    };
    const handleVisibility = () => {
      if (document.visibilityState === 'hidden') {
        abortOnBackground();
      }
    };
    document.addEventListener('visibilitychange', handleVisibility);
    return () => {
      document.removeEventListener('visibilitychange', handleVisibility);
    };
  }, [open, onClose]);


  const handleVerifyPin = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!remoteEnvelope || phase !== 'pin') return;
    if (throttleRemaining > 0 || getIncomingPinThrottleUntil() > Date.now()) {
      return;
    }
    setPinError(null);
    if (!isValidNumericPin(pin)) {
      setPinError(
        pinDigitsMessage('Incoming PIN'),
      );
      return;
    }
    const token = runTokenRef.current;
    const submittedPin = pin;
    setPhase('verifying');
    try {
      const {secrets: incomingSecrets} = await unlockVaultEnvelope(
        submittedPin,
        remoteEnvelope,
      );
      if (token !== runTokenRef.current) return;
      const canMerge = Boolean(localEnvelope && isUnlocked);
      const merged = canMerge
        ? mergeVaultSecrets(localSecrets, incomingSecrets)
        : null;
      setPreview({
        remoteCount: incomingSecrets.length,
        localCount: localSecrets.length,
        addedCount: merged ? merged.addedCount : incomingSecrets.length,
        skippedCount: merged ? merged.skippedCount : 0,
        totalCount: merged ? merged.merged.length : incomingSecrets.length,
        canMerge,
      });
      setVerifiedPin(submittedPin);
      setMode(canMerge ? 'merge' : 'replace');
      resetIncomingPinThrottle();
      setThrottleUntil(null);
      setPhase('preview');
    } catch (error) {
      if (token !== runTokenRef.current) return;
      if (error instanceof VaultCorruptionError) {
        setPinError(
          'Incoming vault is corrupted.',
        );
        setPhase('pin');
        return;
      }
      const nextThrottleUntil = recordIncomingPinFailure();
      setThrottleUntil(nextThrottleUntil > 0 ? nextThrottleUntil : null);
      setPin('');
      setPinError('Incorrect incoming vault PIN.');
      setPhase('pin');
    }
  };

  const applySync = async (selectedMode: ImportMode, skipConfirm = false) => {
    if (!remoteEnvelope || !verifiedPin || phase !== 'preview' || !preview) {
      return;
    }
    if (
      selectedMode === 'replace' &&
      preview.canMerge &&
      !skipConfirm &&
      !confirmReplace
    ) {
      setConfirmReplace(true);
      return;
    }
    setConfirmReplace(false);
    if (selectedMode === 'merge' && !preview.canMerge) return;
    const token = runTokenRef.current;
    setErrorMessage(null);
    setPhase('applying');
    setStatusText(
      selectedMode === 'merge'
        ? 'Adding missing...'
        : preview.canMerge
          ? 'Replacing vault...'
          : 'Restoring vault...',
    );
    try {
      const result = await onImportEnvelope(
        remoteEnvelope,
        verifiedPin,
        selectedMode,
      );
      if (token !== runTokenRef.current) return;
      completeSyncSuccess();
    } catch (error) {
      if (token !== runTokenRef.current) return;
      setErrorMessage(
        error instanceof Error
          ? error.message
          : 'Could not apply vault.',
      );
      setPhase('preview');
    }
  };

  if (!open) return null;

  const busy =
    phase === 'connecting' || phase === 'verifying' || phase === 'applying';

  return (
    <>
      <div
        className="fixed inset-0 z-50 flex items-center justify-center bg-backdrop p-4 animate-modal-backdrop"
        role="dialog"
        aria-modal="true"
        aria-labelledby="usb-sync-dialog-title"
        onClick={() => {
          if (!busy) handleClose();
        }}
      >
        <div
          className="w-full max-w-md rounded-[18px] border border-border-hairline bg-surface p-6 space-y-4 animate-modal-panel"
          onClick={(e) => e.stopPropagation()}
        >
          <div className="flex items-center gap-3">
            <div className="h-10 w-10 rounded-full bg-primary-soft text-accent-ink inline-flex items-center justify-center shrink-0">
              <Usb className="w-5 h-5" />
            </div>
            <div className="space-y-1 min-w-0">
              <h2
                id="usb-sync-dialog-title"
                className="kv-section-title"
              >
                Sync over USB
              </h2>
              <p className="kv-label leading-relaxed">
                Only encrypted envelopes cross the cable.
              </p>
            </div>
          </div>

          {phase === 'connecting' && (
            <div className="space-y-3">
              <div className="flex items-center gap-3 rounded-[11px] bg-surface-subtle p-3 text-[13px] text-ink-secondary">
                <Loader2 className="w-4 h-4 animate-spin text-accent-ink shrink-0" />
                <span className="leading-none">{statusText}</span>
              </div>
              <p className="kv-label leading-relaxed">
                Connect with a data cable. Keep both unlocked.
              </p>
              <button
                type="button"
                onClick={handleClose}
                className="w-full min-h-[40px] rounded-full border border-border-hairline bg-surface px-4 text-[14px] font-semibold text-ink-secondary hover:bg-surface-subtle transition-colors active:scale-95"
              >
                Cancel
              </button>
            </div>
          )}

          {phase === 'pin' && (
            <form
              onSubmit={handleVerifyPin}
              autoComplete="off"
              className="space-y-3.5"
            >
              <div className="rounded-[11px] bg-surface-subtle p-3 space-y-1">
                <p className="text-[13px] font-semibold text-ink">
                  {localEnvelope
                    ? 'Vault received'
                    : 'Ready to restore'}
                </p>
                <p className="kv-label leading-relaxed">
                  {localEnvelope
                    ? 'Enter the other vault PIN.'
                    : 'Enter the incoming PIN.'}
                </p>
              </div>

              <NumericPinInput
                value={pin}
                onChange={(nextPin) => {
                  setPin(nextPin);
                  setPinError(null);
                }}
                placeholder="Incoming vault PIN"
                disabled={throttleRemaining > 0 || phase !== 'pin'}
                autoFocus
                showVisibilityToggle
              />

              {throttleRemaining > 0 && (
                <div className="flex items-center gap-3 rounded-[11px] bg-warning-soft p-3 text-xs font-medium text-warning">
                  <AlertTriangle className="w-4 h-4 shrink-0" />
                  <span className="font-mono tabular-nums leading-none">
                    Try again in {throttleRemaining}s.
                  </span>
                </div>
              )}

              {pinError && throttleRemaining === 0 && (
                <InlineErrorAlert message={pinError} />
              )}

              <p className="text-[12px] leading-relaxed text-ink-muted">
                Incoming PIN tries do not affect this vault.
              </p>

              <div className="grid grid-cols-2 gap-3">
                <button
                  type="button"
                  onClick={handleClose}
                  className="min-h-[40px] rounded-full border border-border-hairline bg-surface px-4 text-[14px] font-semibold text-ink-secondary hover:bg-surface-subtle transition-colors active:scale-95"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={throttleRemaining > 0 || !isValidNumericPin(pin)}
                  className="min-h-[40px] inline-flex items-center justify-center rounded-full border border-primary-border bg-primary hover:bg-primary-hover px-4 text-[14px] font-semibold text-on-primary disabled:opacity-50 disabled:cursor-not-allowed transition-colors enabled:active:scale-95"
                >
                  Verify PIN
                </button>
              </div>
            </form>
          )}

          {phase === 'verifying' && (
            <div className="flex items-center gap-2.5 rounded-[11px] bg-surface-subtle p-3 text-[13px] text-ink-secondary">
              <Loader2 className="w-4 h-4 animate-spin text-accent-ink shrink-0" />
              <span className="leading-none">Verifying PIN...</span>
            </div>
          )}

          {phase === 'preview' && preview && (
            <div className="space-y-3.5">
              {preview.canMerge ? (
                <div className="space-y-1.5 rounded-[11px] bg-surface-subtle p-3 text-xs text-ink-secondary">
                  <div className="flex items-center justify-between gap-3">
                    <span>On this device</span>
                    <span className="font-mono tabular-nums text-ink">
                      {countLabel(preview.localCount)}
                    </span>
                  </div>
                  <div className="flex items-center justify-between gap-3">
                    <span>Incoming vault</span>
                    <span className="font-mono tabular-nums text-ink">
                      {countLabel(preview.remoteCount)}
                    </span>
                  </div>
                  <div className="flex items-center justify-between gap-3">
                    <span>Missing entries to add</span>
                    <span className="font-mono tabular-nums text-ink">
                      {preview.addedCount}
                    </span>
                  </div>
                  <div className="flex items-center justify-between gap-3">
                    <span>Duplicates skipped</span>
                    <span className="font-mono tabular-nums text-ink">
                      {preview.skippedCount}
                    </span>
                  </div>
                  <div className="flex items-center justify-between gap-3 pt-1 border-t border-divider-soft">
                    <span>Total after merge</span>
                    <span className="font-mono tabular-nums text-ink">
                      {preview.totalCount}
                    </span>
                  </div>
                </div>
              ) : (
                <div className="rounded-[11px] bg-surface-subtle p-3 text-xs text-ink-secondary">
                  Incoming vault has{' '}
                  <span className="font-mono tabular-nums text-ink">
                    {countLabel(preview.remoteCount)}
                  </span>
                  . Restore uses its PIN and policy.
                </div>
              )}

              {preview.canMerge && (
                <>
                  <div
                    role="radiogroup"
                    aria-label="Sync mode"
                    className="grid grid-cols-2 gap-1 rounded-full bg-surface-subtle p-1"
                  >
                    <button
                      type="button"
                      role="radio"
                      aria-checked={mode === 'merge'}
                      onClick={() => setMode('merge')}
                      className={`h-9 rounded-full text-[13px] font-semibold transition-colors ${
                        mode === 'merge'
                          ? 'bg-surface text-ink shadow-[0_1px_2px_rgba(4,17,29,0.08)]'
                          : 'text-ink-muted hover:text-ink'
                      }`}
                    >
                      Add missing
                    </button>
                    <button
                      type="button"
                      role="radio"
                      aria-checked={mode === 'replace'}
                      onClick={() => setMode('replace')}
                      className={`h-9 rounded-full text-[13px] font-semibold transition-colors ${
                        mode === 'replace'
                          ? 'bg-danger-soft text-danger'
                          : 'text-ink-muted hover:text-ink'
                      }`}
                    >
                      Replace
                    </button>
                  </div>
                  <p className="text-[12px] leading-relaxed text-ink-muted">
                    {mode === 'merge'
                      ? 'Adds missing seeds. Keeps PIN and policy.'
                      : 'Replaces seeds, PIN, and policy.'}
                  </p>
                </>
              )}

              {errorMessage && <InlineErrorAlert message={errorMessage} />}

              <div className="grid grid-cols-2 gap-3">
                <button
                  type="button"
                  onClick={handleClose}
                  className="min-h-[40px] rounded-full border border-border-hairline bg-surface px-4 text-[14px] font-semibold text-ink-secondary hover:bg-surface-subtle transition-colors active:scale-95"
                >
                  Cancel
                </button>
                <button
                  type="button"
                  onClick={() =>
                    void applySync(preview.canMerge ? mode : 'replace')
                  }
                  className={`min-h-[40px] inline-flex items-center justify-center rounded-full px-4 text-[14px] font-semibold transition-colors active:scale-95 ${
                    preview.canMerge && mode === 'replace'
                      ? 'bg-danger-soft text-danger hover:opacity-90'
                      : 'border border-primary-border bg-primary hover:bg-primary-hover text-on-primary'
                  }`}
                >
                  {!preview.canMerge
                    ? 'Restore vault'
                    : mode === 'merge'
                      ? 'Add missing'
                      : 'Replace'}
                </button>
              </div>
            </div>
          )}

          {phase === 'applying' && (
            <div className="space-y-3">
              <div className="flex items-center gap-3 rounded-[11px] bg-surface-subtle p-3 text-[13px] text-ink-secondary">
                <Loader2 className="w-4 h-4 animate-spin text-accent-ink shrink-0" />
                <span className="leading-none">{statusText}</span>
              </div>
              <p className="kv-label leading-relaxed">
                Keep the cable connected.
              </p>
            </div>
          )}

          {phase === 'done' && (
            <div className="space-y-3">
              <div className="flex items-center gap-2.5 rounded-[11px] bg-verified-soft p-3 text-xs font-semibold text-verified">
                <CheckCircle2 className="w-4 h-4 shrink-0" />
                <span className="leading-none">{statusMessage}</span>
              </div>
              <button
                type="button"
                onClick={handleClose}
                className="w-full min-h-[40px] rounded-full border border-primary-border bg-primary hover:bg-primary-hover px-4 text-[14px] font-semibold text-on-primary transition-colors active:scale-95"
              >
                Close
              </button>
            </div>
          )}

          {phase === 'error' && (
            <div className="space-y-3">
              <InlineErrorAlert
                message={errorMessage ?? 'USB sync failed.'}
              />
              <div className="grid grid-cols-2 gap-3">
                <button
                  type="button"
                  onClick={handleClose}
                  className="min-h-[40px] rounded-full border border-border-hairline bg-surface px-4 text-[14px] font-semibold text-ink-secondary hover:bg-surface-subtle transition-colors active:scale-95"
                >
                  Close
                </button>
                <button
                  type="button"
                  onClick={() => setAttempt((value) => value + 1)}
                  className="min-h-[40px] rounded-full border border-primary-border bg-primary hover:bg-primary-hover px-4 text-[14px] font-semibold text-on-primary transition-colors active:scale-95"
                >
                  Try again
                </button>
              </div>
            </div>
          )}
        </div>
      </div>

      <ConfirmDialog
        open={confirmReplace}
        title="Replace Vault"
        description={`Replace ${countLabel(localSecrets.length)}, PIN, and policy?`}
        confirmLabel="Replace"
        isBusy={phase === 'applying'}
        onCancel={() => setConfirmReplace(false)}
        onConfirm={() => {
          void applySync('replace', true);
        }}
      />
    </>
  );
};
