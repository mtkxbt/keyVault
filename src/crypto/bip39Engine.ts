import {HDKey} from '@scure/bip32';
import {bech32, hex} from '@scure/base';
import {
  generateMnemonic,
  mnemonicToSeedSync,
  validateMnemonic,
} from '@scure/bip39';
import {wordlist} from '@scure/bip39/wordlists/english.js';
import {secp256k1} from '@noble/curves/secp256k1.js';
import {ripemd160} from '@noble/hashes/legacy.js';
import {sha256} from '@noble/hashes/sha2.js';
import {keccak_256} from '@noble/hashes/sha3.js';
import type {SeedWordCount} from '../types/vault';

const WORD_SET = new Set(wordlist);

export function normalizeMnemonic(phrase: string): string {
  return phrase
    .trim()
    .toLowerCase()
    .replace(/\s+/g, ' ');
}

export function splitMnemonicWords(phrase: string): string[] {
  const normalized = normalizeMnemonic(phrase);
  if (!normalized) return [];
  return normalized.split(' ');
}

export function generateBip39Mnemonic(wordCount: SeedWordCount): string {
  const strength = wordCount === 24 ? 256 : 128;
  return generateMnemonic(wordlist, strength);
}

export function validateBip39Mnemonic(phrase: string): boolean {
  const normalized = normalizeMnemonic(phrase);
  if (!normalized) return false;
  return validateMnemonic(normalized, wordlist);
}

export function isValidBip39Word(word: string): boolean {
  return WORD_SET.has(word.trim().toLowerCase());
}

export function searchBip39Words(prefix: string, limit: number = 6): string[] {
  const clean = prefix.trim().toLowerCase();
  if (!clean) return [];
  const matches: string[] = [];
  for (const w of wordlist) {
    if (w.startsWith(clean)) {
      matches.push(w);
      if (matches.length >= limit) break;
    }
  }
  return matches;
}

export interface DerivedWalletAddresses {
  btcAddress: string;
  btcPath: string;
  ethAddress: string;
  ethPath: string;
}

const DEFAULT_BTC_PATH = "m/84'/0'/0'/0/0";
const DEFAULT_ETH_PATH = "m/44'/60'/0'/0/0";

