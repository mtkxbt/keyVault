import type {
  SealedVaultEnvelope,
  SecuritySettings,
  VaultSecret,
} from '../types/vault';
import {argon2idAsync} from '@noble/hashes/argon2.js';

const PBKDF2_ITERATIONS = 310_000;
const ARGON2_ITERATIONS = 2;
const ARGON2_MEMORY_KIB = 19_456;
const ARGON2_PARALLELISM = 1;
const SALT_BYTES = 16;
const IV_BYTES = 12;
const MAX_PBKDF2_ITERATIONS = 2_000_000;
const MAX_ARGON2_MEMORY_KIB = 65_536;

export const PIN_MIN_LENGTH = 4;
export const PIN_MAX_LENGTH = 16;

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

async function deriveArgon2VaultKey(
  pin: string,
  salt: Uint8Array<ArrayBuffer>,
  iterations = ARGON2_ITERATIONS,
  memoryKiB = ARGON2_MEMORY_KIB,
  parallelism = ARGON2_PARALLELISM,
): Promise<CryptoKey> {
  const rawKey = await argon2idAsync(new TextEncoder().encode(pin), salt, {
    t: iterations,
    m: memoryKiB,
    p: parallelism,
    dkLen: 32,
  });
  try {
    return await window.crypto.subtle.importKey(
      'raw',
      rawKey,
      {name: 'AES-GCM'},
      false,
      ['encrypt', 'decrypt'],
    );
  } finally {
    rawKey.fill(0);
  }
}

function isValidArgon2Parameters(
  envelope: SealedVaultEnvelope,
): boolean {
  const {iterations, memoryKiB, parallelism, hash} = envelope.kdf;
  return (
    hash === 'BLAKE2b-512' &&
    Number.isInteger(iterations) &&
    iterations >= ARGON2_ITERATIONS &&
    iterations <= 4 &&
    Number.isInteger(memoryKiB) &&
    memoryKiB! >= ARGON2_MEMORY_KIB &&
    memoryKiB! <= MAX_ARGON2_MEMORY_KIB &&
    parallelism === ARGON2_PARALLELISM
  );
}

function isValidPbkdf2Parameters(envelope: SealedVaultEnvelope): boolean {
  const {iterations, hash} = envelope.kdf;
  return (
    hash === 'SHA-256' &&
    Number.isInteger(iterations) &&
    iterations >= PBKDF2_ITERATIONS &&
    iterations <= MAX_PBKDF2_ITERATIONS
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
  const key = await deriveArgon2VaultKey(pin, salt);
  const cipherPayload = await encryptSecrets(key, secrets);

  const envelope: SealedVaultEnvelope = {
    version: 1,
    kdf: {
      algorithm: 'Argon2id',
      hash: 'BLAKE2b-512',
      iterations: ARGON2_ITERATIONS,
      memoryKiB: ARGON2_MEMORY_KIB,
      parallelism: ARGON2_PARALLELISM,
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

  const salt = fromBase64(envelope.kdf.saltBase64);
  const iv = fromBase64(envelope.cipher.ivBase64);
  const ciphertext = fromBase64(envelope.cipher.ciphertextBase64);
  if (salt.length !== SALT_BYTES || iv.length !== IV_BYTES || ciphertext.length < 16) {
    throw new Error('Invalid encrypted vault parameters.');
  }

  let key: CryptoKey;
  if (envelope.kdf.algorithm === 'Argon2id') {
    if (!isValidArgon2Parameters(envelope)) {
      throw new Error('Invalid Argon2id parameters.');
    }
    key = await deriveArgon2VaultKey(
      pin,
      salt,
      iterations,
      envelope.kdf.memoryKiB!,
      envelope.kdf.parallelism!,
    );
  } else if (envelope.kdf.algorithm === 'PBKDF2' && isValidPbkdf2Parameters(envelope)) {
    key = await deriveVaultKey(pin, salt, iterations);
  } else {
    throw new Error('Invalid KDF parameters.');
  }

  const decryptedBuffer = await window.crypto.subtle.decrypt(
    {name: 'AES-GCM', iv},
    key,
    ciphertext,
  );

  const decoder = new TextDecoder();
  const parsed = JSON.parse(decoder.decode(decryptedBuffer));

  if (!Array.isArray(parsed)) {
    throw new Error('Corrupted vault payload');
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
