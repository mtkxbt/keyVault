import type {
  SealedVaultEnvelope,
  SecuritySettings,
  VaultSecret,
} from '../types/vault';

const PBKDF2_ITERATIONS = 310_000;
const SALT_BYTES = 16;
const IV_BYTES = 12;

export const PIN_MIN_LENGTH = 4;
export const PIN_MAX_LENGTH = 16;

export class VaultCorruptionError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'VaultCorruptionError';
  }
}

export function sanitizeNumericPin(value: string): string {
  return value.replace(/\D/g, '').slice(0, PIN_MAX_LENGTH);
}

export function isValidNumericPin(pin: string): boolean {
  return /^\d{4,16}$/.test(pin);
}

function randomBytes(length: number): Uint8Array<ArrayBuffer> {
  const bytes = new Uint8Array(new ArrayBuffer(length));
  window.crypto.getRandomValues(bytes);
  return bytes;
}

export function toBase64(bytes: Uint8Array): string {
  let binary = '';
  const chunkSize = 0x8000;
  for (let i = 0; i < bytes.length; i += chunkSize) {
    const chunk = bytes.subarray(i, i + chunkSize);
    binary += String.fromCharCode(...chunk);
  }
  return btoa(binary);
}

export function fromBase64(base64: string): Uint8Array<ArrayBuffer> {
  const binary = atob(base64);
  const bytes = new Uint8Array(new ArrayBuffer(binary.length));
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

export async function deriveVaultKey(
  pin: string,
  salt: Uint8Array<ArrayBuffer>,
  iterations: number = PBKDF2_ITERATIONS,
): Promise<CryptoKey> {
  const encoder = new TextEncoder();
  const pinBytes = encoder.encode(pin);

  const keyMaterial = await window.crypto.subtle.importKey(
    'raw',
    pinBytes,
    {name: 'PBKDF2'},
    false,
    ['deriveKey'],
  );

  return window.crypto.subtle.deriveKey(
    {
      name: 'PBKDF2',
      salt,
      iterations,
      hash: 'SHA-256',
    },
    keyMaterial,
    {name: 'AES-GCM', length: 256},
    false,
    ['encrypt', 'decrypt'],
  );
}

async function encryptSecrets(
  key: CryptoKey,
  secrets: VaultSecret[],
): Promise<{ivBase64: string; ciphertextBase64: string}> {
  const encoder = new TextEncoder();
  const iv = randomBytes(IV_BYTES);
  const encoded = encoder.encode(JSON.stringify(secrets));

  const ciphertext = await window.crypto.subtle.encrypt(
    {name: 'AES-GCM', iv},
    key,
    encoded,
  );

  return {
    ivBase64: toBase64(iv),
    ciphertextBase64: toBase64(new Uint8Array(ciphertext)),
  };
}

export async function createVaultEnvelope(
  pin: string,
  secrets: VaultSecret[],
  settings: SecuritySettings,
): Promise<{envelope: SealedVaultEnvelope; key: CryptoKey}> {
  if (!isValidNumericPin(pin)) {
    throw new Error('Master PIN must contain 4 to 16 numeric digits only.');
  }
  const salt = randomBytes(SALT_BYTES);
  const key = await deriveVaultKey(pin, salt, PBKDF2_ITERATIONS);
  const cipherPayload = await encryptSecrets(key, secrets);

  const envelope: SealedVaultEnvelope = {
    version: 1,
    kdf: {
      algorithm: 'PBKDF2',
      hash: 'SHA-256',
      iterations: PBKDF2_ITERATIONS,
      saltBase64: toBase64(salt),
    },
    cipher: {
      algorithm: 'AES-GCM',
      ivBase64: cipherPayload.ivBase64,
      ciphertextBase64: cipherPayload.ciphertextBase64,
    },
    securityState: {
      failedAttempts: 0,
      maxAttempts: settings.maxAttempts,
      lockedUntilTimestamp: null,
      autoLockMinutes: settings.autoLockMinutes,
    },
  };

  return {envelope, key};
}

export async function unlockVaultEnvelope(
  pin: string,
  envelope: SealedVaultEnvelope,
): Promise<{secrets: VaultSecret[]; key: CryptoKey}> {
  const iterations = envelope.kdf.iterations;
  if (
    !Number.isInteger(iterations) ||
    iterations < PBKDF2_ITERATIONS ||
    iterations > 2_000_000
  ) {
    throw new VaultCorruptionError('Invalid KDF iteration count.');
  }

  let salt: Uint8Array<ArrayBuffer>;
  let iv: Uint8Array<ArrayBuffer>;
  let ciphertext: Uint8Array<ArrayBuffer>;
  try {
    salt = fromBase64(envelope.kdf.saltBase64);
    iv = fromBase64(envelope.cipher.ivBase64);
    ciphertext = fromBase64(envelope.cipher.ciphertextBase64);
  } catch {
    throw new VaultCorruptionError('Corrupted vault encryption data.');
  }

  if (salt.length === 0 || iv.length !== IV_BYTES || ciphertext.length === 0) {
    throw new VaultCorruptionError('Corrupted vault encryption data.');
  }

  const key = await deriveVaultKey(pin, salt, iterations);

  const decryptedBuffer = await window.crypto.subtle.decrypt(
    {name: 'AES-GCM', iv},
    key,
    ciphertext,
  );

  let parsed: unknown;
  try {
    const decoder = new TextDecoder();
    parsed = JSON.parse(decoder.decode(decryptedBuffer));
  } catch {
    throw new VaultCorruptionError('Corrupted vault payload.');
  }

  if (!Array.isArray(parsed)) {
    throw new VaultCorruptionError('Corrupted vault payload.');
  }

  return {secrets: parsed as VaultSecret[], key};
}

export async function encryptVaultWithKey(
  key: CryptoKey,
  secrets: VaultSecret[],
  existingEnvelope: SealedVaultEnvelope,
): Promise<SealedVaultEnvelope> {
  const cipherPayload = await encryptSecrets(key, secrets);

  return {
    ...existingEnvelope,
    cipher: {
      algorithm: 'AES-GCM',
      ivBase64: cipherPayload.ivBase64,
      ciphertextBase64: cipherPayload.ciphertextBase64,
    },
  };
}

export async function rotateVaultPin(
  newPin: string,
  secrets: VaultSecret[],
  settings: SecuritySettings,
): Promise<{envelope: SealedVaultEnvelope; key: CryptoKey}> {
  return createVaultEnvelope(newPin, secrets, settings);
}

export interface PasswordGenOptions {
  upper: boolean;
  lower: boolean;
  digits: boolean;
  symbols: boolean;
}

const UPPER_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ';
const LOWER_CHARS = 'abcdefghijkmnopqrstuvwxyz';
const DIGIT_CHARS = '23456789';
const SYMBOL_CHARS = '!@#$%^&*()-_=+[]{}';

function randomInt(max: number): number {
  const range = 256 - (256 % max);
  const buf = new Uint8Array(1);
  while (true) {
    window.crypto.getRandomValues(buf);
    if (buf[0] < range) {
      return buf[0] % max;
    }
  }
}

export function generateSecurePassword(
  length: number,
  options: PasswordGenOptions,
): string {
  const pools: string[] = [];
  if (options.upper) pools.push(UPPER_CHARS);
  if (options.lower) pools.push(LOWER_CHARS);
  if (options.digits) pools.push(DIGIT_CHARS);
  if (options.symbols) pools.push(SYMBOL_CHARS);

  if (pools.length === 0) {
    pools.push(LOWER_CHARS, DIGIT_CHARS);
  }

  const allChars = pools.join('');
  const chars: string[] = [];

  for (const pool of pools) {
    if (chars.length < length) {
      chars.push(pool[randomInt(pool.length)]);
    }
  }

  while (chars.length < length) {
    chars.push(allChars[randomInt(allChars.length)]);
  }

  // Fisher-Yates unbiased shuffle
  for (let i = chars.length - 1; i > 0; i--) {
    const j = randomInt(i + 1);
    const tmp = chars[i];
    chars[i] = chars[j];
    chars[j] = tmp;
  }

  return chars.join('');
}
