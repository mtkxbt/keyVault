import React, {useEffect, useRef, useState} from 'react';
import {
  AlertTriangle,
  Loader2,
  Upload,
  Usb,
} from 'lucide-react';
import {isValidNumericPin} from '../crypto/vaultCrypto';
import type {ResolvedTheme} from '../hooks/useTheme';
import {parseVaultEnvelopeFile} from '../storage/vaultStorage';
import type {
  ImportMode,
  ImportVaultResult,
  SealedVaultEnvelope,
  SecuritySettings,
} from '../types/vault';
import {pinDigitsMessage} from '../constants/pinMessages';
import {AUTO_LOCK_OPTIONS, MAX_ATTEMPTS_OPTIONS} from '../constants/vaultOptions';
import {InlineErrorAlert} from './AlertBanner';
import {ConfirmDialog} from './ConfirmDialog';
import {CustomSelect} from './CustomSelect';
import {NumericPinInput} from './NumericPinInput';
import {ThemeToggleButton} from './ThemeToggleButton';
import {UsbSyncDialog} from './UsbSyncDialog';
import {isTauriRuntime} from '../utils/usbSync';

interface LockSetupScreenProps {
  hasExistingVault: boolean;
  envelope: SealedVaultEnvelope | null;
  errorMessage: string | null;
  isProcessing: boolean;
  resolvedTheme: ResolvedTheme;
  onToggleTheme: () => void;
  onCreateVault: (pin: string, settings: SecuritySettings) => Promise<void>;
  onUnlockVault: (pin: string) => Promise<void>;
  onImportEnvelope: (
    envelope: SealedVaultEnvelope,
    pin: string,
    mode: ImportMode,
  ) => Promise<ImportVaultResult>;
  onWipeVault: () => Promise<void>;
}

