import React, { useEffect, useMemo, useRef, useState } from 'react';
import { Loader2, Usb } from 'lucide-react';
import { isValidNumericPin } from '../crypto/vaultCrypto';
import { parseVaultEnvelopeFile } from '../storage/vaultStorage';
import type {
  ImportMode,
  ImportVaultResult,
  SealedVaultEnvelope,
  SecuritySettings,
  VaultSecret,
} from '../types/vault';
import { pinDigitsMessage } from '../constants/pinMessages';
import {
  AUTO_LOCK_OPTIONS,
  MAX_ATTEMPTS_OPTIONS,
} from '../constants/vaultOptions';
import { DismissibleBanner } from './AlertBanner';
import { ConfirmDialog } from './ConfirmDialog';
import { CustomSelect } from './CustomSelect';
import { NumericPinInput } from './NumericPinInput';
import { UsbSyncDialog } from './UsbSyncDialog';
import { isTauriRuntime } from '../utils/usbSync';

interface BackupSecurityViewProps {
  envelope: SealedVaultEnvelope;
  seedCount: number;
  secrets: VaultSecret[];
  isProcessing: boolean;
  onRotatePin: (currentPin: string, newPin: string) => Promise<void>;
  onUpdateSettings: (settings: SecuritySettings) => Promise<void>;
  onImportEnvelope: (
    envelope: SealedVaultEnvelope,
    pin: string,
    mode: ImportMode,
  ) => Promise<ImportVaultResult>;
  onWipeVault: () => Promise<void>;
}

const SectionHeader: React.FC<{ title: string; description: string }> = ({
  title,
  description,
}) => (
  <div className="space-y-2">
    <h2 className="kv-card-title">{title}</h2>
    <p className="kv-label leading-relaxed">{description}</p>
  </div>
);

const SettingsPanel: React.FC<{
  nested?: boolean;
  className?: string;
  children: React.ReactNode;
}> = ({ nested = false, className = '', children }) =>
  nested ? (
    <div className={`space-y-4 ${className}`}>{children}</div>
  ) : (
    <section
      className={`rounded-[18px] border border-border-hairline bg-surface p-6 space-y-4 ${className}`}
    >
      {children}
    </section>
  );

