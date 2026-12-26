import {fromBase64} from '../crypto/vaultCrypto';
import {MAX_BACKUP_FILE_BYTES, isValidSealedEnvelope} from '../storage/vaultStorage';
import type {SealedVaultEnvelope} from '../types/vault';

interface TauriInternals {
  invoke: (command: string, args?: Record<string, unknown>) => Promise<unknown>;
}

export interface UsbExchangeResult {
  remoteHasVault: boolean;
  remoteEnvelopeJson: string | null;
}

function getTauriInternals(): TauriInternals | null {
  if (typeof window === 'undefined') return null;
  const internals = (
    window as unknown as {__TAURI_INTERNALS__?: TauriInternals}
  ).__TAURI_INTERNALS__;
  if (internals && typeof internals.invoke === 'function') {
    return internals;
  }
  return null;
}

export function isTauriRuntime(): boolean {
  return getTauriInternals() !== null;
}

export function usbSyncErrorMessage(error: unknown): string {
  if (typeof error === 'string' && error.trim()) {
    return error.trim();
  }
  if (error instanceof Error && error.message.trim()) {
    return error.message.trim();
  }
  if (error && typeof error === 'object' && 'message' in error) {
    const message = (error as {message: unknown}).message;
    if (typeof message === 'string' && message.trim()) {
      return message.trim();
    }
  }
  return 'USB sync failed. Check the cable.';
}

function validateIncomingEnvelope(raw: string): SealedVaultEnvelope {
  if (typeof raw !== 'string' || raw.length === 0) {
    throw new Error('Incoming vault is empty.');
  }
  if (new TextEncoder().encode(raw).length > MAX_BACKUP_FILE_BYTES) {
    throw new Error('Incoming vault exceeds 5 MB.');
  }
  let parsed: unknown;
  try {
    parsed = JSON.parse(raw);
  } catch {
    throw new Error('Incoming vault is not valid JSON.');
  }
  if (!isValidSealedEnvelope(parsed)) {
    throw new Error('Incoming vault is invalid.');
  }
  try {
    const salt = fromBase64(parsed.kdf.saltBase64);
    const iv = fromBase64(parsed.cipher.ivBase64);
    const ciphertext = fromBase64(parsed.cipher.ciphertextBase64);
    if (salt.length === 0 || salt.length > 64 || iv.length !== 12 || ciphertext.length === 0) {
      throw new Error('Invalid vault encryption.');
    }
  } catch (error) {
    if (error instanceof Error && error.message === 'Invalid vault encryption.') {
      throw error;
    }
    throw new Error('Incoming vault data is invalid.');
  }
  return parsed;
}

export function parseIncomingEnvelope(raw: string): SealedVaultEnvelope {
  return validateIncomingEnvelope(raw);
}

export async function exchangeUsbVault(
  localEnvelope: SealedVaultEnvelope | null,
): Promise<{remoteHasVault: boolean; remoteEnvelope: SealedVaultEnvelope | null}> {
  const internals = getTauriInternals();
  if (!internals) {
    throw new Error('USB sync needs the desktop app.');
  }
  const envelopeJson = localEnvelope ? JSON.stringify(localEnvelope) : null;
  let result: Partial<UsbExchangeResult> | null;
  try {
    result = (await internals.invoke('usb_sync_exchange', {
      hasVault: localEnvelope !== null,
      envelopeJson,
    })) as Partial<UsbExchangeResult> | null;
  } catch (error) {
    throw new Error(usbSyncErrorMessage(error));
  }
  if (!result || typeof result.remoteHasVault !== 'boolean') {
    throw new Error('Unexpected USB sync response.');
  }
  if (!result.remoteHasVault) {
    if (result.remoteEnvelopeJson !== null && result.remoteEnvelopeJson !== undefined) {
      throw new Error('Invalid USB sync response.');
    }
    return {remoteHasVault: false, remoteEnvelope: null};
  }
  const rawEnvelope =
    typeof result.remoteEnvelopeJson === 'string'
      ? result.remoteEnvelopeJson
      : result.remoteEnvelopeJson &&
          typeof result.remoteEnvelopeJson === 'object'
        ? JSON.stringify(result.remoteEnvelopeJson)
        : null;
  if (!rawEnvelope) {
    throw new Error('Incoming vault is missing.');
  }
  return {
    remoteHasVault: true,
    remoteEnvelope: validateIncomingEnvelope(rawEnvelope),
  };
}

export function cancelUsbSync(): void {
  const internals = getTauriInternals();
  if (!internals) return;
  void internals.invoke('usb_sync_cancel').catch(() => {});
}

let incomingPinFailures = 0;
let incomingPinThrottleUntil = 0;

export function getIncomingPinThrottleUntil(): number {
  if (Date.now() >= incomingPinThrottleUntil) {
    incomingPinThrottleUntil = 0;
    return 0;
  }
  return incomingPinThrottleUntil;
}

export function recordIncomingPinFailure(): number {
  incomingPinFailures += 1;
  if (incomingPinFailures >= 3) {
    const delaySeconds = Math.min(
      300,
      15 * Math.pow(2, incomingPinFailures - 3),
    );
    incomingPinThrottleUntil = Math.max(
      incomingPinThrottleUntil,
      Date.now() + delaySeconds * 1000,
    );
  }
  return getIncomingPinThrottleUntil();
}

export function resetIncomingPinThrottle(): void {
  incomingPinFailures = 0;
  incomingPinThrottleUntil = 0;
}