export const LockSetupScreen: React.FC<LockSetupScreenProps> = ({
  hasExistingVault,
  envelope,
  errorMessage,
  isProcessing,
  resolvedTheme,
  onToggleTheme,
  onCreateVault,
  onUnlockVault,
  onImportEnvelope,
  onWipeVault,
}) => {
  const [pin, setPin] = useState('');
  const [confirmPin, setConfirmPin] = useState('');
  const [maxAttempts, setMaxAttempts] = useState<number | null>(5);
  const [autoLockMinutes, setAutoLockMinutes] = useState<number | null>(5);
  const [localError, setLocalError] = useState<string | null>(null);
  const [showWipeConfirm, setShowWipeConfirm] = useState(false);
  const [usbSyncOpen, setUsbSyncOpen] = useState(false);
  const [showAdvancedBackup, setShowAdvancedBackup] = useState(false);
  const isDesktop = isTauriRuntime();

  const [pendingRestore, setPendingRestore] =
    useState<SealedVaultEnvelope | null>(null);
  const [restorePin, setRestorePin] = useState('');
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const [cooldownRemaining, setCooldownRemaining] = useState(0);

  useEffect(() => {
    const updateCooldown = () => {
      const target = envelope?.securityState.lockedUntilTimestamp;
      if (!target) {
        setCooldownRemaining(0);
        return;
      }
      const diff = Math.max(0, Math.ceil((target - Date.now()) / 1000));
      setCooldownRemaining(diff);
    };

    updateCooldown();
    const timer = window.setInterval(updateCooldown, 1000);
    return () => window.clearInterval(timer);
  }, [envelope?.securityState.lockedUntilTimestamp]);

  const handleSetupSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLocalError(null);
    if (!isValidNumericPin(pin)) {
      setLocalError(pinDigitsMessage('Master PIN'));
      return;
    }
    if (pin !== confirmPin) {
      setLocalError('PINs do not match.');
      return;
    }
    await onCreateVault(pin, {
      maxAttempts: maxAttempts ?? 5,
      autoLockMinutes: autoLockMinutes ?? 5,
    });
    setPin('');
    setConfirmPin('');
  };

  const handleUnlockSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLocalError(null);
    if (cooldownRemaining > 0) return;
    if (!isValidNumericPin(pin)) {
      setLocalError(pinDigitsMessage());
      return;
    }
    await onUnlockVault(pin);
    setPin('');
  };

  const handleBackupFileChange = async (
    e: React.ChangeEvent<HTMLInputElement>,
  ) => {
    setLocalError(null);
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const {envelope: parsed, error} = await parseVaultEnvelopeFile(file);
      if (error || !parsed) {
        setLocalError(
          error ?? 'Invalid .ksv backup.',
        );
        return;
      }
      setPendingRestore(parsed);
      setRestorePin('');
    } finally {
      if (fileInputRef.current) fileInputRef.current.value = '';
    }
  };

  const handleRestoreSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!pendingRestore) return;
    setLocalError(null);
    if (!isValidNumericPin(restorePin)) {
      setLocalError(pinDigitsMessage('Backup PIN'));
      return;
    }
    try {
      await onImportEnvelope(pendingRestore, restorePin, 'replace');
      setPendingRestore(null);
      setRestorePin('');
    } catch (error) {
      setRestorePin('');
      setLocalError(
        error instanceof Error
          ? error.message
          : 'Restore failed.',
      );
    }
  };

  const failedAttempts = envelope?.securityState.failedAttempts ?? 0;
  const maxAllowed = envelope?.securityState.maxAttempts ?? 5;
  const remainingAttempts = Math.max(0, maxAllowed - failedAttempts);
  const displayError = localError ?? errorMessage;

  return (
    <div className="min-h-screen bg-canvas text-ink flex flex-col justify-between">
      <header className="w-full border-b border-border-hairline bg-surface">
        <div className="max-w-[1440px] mx-auto h-16 px-4 sm:px-6 lg:px-8 flex items-center justify-between gap-4">
          <div className="flex items-center">
            <span className="font-logo text-[19px] font-semibold tracking-[-0.02em] text-ink whitespace-nowrap">
              keyVault
            </span>
          </div>
          <ThemeToggleButton
            resolvedTheme={resolvedTheme}
            onToggle={onToggleTheme}
          />
        </div>
      </header>

      <main className="w-full max-w-[1440px] mx-auto px-4 sm:px-6 lg:px-8 py-8 my-auto flex flex-col items-center gap-10">
        <section className="w-full max-w-2xl">
          <div className="text-center flex flex-col items-center">
            <h1 className="kv-page-title font-display sm:text-4xl">
              {hasExistingVault
                ? 'Unlock vault'
                : 'Create vault'}
            </h1>
          </div>
        </section>

        <section className="w-full flex justify-center">
          <div className="w-full max-w-sm rounded-[18px] border border-border-hairline bg-surface p-6">
            {pendingRestore ? (
              <form
                key="restore-form"
                onSubmit={handleRestoreSubmit}
                autoComplete="off"
                className="space-y-4 animate-view-enter"
              >
                <div className="flex items-center justify-between gap-3">
                  <div>
                    <h2 className="kv-card-title">
                      Restore backup
                    </h2>
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      setPendingRestore(null);
                      setLocalError(null);
                    }}
                    className="min-h-[40px] px-4 rounded-full border border-border-hairline bg-surface text-[14px] font-semibold text-ink-secondary hover:bg-surface-subtle transition-colors shrink-0 active:scale-95"
                  >
                    Cancel
                  </button>
                </div>

                <div>
                  <NumericPinInput
                    id="restore-pin"
                    value={restorePin}
                    onChange={setRestorePin}
                    placeholder="Master PIN (4-16)"
                    autoFocus
                    large
                  />
                </div>

                {displayError && <InlineErrorAlert message={displayError} />}

                <button
                  type="submit"
                  disabled={isProcessing}
                  aria-label={isProcessing ? 'Decrypting backup' : undefined}
                  className="w-full h-11 inline-flex items-center justify-center rounded-full border border-primary-border bg-primary hover:bg-primary-hover px-5 text-[15px] font-semibold text-on-primary disabled:opacity-60 transition-colors active:scale-95"
                >
                  {isProcessing ? (
                    <Loader2 className="w-[18px] h-[18px] animate-spin" />
                  ) : (
                    <span>Restore</span>
                  )}
                </button>
              </form>
            ) : hasExistingVault ? (
              <form
                key="unlock-form"
                onSubmit={handleUnlockSubmit}
                autoComplete="off"
                className="space-y-4 animate-view-enter"
              >
                <div className="flex flex-row flex-nowrap items-center justify-end">
                  <span className="inline-flex items-center font-mono text-[11px] font-medium tabular-nums leading-none rounded-full bg-primary-soft text-accent-ink px-2.5 py-1 whitespace-nowrap shrink-0">
                    {remainingAttempts}/{maxAllowed} left
                  </span>
                </div>

                <div>
                  <NumericPinInput
                    id="unlock-pin"
                    value={pin}
                    onChange={(nextPin) => {
                      setPin(nextPin);
                      setLocalError(null);
                    }}
                    disabled={cooldownRemaining > 0 || isProcessing}
                    placeholder="Master PIN (4-16)"
                    autoFocus
                    showVisibilityToggle
                    large
                  />
                </div>

                {cooldownRemaining > 0 && (
                  <div className="flex items-center gap-3 rounded-[11px] bg-warning-soft p-3 text-[13px] font-medium leading-relaxed text-warning">
                    <AlertTriangle className="w-4 h-4 shrink-0" />
                    <span className="font-mono tabular-nums leading-none">
                      Locked for {cooldownRemaining}s.
                    </span>
                  </div>
                )}

                {displayError && cooldownRemaining === 0 && (
                  <InlineErrorAlert message={displayError} />
                )}

                <button
                  type="submit"
                  disabled={
                    isProcessing ||
                    cooldownRemaining > 0 ||
                    !isValidNumericPin(pin)
                  }
                  aria-label={isProcessing ? 'Unlocking vault' : undefined}
                  className="w-full h-11 inline-flex items-center justify-center rounded-full border border-primary-border bg-primary hover:bg-primary-hover px-5 text-[15px] font-semibold text-on-primary disabled:opacity-60 transition-colors active:scale-95"
                >
                  {isProcessing ? (
                    <Loader2 className="w-[18px] h-[18px] animate-spin" />
                  ) : (
                    <span>Unlock</span>
                  )}
                </button>

                <div className="pt-4 border-t border-divider-soft flex items-center justify-between gap-3">
                  <button
                    type="button"
                    onClick={() => setShowWipeConfirm(true)}
                    className="h-9 inline-flex items-center justify-center rounded-full bg-danger-soft px-3.5 text-[13px] font-medium text-danger hover:opacity-90 transition-opacity active:scale-95"
                  >
                    <span>Reset</span>
                  </button>
                  <span className="text-[12px] text-ink-muted font-mono tabular-nums">
                    Auto-lock: {envelope?.securityState.autoLockMinutes ?? 5}m
                  </span>
                </div>
              </form>
            ) : (
              <form
                key="setup-form"
                onSubmit={handleSetupSubmit}
                autoComplete="off"
                className="space-y-4 animate-view-enter"
              >
                <div className="flex items-center justify-end gap-4">
                  <input
                    ref={fileInputRef}
                    type="file"
                    accept=".ksv,.json,application/json"
                    onChange={handleBackupFileChange}
                    className="hidden"
                  />
                  {isDesktop ? (
                    <div className="w-full space-y-2">
                      <div className="flex items-center justify-end gap-2">
                        <button
                          type="button"
                          onClick={() => setUsbSyncOpen(true)}
                          disabled={isProcessing}
                          className="h-10 inline-flex items-center gap-1.5 rounded-full border border-primary-border bg-primary px-4 text-xs font-semibold text-on-primary hover:bg-primary-hover disabled:opacity-60 transition-colors whitespace-nowrap active:scale-95"
                        >
                          <Usb className="w-3.5 h-3.5" />
                          <span className="leading-none">Restore over USB</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => setShowAdvancedBackup((value) => !value)}
                          aria-expanded={showAdvancedBackup}
                          className="h-10 inline-flex items-center gap-1.5 rounded-full border border-border-hairline bg-surface px-4 text-xs font-semibold text-ink-secondary hover:bg-surface-subtle hover:text-accent-ink transition-colors whitespace-nowrap active:scale-95"
                        >
                          Advanced
                        </button>
                      </div>
                      {showAdvancedBackup && (
                        <div className="flex justify-end">
                          <button
                            type="button"
                            onClick={() => fileInputRef.current?.click()}
                            className="h-10 inline-flex items-center gap-1.5 rounded-full border border-border-hairline bg-surface px-4 text-xs font-semibold text-ink-secondary hover:bg-surface-subtle hover:text-accent-ink transition-colors whitespace-nowrap active:scale-95"
                          >
                            <Upload className="w-3.5 h-3.5" />
                            <span className="leading-none">Restore .ksv</span>
                          </button>
                        </div>
                      )}
                    </div>
                  ) : (
                    <button
                      type="button"
                      onClick={() => fileInputRef.current?.click()}
                      className="h-10 inline-flex items-center gap-1.5 rounded-full border border-border-hairline bg-surface px-4 text-xs font-semibold text-ink-secondary hover:bg-surface-subtle hover:text-accent-ink transition-colors whitespace-nowrap active:scale-95"
                    >
                      <Upload className="w-3.5 h-3.5" />
                      <span className="leading-none">Restore .ksv</span>
                    </button>
                  )}
                </div>

                <div>
                  <NumericPinInput
                    id="setup-pin"
                    value={pin}
                    onChange={(nextPin) => {
                      setPin(nextPin);
                      setLocalError(null);
                    }}
                    placeholder="Master PIN (4-16)"
                    showVisibilityToggle
                    large
                  />
                </div>

                <div>
                  <NumericPinInput
                    id="confirm-pin"
                    value={confirmPin}
                    onChange={(nextPin) => {
                      setConfirmPin(nextPin);
                      setLocalError(null);
                    }}
                    placeholder="Confirm Master PIN"
                    large
                  />
                </div>

                <div className="grid grid-cols-1 gap-4">
                  <div>
                    <CustomSelect
                      id="auto-lock-select"
                      value={autoLockMinutes}
                      options={AUTO_LOCK_OPTIONS}
                      onChange={setAutoLockMinutes}
                      placeholder="Auto Lock"
                      ariaLabel="Auto Lock"
                    />
                  </div>
                  <div>
                    <CustomSelect
                      id="max-attempts-select"
                      value={maxAttempts}
                      options={MAX_ATTEMPTS_OPTIONS}
                      onChange={setMaxAttempts}
                      placeholder="Reset On Failure"
                      ariaLabel="Reset On Failure"
                    />
                  </div>
                </div>

                {displayError && <InlineErrorAlert message={displayError} />}

                <button
                  type="submit"
                  disabled={isProcessing}
                  aria-label={isProcessing ? 'Initializing vault' : undefined}
                  className="w-full h-11 inline-flex items-center justify-center rounded-full border border-primary-border bg-primary hover:bg-primary-hover px-5 text-[15px] font-semibold text-on-primary disabled:opacity-60 transition-colors active:scale-95"
                >
                  {isProcessing ? (
                    <Loader2 className="w-[18px] h-[18px] animate-spin" />
                  ) : (
                    <span>Initialize</span>
                  )}
                </button>
              </form>
            )}
          </div>
        </section>
      </main>

      <ConfirmDialog
        open={showWipeConfirm}
        title="Reset Vault"
        description="Delete this vault?"
        confirmLabel="Reset"
        isBusy={isProcessing}
        onCancel={() => setShowWipeConfirm(false)}
        onConfirm={async () => {
          await onWipeVault();
          setShowWipeConfirm(false);
        }}
      />

      {isDesktop && (
        <UsbSyncDialog
          open={usbSyncOpen}
          localEnvelope={null}
          localSecrets={[]}
          isUnlocked={false}
          onClose={() => setUsbSyncOpen(false)}
          onImportEnvelope={onImportEnvelope}
        />
      )}
    </div>
  );
};