export const BackupSecurityView: React.FC<BackupSecurityViewProps> = ({
  envelope,
  seedCount,
  secrets,
  isProcessing,
  onRotatePin,
  onUpdateSettings,
  onImportEnvelope,
  onWipeVault,
}) => {
  const isDesktop = isTauriRuntime();
  const [usbSyncOpen, setUsbSyncOpen] = useState(false);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  useEffect(() => {
    if (!statusMessage) return;
    const timer = window.setTimeout(() => setStatusMessage(null), 5000);
    return () => window.clearTimeout(timer);
  }, [statusMessage]);

  useEffect(() => {
    if (!errorMessage) return;
    const timer = window.setTimeout(() => setErrorMessage(null), 5000);
    return () => window.clearTimeout(timer);
  }, [errorMessage]);

  // Import state
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [pendingBackup, setPendingBackup] =
    useState<SealedVaultEnvelope | null>(null);
  const [backupPin, setBackupPin] = useState('');
  const [importMode, setImportMode] = useState<ImportMode>('merge');
  const [confirmReplace, setConfirmReplace] = useState(false);

  // Rotate PIN state
  const [currentPin, setCurrentPin] = useState('');
  const [newPin, setNewPin] = useState('');
  const [confirmNewPin, setConfirmNewPin] = useState('');

  // Security policy state
  const [autoLockMinutes, setAutoLockMinutes] = useState(
    envelope.securityState.autoLockMinutes,
  );
  const [maxAttempts, setMaxAttempts] = useState(
    envelope.securityState.maxAttempts,
  );
  const [confirmWipe, setConfirmWipe] = useState(false);

  const autoLockOptions = useMemo(
    () =>
      AUTO_LOCK_OPTIONS.some((option) => option.value === autoLockMinutes)
        ? AUTO_LOCK_OPTIONS
        : [
            ...AUTO_LOCK_OPTIONS,
            {
              value: autoLockMinutes,
              label: `${autoLockMinutes} ${autoLockMinutes === 1 ? 'minute' : 'minutes'}`,
            },
          ].sort((a, b) => a.value - b.value),
    [autoLockMinutes],
  );

  const maxAttemptsOptions = useMemo(
    () =>
      MAX_ATTEMPTS_OPTIONS.some((option) => option.value === maxAttempts)
        ? MAX_ATTEMPTS_OPTIONS
        : [
            ...MAX_ATTEMPTS_OPTIONS,
            {
              value: maxAttempts,
              label: `${maxAttempts} ${maxAttempts === 1 ? 'try' : 'tries'}`,
            },
          ].sort((a, b) => a.value - b.value),
    [maxAttempts],
  );

  useEffect(() => {
    setAutoLockMinutes(envelope.securityState.autoLockMinutes);
  }, [envelope.securityState.autoLockMinutes]);

  useEffect(() => {
    setMaxAttempts(envelope.securityState.maxAttempts);
  }, [envelope.securityState.maxAttempts]);

  const handleExportBackup = () => {
    setErrorMessage(null);
    const blob = new Blob([JSON.stringify(envelope, null, 2)], {
      type: 'application/json',
    });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    const dateStamp = new Date().toISOString().slice(0, 10);
    a.href = url;
    a.download = `keyvault-backup-${dateStamp}.ksv`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(url);
    setStatusMessage('Backup downloaded.');
  };

  const handleSelectBackupFile = async (
    e: React.ChangeEvent<HTMLInputElement>,
  ) => {
    if (isProcessing) return;
    setErrorMessage(null);
    setStatusMessage(null);
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const { envelope: parsed, error } = await parseVaultEnvelopeFile(file);
      if (error || !parsed) {
        setErrorMessage(error ?? 'Invalid .ksv file.');
        return;
      }
      setPendingBackup(parsed);
      setBackupPin('');
      setImportMode('merge');
      setConfirmReplace(false);
    } finally {
      if (fileInputRef.current) fileInputRef.current.value = '';
    }
  };

  const executeImport = async (mode: ImportMode) => {
    if (!pendingBackup || isProcessing) return;
    setErrorMessage(null);
    try {
      const result = await onImportEnvelope(pendingBackup, backupPin, mode);
      setPendingBackup(null);
      setBackupPin('');
      setConfirmReplace(false);
      if (result.mode === 'merge') {
        if (result.addedCount === 0) {
          setStatusMessage('No new entries.');
        } else {
          const addedLabel =
            result.addedCount === 1 ? '1 seed' : `${result.addedCount} seeds`;
          const skippedSuffix =
            result.skippedCount > 0 ? ` (${result.skippedCount} skipped)` : '';
          setStatusMessage(`Merged ${addedLabel}${skippedSuffix}.`);
        }
      } else {
        setStatusMessage('Vault replaced.');
      }
    } catch (err) {
      setConfirmReplace(false);
      setErrorMessage(
        err instanceof Error ? err.message : 'Backup PIN failed.',
      );
    }
  };

  const handleConfirmImport = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!pendingBackup || isProcessing) return;
    setErrorMessage(null);
    if (!isValidNumericPin(backupPin)) {
      setErrorMessage(pinDigitsMessage('Backup PIN'));
      return;
    }
    if (importMode === 'replace') {
      setConfirmReplace(true);
      return;
    }
    await executeImport('merge');
  };

  const handleRotateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMessage(null);
    setStatusMessage(null);
    if (!isValidNumericPin(currentPin)) {
      setErrorMessage(pinDigitsMessage('Current PIN'));
      return;
    }
    if (!isValidNumericPin(newPin)) {
      setErrorMessage(pinDigitsMessage('New PIN'));
      return;
    }
    if (newPin !== confirmNewPin) {
      setErrorMessage('PINs do not match.');
      return;
    }
    try {
      await onRotatePin(currentPin, newPin);
      setCurrentPin('');
      setNewPin('');
      setConfirmNewPin('');
      setStatusMessage('Master PIN updated.');
    } catch (err) {
      setErrorMessage(
        err instanceof Error ? err.message : 'Current PIN is incorrect.',
      );
    }
  };

  const handleSavePolicy = async () => {
    if (isProcessing) return;
    setErrorMessage(null);
    setStatusMessage(null);
    try {
      await onUpdateSettings({ autoLockMinutes, maxAttempts });
      setStatusMessage('Policy updated.');
    } catch (err) {
      setErrorMessage(
        err instanceof Error ? err.message : 'Policy update failed.',
      );
    }
  };

  const renderBackupCards = (nested: boolean) => (
    <>
      <SettingsPanel nested={nested}>
        <SectionHeader
          title="Export"
          description="Save an encrypted .ksv file."
        />
        <button
          type="button"
          onClick={handleExportBackup}
          className="w-full h-11 inline-flex items-center justify-center rounded-full border border-primary-border bg-primary hover:bg-primary-hover px-5 text-[14px] font-semibold text-on-primary transition-colors active:scale-95"
        >
          <span>Download .ksv</span>
        </button>
      </SettingsPanel>

      <SettingsPanel nested={nested}>
        <SectionHeader
          title="Import"
          description="Merge or replace from a .ksv file."
        />

        <input
          ref={fileInputRef}
          type="file"
          accept=".ksv,.json,application/json"
          onChange={handleSelectBackupFile}
          className="hidden"
        />

        {!pendingBackup ? (
          <button
            type="button"
            onClick={() => fileInputRef.current?.click()}
            className="w-full h-11 inline-flex items-center justify-center rounded-full border border-border-hairline bg-surface px-5 text-[14px] font-semibold text-ink-secondary hover:bg-surface-subtle transition-colors active:scale-95"
          >
            <span>Select .ksv</span>
          </button>
        ) : (
          <form
            onSubmit={handleConfirmImport}
            autoComplete="off"
            className="space-y-3 animate-view-enter"
          >
            <div
              role="radiogroup"
              aria-label="Import mode"
              className="grid grid-cols-2 gap-1 rounded-full bg-surface-subtle p-1"
            >
              <button
                type="button"
                role="radio"
                aria-checked={importMode === 'merge'}
                onClick={() => setImportMode('merge')}
                className={`h-9 rounded-full text-[13px] font-semibold transition-colors ${
                  importMode === 'merge'
                    ? 'bg-surface text-ink shadow-[0_1px_2px_rgba(4,17,29,0.08)]'
                    : 'text-ink-muted hover:text-ink'
                }`}
              >
                Merge
              </button>
              <button
                type="button"
                role="radio"
                aria-checked={importMode === 'replace'}
                onClick={() => setImportMode('replace')}
                className={`h-9 rounded-full text-[13px] font-semibold transition-colors ${
                  importMode === 'replace'
                    ? 'bg-danger-soft text-danger'
                    : 'text-ink-muted hover:text-ink'
                }`}
              >
                Replace
              </button>
            </div>

            <p className="text-[12px] leading-relaxed text-ink-muted">
              {importMode === 'merge'
                ? 'Adds missing seeds.'
                : 'Replaces vault, PIN, and policy.'}
            </p>

            <NumericPinInput
              value={backupPin}
              onChange={setBackupPin}
              placeholder="Backup PIN"
              autoFocus
            />
            <div className="grid grid-cols-2 gap-2.5">
              <button
                type="button"
                onClick={() => {
                  setPendingBackup(null);
                  setBackupPin('');
                  setImportMode('merge');
                  setConfirmReplace(false);
                }}
                className="min-h-[40px] px-4 rounded-full border border-border-hairline bg-surface text-[14px] font-semibold text-ink-secondary hover:bg-surface-subtle transition-colors active:scale-95"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={isProcessing}
                aria-label={
                  isProcessing
                    ? importMode === 'merge'
                      ? 'Merging backup'
                      : 'Replacing vault'
                    : undefined
                }
                className={`min-h-[40px] inline-flex items-center justify-center rounded-full px-4 text-[14px] font-semibold disabled:opacity-60 transition-colors active:scale-95 ${
                  importMode === 'replace'
                    ? 'bg-danger-soft text-danger hover:opacity-90'
                    : 'border border-primary-border bg-primary hover:bg-primary-hover text-on-primary'
                }`}
              >
                {isProcessing ? (
                  <Loader2 className="w-4 h-4 animate-spin" />
                ) : (
                  <span>{importMode === 'merge' ? 'Merge' : 'Replace'}</span>
                )}
              </button>
            </div>
          </form>
        )}
      </SettingsPanel>
    </>
  );

  const backupSection = isDesktop ? (
    <div className="space-y-6">
      <section className="rounded-[18px] border border-border-hairline bg-surface p-6 space-y-4">
        <SectionHeader
          title="USB Sync"
          description="Sync encrypted vaults over USB."
        />
        <button
          type="button"
          onClick={() => setUsbSyncOpen(true)}
          disabled={isProcessing}
          className="w-full h-11 inline-flex items-center justify-center gap-2 rounded-full border border-primary-border bg-primary hover:bg-primary-hover px-5 text-[14px] font-semibold text-on-primary disabled:opacity-60 transition-colors active:scale-95"
        >
          <Usb className="w-4 h-4" />
          <span className="leading-none">Sync over USB</span>
        </button>
      </section>

      <section className="rounded-[18px] border border-border-hairline bg-surface p-6 space-y-6">
        <SectionHeader
          title="Advanced backup (.ksv)"
          description="Works on web, desktop, and Android."
        />
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6 items-start">
          {renderBackupCards(true)}
        </div>
      </section>

      <UsbSyncDialog
        open={usbSyncOpen}
        localEnvelope={envelope}
        localSecrets={secrets}
        isUnlocked
        onClose={() => setUsbSyncOpen(false)}
        onImportEnvelope={onImportEnvelope}
      />
    </div>
  ) : (
    <div className="grid grid-cols-1 md:grid-cols-2 gap-6 items-start">
      {renderBackupCards(false)}
    </div>
  );

  return (
    <div className="space-y-6 max-w-4xl mx-auto w-full">
      {(errorMessage || statusMessage) && (
        <DismissibleBanner
          variant={errorMessage ? 'error' : 'status'}
          message={(errorMessage ?? statusMessage) as string}
          onDismiss={() =>
            errorMessage ? setErrorMessage(null) : setStatusMessage(null)
          }
        />
      )}

      {backupSection}
      {/* Update Master PIN & Security Policy */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-6 items-start">
        {/* Rotate Master PIN */}
        <form
          onSubmit={handleRotateSubmit}
          autoComplete="off"
          className="rounded-[18px] border border-border-hairline bg-surface p-6 space-y-4"
        >
          <SectionHeader
            title="Update Master PIN"
            description="Set a new Master PIN."
          />

          <div>
            <NumericPinInput
              id="cur-pin"
              value={currentPin}
              onChange={setCurrentPin}
              placeholder="Current Master PIN"
            />
          </div>

          <div>
            <NumericPinInput
              id="next-pin"
              value={newPin}
              onChange={setNewPin}
              placeholder="New Master PIN (4-16)"
              showVisibilityToggle
            />
          </div>

          <div>
            <NumericPinInput
              id="confirm-next-pin"
              value={confirmNewPin}
              onChange={setConfirmNewPin}
              placeholder="Confirm Master PIN"
            />
          </div>

          <button
            type="submit"
            disabled={
              isProcessing ||
              !isValidNumericPin(currentPin) ||
              !newPin ||
              newPin !== confirmNewPin
            }
            aria-label={isProcessing ? 'Updating PIN' : undefined}
            className="w-full h-11 inline-flex items-center justify-center rounded-full border border-primary-border bg-primary hover:bg-primary-hover px-5 text-[14px] font-semibold text-on-primary disabled:opacity-50 disabled:cursor-not-allowed transition-colors enabled:active:scale-95"
          >
            {isProcessing ? (
              <Loader2 className="w-4 h-4 animate-spin" />
            ) : (
              <span>Update</span>
            )}
          </button>
        </form>

        {/* Security Policy */}
        <section className="rounded-[18px] border border-border-hairline bg-surface p-6 space-y-4">
          <SectionHeader
            title="Policy"
            description="Auto-lock and wipe limit."
          />

          <div>
            <CustomSelect
              id="policy-autolock"
              value={autoLockMinutes}
              options={autoLockOptions}
              onChange={setAutoLockMinutes}
              valuePrefix="Auto Lock"
              placeholder="Auto Lock"
              ariaLabel="Auto Lock"
            />
          </div>

          <div>
            <CustomSelect
              id="policy-attempts"
              value={maxAttempts}
              options={maxAttemptsOptions}
              onChange={setMaxAttempts}
              valuePrefix="Reset On Failure"
              placeholder="Reset On Failure"
              ariaLabel="Reset On Failure"
            />
          </div>

          <button
            type="button"
            onClick={() => void handleSavePolicy()}
            disabled={isProcessing}
            className="w-full h-11 rounded-full border border-border-hairline bg-surface px-5 text-[14px] font-semibold text-ink-secondary hover:bg-surface-subtle disabled:opacity-60 transition-colors active:scale-95"
          >
            Save
          </button>
        </section>
      </div>

      <div className="rounded-[18px] border border-border-hairline bg-surface p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="space-y-1.5">
          <h3 className="kv-card-title">Delete Vault</h3>
          <p className="kv-label leading-relaxed">Erases this vault.</p>
        </div>
        <button
          type="button"
          onClick={() => setConfirmWipe(true)}
          className="min-h-[40px] px-5 rounded-full bg-danger-soft text-[14px] font-semibold text-danger hover:opacity-90 transition-opacity whitespace-nowrap shrink-0 active:scale-95"
        >
          Delete
        </button>
      </div>

      <ConfirmDialog
        open={confirmReplace}
        title="Replace Vault"
        description={
          seedCount > 0
            ? `Replace ${seedCount} ${seedCount === 1 ? 'seed' : 'seeds'}, PIN, and policy?`
            : 'Replace vault, PIN, and policy?'
        }
        confirmLabel="Replace"
        isBusy={isProcessing}
        onCancel={() => setConfirmReplace(false)}
        onConfirm={async () => {
          await executeImport('replace');
        }}
      />

      <ConfirmDialog
        open={confirmWipe}
        title="Delete Vault"
        description="Delete this vault?"
        confirmLabel="Delete"
        isBusy={isProcessing}
        onCancel={() => setConfirmWipe(false)}
        onConfirm={async () => {
          await onWipeVault();
          setConfirmWipe(false);
        }}
      />
    </div>
  );
};
