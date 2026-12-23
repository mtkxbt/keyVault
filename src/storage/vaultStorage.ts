import type {SealedVaultEnvelope} from '../types/vault';

const DB_NAME = 'keystone_vault_db';
const STORE_NAME = 'vault_store';
const RECORD_KEY = 'primary_envelope';
const FALLBACK_KEY = 'keystone_vault_envelope_v1';
const LOCAL_META_KEY = 'keystone_vault_envelope_v1_meta';

interface StoredEnvelopeRecord {
  envelope: SealedVaultEnvelope;
  savedAt: number;
}

interface LocalStorageMeta {
  savedAt: number;
  wipedAt: number;
}

let mutationQueue: Promise<void> = Promise.resolve();

function enqueueMutation<T>(task: () => Promise<T>): Promise<T> {
  const result = mutationQueue.then(task, task);
  mutationQueue = result.then(
    () => undefined,
    () => undefined,
  );
  return result;
}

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

function runTransaction<T>(
  db: IDBDatabase,
  mode: IDBTransactionMode,
  work: (store: IDBObjectStore, setResult: (value: T) => void) => void,
): Promise<T> {
  return new Promise<T>((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, mode);
    let result: T | undefined;
    tx.oncomplete = () => resolve(result as T);
    tx.onerror = () => reject(tx.error ?? new Error('IndexedDB transaction failed'));
    tx.onabort = () => reject(tx.error ?? new Error('IndexedDB transaction aborted'));
    try {
      work(tx.objectStore(STORE_NAME), (value) => {
        result = value;
      });
    } catch (error) {
      reject(error);
    }
  });
}

function readLocalMeta(): LocalStorageMeta {
  try {
    const raw = window.localStorage.getItem(LOCAL_META_KEY);
    if (!raw) return {savedAt: 0, wipedAt: 0};
    const parsed = JSON.parse(raw) as Partial<LocalStorageMeta>;
    return {
      savedAt:
        typeof parsed.savedAt === 'number' && Number.isFinite(parsed.savedAt)
          ? parsed.savedAt
          : 0,
      wipedAt:
        typeof parsed.wipedAt === 'number' && Number.isFinite(parsed.wipedAt)
          ? parsed.wipedAt
          : 0,
    };
  } catch {
    return {savedAt: 0, wipedAt: 0};
  }
}

function writeLocalMeta(meta: LocalStorageMeta): void {
  try {
    window.localStorage.setItem(LOCAL_META_KEY, JSON.stringify(meta));
  } catch {
    // Ignore storage failures; the envelope itself may still have been written.
  }
}

function parseStoredEnvelope(record: unknown): StoredEnvelopeRecord | null {
  if (isValidSealedEnvelope(record)) {
    // Legacy IndexedDB records stored the bare envelope without a timestamp.
    return {envelope: record, savedAt: 0};
  }
  if (!record || typeof record !== 'object') return null;
  const candidate = record as {envelope?: unknown; savedAt?: unknown};
  if (
    isValidSealedEnvelope(candidate.envelope) &&
    typeof candidate.savedAt === 'number' &&
    Number.isFinite(candidate.savedAt)
  ) {
    return {envelope: candidate.envelope, savedAt: candidate.savedAt};
  }
  return null;
}

