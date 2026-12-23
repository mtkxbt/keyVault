export type SecretType = 'seedphrase' | 'password' | 'descriptor' | 'note';

export type VaultTab = 'vault' | 'create' | 'settings';

export type SeedWordCount = 12 | 24;

export type DescriptorNetwork = 'mainnet' | 'testnet';

export interface BaseSecret {
  id: string;
  title: string;
  type: SecretType;
  createdAt: string;
  updatedAt: string;
}

export interface SeedPhraseSecret extends BaseSecret {
  type: 'seedphrase';
  words: string[];
  wordCount: SeedWordCount;
  passphrase: string;
  derivationHint: string;
  checksumValid: boolean;
}

export interface PasswordSecret extends BaseSecret {
  type: 'password';
  username: string;
  password: string;
  url: string;
  notes: string;
}

export interface WalletDescriptorSecret extends BaseSecret {
  type: 'descriptor';
  descriptor: string;
  network: DescriptorNetwork;
  fingerprint: string;
  notes: string;
}

export interface NoteSecret extends BaseSecret {
  type: 'note';
  body: string;
}

export type VaultSecret =
  | SeedPhraseSecret
  | PasswordSecret
  | WalletDescriptorSecret
  | NoteSecret;

export interface SecuritySettings {
  maxAttempts: number;
  autoLockMinutes: number;
}

export interface SecurityState {
  failedAttempts: number;
  maxAttempts: number;
  lockedUntilTimestamp: number | null;
  autoLockMinutes: number;
}

export interface SealedVaultEnvelope {
  version: 1;
  kdf: {
    algorithm: 'PBKDF2';
    hash: 'SHA-256';
    iterations: number;
    saltBase64: string;
  };
  cipher: {
    algorithm: 'AES-GCM';
    ivBase64: string;
    ciphertextBase64: string;
  };
  securityState: SecurityState;
}

export type ImportMode = 'merge' | 'replace';

export interface ImportVaultResult {
  mode: ImportMode;
  addedCount: number;
  skippedCount: number;
  totalCount: number;
}
