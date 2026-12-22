import type {SealedVaultEnvelope} from '../types/vault';

const DB_NAME = 'keystone_vault_db';
const STORE_NAME = 'vault_store';
const RECORD_KEY = 'primary_envelope';
const FALLBACK_KEY = 'keystone_vault_envelope_v1';

function openVaultDatabase(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    if (typeof indexedDB === 'undefined') {
      reject(new Error('IndexedDB unavailable'));
      return;
    }

    const request = indexedDB.open(DB_NAME, 1);
    request.onupgradeneeded = () => {
      const db = request.result;
      if (!db.objectStoreNames.contains(STORE_NAME)) {
        db.createObjectStore(STORE_NAME);
      }
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error ?? new Error('IndexedDB open failed'));
  });
}

export const MAX_BACKUP_FILE_BYTES = 5 * 1024 * 1024;
const MIN_PBKDF2_ITERATIONS = 310_000;
const MAX_KDF_ITERATIONS = 2_000_000;
const MIN_ARGON2_MEMORY_KIB = 19_456;
const MAX_ARGON2_MEMORY_KIB = 65_536;

export function isValidSealedEnvelope(data: unknown): data is SealedVaultEnvelope {
  if (!data || typeof data !== 'object') return false;
  const candidate = data as Partial<SealedVaultEnvelope>;
  const iterations = candidate.kdf?.iterations;
  const maxAttempts = candidate.securityState?.maxAttempts;
  const autoLockMinutes = candidate.securityState?.autoLockMinutes;
  const failedAttempts = candidate.securityState?.failedAttempts;
  const lockedUntil = candidate.securityState?.lockedUntilTimestamp;

  return (
    candidate.version === 1 &&
    isValidKdf(candidate.kdf) &&
    typeof candidate.kdf?.saltBase64 === 'string' &&
    isBase64OfLength(candidate.kdf.saltBase64, 16) &&
    Boolean(candidate.cipher) &&
    candidate.cipher?.algorithm === 'AES-GCM' &&
    typeof candidate.cipher?.ivBase64 === 'string' &&
    isBase64OfLength(candidate.cipher.ivBase64, 12) &&
    typeof candidate.cipher?.ciphertextBase64 === 'string' &&
    isValidCiphertext(candidate.cipher.ciphertextBase64) &&
    Boolean(candidate.securityState) &&
    typeof failedAttempts === 'number' &&
    Number.isInteger(failedAttempts) &&
    failedAttempts >= 0 &&
    typeof maxAttempts === 'number' &&
    Number.isInteger(maxAttempts) &&
    maxAttempts >= 1 &&
    maxAttempts <= 100 &&
    typeof autoLockMinutes === 'number' &&
    Number.isInteger(autoLockMinutes) &&
    autoLockMinutes >= 1 &&
    autoLockMinutes <= 120 &&
    (lockedUntil === null ||
      lockedUntil === undefined ||
      (typeof lockedUntil === 'number' && Number.isFinite(lockedUntil)))
  );
}

function isValidKdf(kdf: Partial<SealedVaultEnvelope['kdf']> | undefined): boolean {
  if (!kdf || !Number.isInteger(kdf.iterations)) return false;
  if (kdf.algorithm === 'PBKDF2') {
    return kdf.hash === 'SHA-256' &&
      kdf.iterations! >= MIN_PBKDF2_ITERATIONS &&
      kdf.iterations! <= MAX_KDF_ITERATIONS;
  }
  return kdf.algorithm === 'Argon2id' &&
    kdf.hash === 'BLAKE2b-512' &&
    kdf.iterations! >= 2 &&
    kdf.iterations! <= 4 &&
    Number.isInteger(kdf.memoryKiB) &&
    kdf.memoryKiB! >= MIN_ARGON2_MEMORY_KIB &&
    kdf.memoryKiB! <= MAX_ARGON2_MEMORY_KIB &&
    kdf.parallelism === 1;
}

function isBase64OfLength(value: string, expectedBytes: number): boolean {
  try {
    return atob(value).length === expectedBytes;
  } catch {
    return false;
  }
}

function isValidCiphertext(value: string): boolean {
  if (value.length > Math.ceil(MAX_BACKUP_FILE_BYTES * 4 / 3) + 4) return false;
  try {
    const decodedLength = atob(value).length;
    return decodedLength >= 16 && decodedLength <= MAX_BACKUP_FILE_BYTES;
  } catch {
    return false;
  }
}

export async function parseVaultEnvelopeFile(
  file: File,
): Promise<{envelope: SealedVaultEnvelope | null; error: string | null}> {
  if (file.size > MAX_BACKUP_FILE_BYTES) {
    return {
      envelope: null,
      error: 'Backup file exceeds the 5 MB limit.',
    };
  }
  try {
    const parsed: unknown = JSON.parse(await file.text());
    if (!isValidSealedEnvelope(parsed)) {
      return {
        envelope: null,
        error: 'Selected file is not a valid keyVault (.ksv) backup.',
      };
    }
    return {envelope: parsed, error: null};
  } catch {
    return {
      envelope: null,
      error: 'Unable to read backup file. Ensure it is valid JSON.',
    };
  }
}

export async function loadVaultEnvelope(): Promise<SealedVaultEnvelope | null> {
  try {
    const db = await openVaultDatabase();
    const record = await new Promise<unknown>((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, 'readonly');
      const store = tx.objectStore(STORE_NAME);
      const req = store.get(RECORD_KEY);
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => reject(req.error);
    });
    db.close();
    if (isValidSealedEnvelope(record)) {
      return record;
    }
  } catch {
    // Fall back to localStorage below
  }

  try {
    const raw = window.localStorage.getItem(FALLBACK_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    return isValidSealedEnvelope(parsed) ? parsed : null;
  } catch {
    return null;
  }
}

export async function saveVaultEnvelope(envelope: SealedVaultEnvelope): Promise<void> {
  try {
    const db = await openVaultDatabase();
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, 'readwrite');
      const store = tx.objectStore(STORE_NAME);
      const req = store.put(envelope, RECORD_KEY);
      req.onsuccess = () => resolve();
      req.onerror = () => reject(req.error);
    });
    db.close();
  } catch {
    // Always mirror or fallback safely
  }

  try {
    window.localStorage.setItem(FALLBACK_KEY, JSON.stringify(envelope));
  } catch {
    // Ignore quota errors if IndexedDB succeeded
  }
}

export async function wipeVaultEnvelope(): Promise<void> {
  try {
    const db = await openVaultDatabase();
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, 'readwrite');
      const store = tx.objectStore(STORE_NAME);
      const req = store.delete(RECORD_KEY);
      req.onsuccess = () => resolve();
      req.onerror = () => reject(req.error);
    });
    db.close();
  } catch {
    // Ignore IndexedDB error
  }

  try {
    window.localStorage.removeItem(FALLBACK_KEY);
  } catch {
    // Ignore storage error
  }
}
