import React, {useEffect, useRef, useState} from 'react';
import {Loader2} from 'lucide-react';
import {
  PIN_MAX_LENGTH,
  PIN_MIN_LENGTH,
  isValidNumericPin,
} from '../crypto/vaultCrypto';
import {parseVaultEnvelopeFile} from '../storage/vaultStorage';
import type {SealedVaultEnvelope, SecuritySettings} from '../types/vault';
import {DismissibleBanner} from './AlertBanner';
import {ConfirmDialog} from './ConfirmDialog';
import {CustomSelect, type SelectOption} from './CustomSelect';
import {NumericPinInput} from './NumericPinInput';

interface BackupSecurityViewProps {
  envelope: SealedVaultEnvelope;
  isProcessing: boolean;
  onRotatePin: (currentPin: string, newPin: string) => Promise<void>;
  onUpdateSettings: (settings: SecuritySettings) => Promise<void>;
  onImportEnvelope: (envelope: SealedVaultEnvelope, pin: string) => Promise<void>;
  onWipeVault: () => Promise<void>;
}

const AUTO_LOCK_OPTIONS: Array<SelectOption<number>> = [
  {value: 1, label: '1 minute'},
  {value: 5, label: '5 minutes'},
  {value: 15, label: '15 minutes'},
];

const MAX_ATTEMPTS_OPTIONS: Array<SelectOption<number>> = [
  {value: 3, label: '3 tries'},
  {value: 5, label: '5 tries'},
  {value: 10, label: '10 tries'},
];

const SectionHeader: React.FC<{title: string; description: string}> = ({
  title,
  description,
}) => (
  <div className="space-y-1.5">
    <h2 className="text-[17px] font-semibold tracking-[-0.022em] text-ink">
      {title}
    </h2>
    <p className="text-xs text-ink-muted leading-relaxed">{description}</p>
  </div>
);