export const MAX_BACKUP_FILE_BYTES = 5 * 1024 * 1024;
const MIN_KDF_ITERATIONS = 310_000;
const MAX_KDF_ITERATIONS = 2_000_000;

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
    Boolean(candidate.kdf) &&
    candidate.kdf?.algorithm === 'PBKDF2' &&
    candidate.kdf?.hash === 'SHA-256' &&
    typeof iterations === 'number' &&
    Number.isInteger(iterations) &&
    iterations >= MIN_KDF_ITERATIONS &&
    iterations <= MAX_KDF_ITERATIONS &&
    typeof candidate.kdf?.saltBase64 === 'string' &&
    candidate.kdf.saltBase64.trim().length > 0 &&
    Boolean(candidate.cipher) &&
    candidate.cipher?.algorithm === 'AES-GCM' &&
    typeof candidate.cipher?.ivBase64 === 'string' &&
    candidate.cipher.ivBase64.trim().length > 0 &&
    typeof candidate.cipher?.ciphertextBase64 === 'string' &&
    candidate.cipher.ciphertextBase64.trim().length > 0 &&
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
  let idbRecord: StoredEnvelopeRecord | null = null;
  let db: IDBDatabase | null = null;
  try {
    db = await openVaultDatabase();
    const record = await runTransaction<unknown>(db, 'readonly', (store, setResult) => {
      const req = store.get(RECORD_KEY);
      req.onsuccess = () => setResult(req.result);
    });
    idbRecord = parseStoredEnvelope(record);
  } catch {
    // Fall back to localStorage below
  } finally {
    db?.close();
  }

  let localEnvelope: SealedVaultEnvelope | null = null;
  try {
    const raw = window.localStorage.getItem(FALLBACK_KEY);
    if (raw) {
      const parsed: unknown = JSON.parse(raw);
      if (isValidSealedEnvelope(parsed)) {
        localEnvelope = parsed;
      }
    }
  } catch {
    localEnvelope = null;
  }

  const localMeta = readLocalMeta();
  const localSavedAt = localEnvelope ? localMeta.savedAt : 0;
  const idbSavedAt = idbRecord?.savedAt ?? 0;
  const localAlive =
    localEnvelope !== null &&
    (localMeta.wipedAt === 0 || localSavedAt > localMeta.wipedAt);
  const idbAlive =
    idbRecord !== null &&
    (localMeta.wipedAt === 0 || idbSavedAt > localMeta.wipedAt);

  if (localAlive && idbAlive) {
    return localSavedAt > idbSavedAt ? localEnvelope : idbRecord!.envelope;
  }
  if (idbAlive) return idbRecord!.envelope;
  if (localAlive) return localEnvelope;
  return null;
}

export function saveVaultEnvelope(
  envelope: SealedVaultEnvelope,
): Promise<boolean> {
  return enqueueMutation(() => saveVaultEnvelopeInternal(envelope));
}

async function saveVaultEnvelopeInternal(
  envelope: SealedVaultEnvelope,
): Promise<boolean> {
  const previousMeta = readLocalMeta();
  const savedAt = Math.max(
    Date.now(),
    previousMeta.savedAt + 1,
    previousMeta.wipedAt + 1,
  );

  let idbSaved = false;
  let db: IDBDatabase | null = null;
  try {
    db = await openVaultDatabase();
    const record: StoredEnvelopeRecord = {envelope, savedAt};
    await runTransaction<void>(db, 'readwrite', (store) => {
      store.put(record, RECORD_KEY);
    });
    idbSaved = true;
  } catch {
    // Fall back to localStorage below
  } finally {
    db?.close();
  }

  let localSaved = false;
  try {
    window.localStorage.setItem(FALLBACK_KEY, JSON.stringify(envelope));
    localSaved = true;
  } catch {
    // Ignore quota errors if IndexedDB succeeded
  }

  if (localSaved) {
    writeLocalMeta({
      savedAt,
      wipedAt: previousMeta.wipedAt,
    });
  }

  return idbSaved || localSaved;
}

export function wipeVaultEnvelope(): Promise<void> {
  return enqueueMutation(() => wipeVaultEnvelopeInternal());
}

async function wipeVaultEnvelopeInternal(): Promise<void> {
  const previousMeta = readLocalMeta();
  const wipedAt = Math.max(
    Date.now(),
    previousMeta.savedAt + 1,
    previousMeta.wipedAt + 1,
  );

  let db: IDBDatabase | null = null;
  try {
    db = await openVaultDatabase();
    await runTransaction<void>(db, 'readwrite', (store) => {
      store.delete(RECORD_KEY);
    });
  } catch {
    // Ignore IndexedDB error; the local tombstone prevents stale resurrection.
  } finally {
    db?.close();
  }

  try {
    window.localStorage.removeItem(FALLBACK_KEY);
  } catch {
    // Ignore storage error
  }

  writeLocalMeta({
    savedAt: 0,
    wipedAt,
  });
}
