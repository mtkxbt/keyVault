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

function validateIncomingEnvelope(raw: string): SealedVaultEnvelope {
  if (typeof raw !== 'string' || raw.length === 0) {
    throw new Error('Incoming vault envelope is empty.');
  }
  if (new TextEncoder().encode(raw).length > MAX_BACKUP_FILE_BYTES) {
    throw new Error('Incoming vault envelope exceeds the 5 MB limit.');
  }
  let parsed: unknown;
  try {
    parsed = JSON.parse(raw);
  } catch {
    throw new Error('Incoming vault envelope is not valid JSON.');
  }
  if (!isValidSealedEnvelope(parsed)) {
    throw new Error('Incoming vault envelope failed validation.');
  }
  try {
    const salt = fromBase64(parsed.kdf.saltBase64);
    const iv = fromBase64(parsed.cipher.ivBase64);
    const ciphertext = fromBase64(parsed.cipher.ciphertextBase64);
    if (salt.length === 0 || salt.length > 64 || iv.length !== 12 || ciphertext.length === 0) {
      throw new Error('Invalid encrypted envelope parameters.');
    }
  } catch (error) {
    if (error instanceof Error && error.message === 'Invalid encrypted envelope parameters.') {
      throw error;
    }
    throw new Error('Incoming vault envelope has invalid base64 data.');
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
    throw new Error('USB sync is only available in the desktop app.');
  }
  const envelopeJson = localEnvelope ? JSON.stringify(localEnvelope) : null;
  const result = (await internals.invoke('usb_sync_exchange', {
    hasVault: localEnvelope !== null,
    envelopeJson,
  })) as Partial<UsbExchangeResult> | null;
  if (!result || typeof result.remoteHasVault !== 'boolean') {
    throw new Error('Unexpected response from the USB sync service.');
  }
  if (!result.remoteHasVault) {
    if (result.remoteEnvelopeJson !== null && result.remoteEnvelopeJson !== undefined) {
      throw new Error('Invalid USB sync response.');
    }
    return {remoteHasVault: false, remoteEnvelope: null};
  }
  if (typeof result.remoteEnvelopeJson !== 'string') {
    throw new Error('Incoming vault envelope is missing.');
  }
  return {
    remoteHasVault: true,
    remoteEnvelope: validateIncomingEnvelope(result.remoteEnvelopeJson),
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