export const BackupSecurityView: React.FC<BackupSecurityViewProps> = ({
  envelope,
  isProcessing,
  onRotatePin,
  onUpdateSettings,
  onImportEnvelope,
  onWipeVault,
}) => {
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
  const [pendingBackup, setPendingBackup] = useState<SealedVaultEnvelope | null>(
    null,
  );
  const [backupPin, setBackupPin] = useState('');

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
    setStatusMessage('Encrypted .ksv backup downloaded.');
  };

  const handleSelectBackupFile = async (
    e: React.ChangeEvent<HTMLInputElement>,
  ) => {
    setErrorMessage(null);
    setStatusMessage(null);
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const {envelope: parsed, error} = await parseVaultEnvelopeFile(file);
      if (error || !parsed) {
        setErrorMessage(error ?? 'Invalid .ksv backup format.');
        return;
      }
      setPendingBackup(parsed);
      setBackupPin('');
    } finally {
      if (fileInputRef.current) fileInputRef.current.value = '';
    }
  };

  const handleConfirmImport = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!pendingBackup) return;
    setErrorMessage(null);
    if (!isValidNumericPin(backupPin)) {
      setErrorMessage(
        `Backup PIN must contain only numbers (${PIN_MIN_LENGTH}–${PIN_MAX_LENGTH} digits).`,
      );
      return;
    }
    try {
      await onImportEnvelope(pendingBackup, backupPin);
      setPendingBackup(null);
      setBackupPin('');
      setStatusMessage('Encrypted backup restored.');
    } catch (err) {
      setErrorMessage(
        err instanceof Error ? err.message : 'Backup PIN verification failed.',
      );
    }
  };

  const handleRotateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMessage(null);
    setStatusMessage(null);
    if (!isValidNumericPin(currentPin)) {
      setErrorMessage(
        `Current PIN must contain only numbers (${PIN_MIN_LENGTH}–${PIN_MAX_LENGTH} digits).`,
      );
      return;
    }
    if (!isValidNumericPin(newPin)) {
      setErrorMessage(
        `New PIN must contain only numbers (${PIN_MIN_LENGTH}–${PIN_MAX_LENGTH} digits).`,
      );
      return;
    }
    if (newPin !== confirmNewPin) {
      setErrorMessage('New PIN confirmation does not match.');
      return;
    }
    try {
      await onRotatePin(currentPin, newPin);
      setCurrentPin('');
      setNewPin('');
      setConfirmNewPin('');
      setStatusMessage('Master PIN updated and vault re-encrypted.');
    } catch (err) {
      setErrorMessage(
        err instanceof Error ? err.message : 'Current PIN is incorrect.',
      );
    }
  };

  const handleSavePolicy = async () => {
    setErrorMessage(null);
    setStatusMessage(null);
    await onUpdateSettings({autoLockMinutes, maxAttempts});
    setStatusMessage('Vault security policy updated.');
  };

  return (
    <div className="space-y-5 max-w-4xl mx-auto w-full">
      {(errorMessage || statusMessage) && (
        <DismissibleBanner
          variant={errorMessage ? 'error' : 'status'}
          message={(errorMessage ?? statusMessage) as string}
          onDismiss={() =>
            errorMessage ? setErrorMessage(null) : setStatusMessage(null)
          }
        />
      )}

      {/* Backup Export & Import */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-5 items-start">
        <section className="rounded-[18px] border border-border-hairline bg-surface p-6 space-y-4">
            <SectionHeader
              title="Export"
              description="Save an encrypted .ksv copy of your vault to this device."
            />
            <button
              type="button"
              onClick={handleExportBackup}
              className="w-full h-11 inline-flex items-center justify-center rounded-full border border-primary-border bg-primary hover:bg-primary-hover px-5 text-[14px] font-semibold text-on-primary transition-colors active:scale-95"
            >
              <span>Download .ksv</span>
            </button>
          </section>

          <section className="rounded-[18px] border border-border-hairline bg-surface p-6 space-y-4">
            <SectionHeader
              title="Import"
              description="Restore entries from an encrypted .ksv backup using its numeric PIN."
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
                <NumericPinInput
                  value={backupPin}
                  onChange={setBackupPin}
                  placeholder="Enter backup numeric PIN"
                  autoFocus
                />
                <div className="grid grid-cols-2 gap-2.5">
                  <button
                    type="button"
                    onClick={() => setPendingBackup(null)}
                    className="min-h-[40px] px-4 rounded-full border border-border-hairline bg-surface text-[14px] font-semibold text-ink-secondary hover:bg-surface-subtle transition-colors active:scale-95"
                  >
                    Cancel
                  </button>
                  <button
                    type="submit"
                    disabled={isProcessing}
                    aria-label={isProcessing ? 'Restoring backup' : undefined}
                    className="min-h-[40px] inline-flex items-center justify-center rounded-full border border-primary-border bg-primary hover:bg-primary-hover px-4 text-[14px] font-semibold text-on-primary disabled:opacity-60 transition-colors active:scale-95"
                  >
                    {isProcessing ? (
                      <Loader2 className="w-4 h-4 animate-spin" />
                    ) : (
                      <span>Restore</span>
                    )}
                  </button>
                </div>
              </form>
            )}
        </section>
      </div>

      {/* Update Master PIN & Security Policy */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-5 items-start">
        {/* Rotate Master PIN */}
        <form
              onSubmit={handleRotateSubmit}
              autoComplete="off"
              className="rounded-[18px] border border-border-hairline bg-surface p-6 space-y-4"
            >
              <SectionHeader
                title="Update Master PIN"
                description="Change your numeric PIN and re-encrypt the entire vault with a new salt."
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
                description="Configure inactivity auto-lock timing and the failed-attempt wipe limit."
              />

              <div>
                <CustomSelect
                  id="policy-autolock"
                  value={autoLockMinutes}
                  options={AUTO_LOCK_OPTIONS}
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
                  options={MAX_ATTEMPTS_OPTIONS}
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

      {/* Danger Zone */}
      <section className="pt-5 border-t border-divider-soft">
        <div className="rounded-[18px] border border-border-hairline bg-surface p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="space-y-1.5">
            <h3 className="text-[17px] font-semibold tracking-[-0.022em] text-ink">
              Delete Vault
            </h3>
            <p className="text-xs text-ink-muted leading-relaxed">
              Permanently erase all encrypted vault data from this device.
            </p>
          </div>
          <button
            type="button"
            onClick={() => setConfirmWipe(true)}
            className="min-h-[40px] px-5 rounded-full bg-danger-soft text-[14px] font-semibold text-danger hover:opacity-90 transition-opacity whitespace-nowrap shrink-0 active:scale-95"
          >
            Delete
          </button>
        </div>
      </section>

      <ConfirmDialog
        open={confirmWipe}
        title="Delete Vault"
        description="Permanently wipe this vault unless you have a .ksv backup?"
        confirmLabel="Confirm Wipe"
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