function resolveAccountReceivePath(
  hint: string | undefined,
  purposePrefix: string,
  fallbackPath: string,
): string {
  const clean = (hint ?? '').trim();
  if (!clean.startsWith(purposePrefix)) return fallbackPath;
  const parts = clean.split('/').filter(Boolean);
  // Expect e.g. m / 84' / 0' / 0' (4 parts) or full .../0/0 (6 parts)
  if (parts.length === 4 && parts.every((p, i) => i === 0 ? p === 'm' : /^\d+'?$/.test(p))) {
    return `${clean}/0/0`;
  }
  if (parts.length === 6 && parts.every((p, i) => i === 0 ? p === 'm' : /^\d+'?$/.test(p))) {
    return clean;
  }
  return fallbackPath;
}

function toEip55ChecksumAddress(rawHex40: string): string {
  const lower = rawHex40.toLowerCase();
  const hashHex = hex.encode(keccak_256(new TextEncoder().encode(lower)));
  let out = '0x';
  for (let i = 0; i < 40; i++) {
    out += parseInt(hashHex[i], 16) >= 8 ? lower[i].toUpperCase() : lower[i];
  }
  return out;
}

export function deriveWalletAddresses(
  phrase: string,
  passphrase: string = '',
  derivationHint?: string,
): DerivedWalletAddresses | null {
  const normalized = normalizeMnemonic(phrase);
  if (!normalized || !validateMnemonic(normalized, wordlist)) {
    return null;
  }

  try {
    const seed = mnemonicToSeedSync(normalized, passphrase);
    const root = HDKey.fromMasterSeed(seed);

    const btcPath = resolveAccountReceivePath(
      derivationHint,
      "m/84'/",
      DEFAULT_BTC_PATH,
    );
    const btcChild = root.derive(btcPath);
    if (!btcChild.publicKey) return null;
    const hash160 = ripemd160(sha256(btcChild.publicKey));
    const hrp = btcPath.startsWith("m/84'/1'/") ? 'tb' : 'bc';
    const btcAddress = bech32.encode(hrp, [0, ...bech32.toWords(hash160)]);

    const ethPath = resolveAccountReceivePath(
      derivationHint,
      "m/44'/60'/",
      DEFAULT_ETH_PATH,
    );
    const ethChild = root.derive(ethPath);
    if (!ethChild.publicKey) return null;
    const uncompressedNoPrefix = secp256k1.Point.fromBytes(ethChild.publicKey)
      .toBytes(false)
      .slice(1);
    const ethRawHex = hex.encode(keccak_256(uncompressedNoPrefix).slice(-20));
    const ethAddress = toEip55ChecksumAddress(ethRawHex);

    return {
      btcAddress,
      btcPath,
      ethAddress,
      ethPath,
    };
  } catch {
    return null;
  }
}

const derivedAddressCache = new Map<string, DerivedWalletAddresses>();

export function deriveWalletAddressesCached(
  cacheScope: string,
  phrase: string,
  passphrase: string = '',
  derivationHint?: string,
): DerivedWalletAddresses | null {
  const key = `${cacheScope}|${normalizeMnemonic(phrase)}|${passphrase}|${derivationHint ?? ''}`;
  const cached = derivedAddressCache.get(key);
  if (cached) return cached;
  const derived = deriveWalletAddresses(phrase, passphrase, derivationHint);
  if (derived) {
    derivedAddressCache.set(key, derived);
  }
  return derived;
}

export function clearDerivedAddressCache(scopePrefix?: string): void {
  if (!scopePrefix) {
    derivedAddressCache.clear();
    return;
  }
  const prefix = `${scopePrefix}|`;
  for (const key of derivedAddressCache.keys()) {
    if (key.startsWith(prefix)) {
      derivedAddressCache.delete(key);
    }
  }
}

export function shortenAddress(address: string): string {
  if (address.length <= 13) return address;
  return `${address.slice(0, 6)}...${address.slice(-4)}`;
}

export interface DescriptorValidation {
  valid: boolean;
  kind: string;
  error?: string;
}

const DESCRIPTOR_PREFIXES = [
  {prefix: 'wpkh(', label: 'Native SegWit (P2WPKH)'},
  {prefix: 'wsh(', label: 'SegWit Script (P2WSH)'},
  {prefix: 'sh(', label: 'Nested SegWit (P2SH)'},
  {prefix: 'tr(', label: 'Taproot (P2TR)'},
  {prefix: 'pkh(', label: 'Legacy (P2PKH)'},
  {prefix: 'pk(', label: 'Pay to Pubkey'},
  {prefix: 'multi(', label: 'Multisig'},
  {prefix: 'sortedmulti(', label: 'Sorted Multisig'},
  {prefix: 'combo(', label: 'Combo Script'},
];

export function validateWalletDescriptor(raw: string): DescriptorValidation {
  const trimmed = raw.trim();
  if (!trimmed) {
    return {valid: false, kind: 'Empty', error: 'Descriptor cannot be empty.'};
  }

  const matched = DESCRIPTOR_PREFIXES.find((item) =>
    trimmed.toLowerCase().startsWith(item.prefix),
  );
  if (!matched) {
    return {
      valid: false,
      kind: 'Unknown',
      error:
        'Must start with a valid Bitcoin descriptor function (wpkh, wsh, sh, tr, pkh, sortedmulti).',
    };
  }

  const [body, checksum] = trimmed.split('#');
  if (checksum !== undefined && !/^[qpzry9x8gf2tvdw0s3jn54khce6mua7l]{8}$/.test(checksum)) {
    return {
      valid: false,
      kind: matched.label,
      error: 'Optional descriptor checksum after # must be 8 bech32 characters.',
    };
  }

  let depth = 0;
  for (let i = 0; i < body.length; i++) {
    const ch = body[i];
    if (ch === '(') depth++;
    else if (ch === ')') depth--;
    if (depth < 0) {
      return {
        valid: false,
        kind: matched.label,
        error: 'Unbalanced closing parenthesis in descriptor.',
      };
    }
  }

  if (depth !== 0 || !body.endsWith(')')) {
    return {
      valid: false,
      kind: matched.label,
      error: 'Descriptor parentheses are not balanced.',
    };
  }

  return {valid: true, kind: matched.label};
}
