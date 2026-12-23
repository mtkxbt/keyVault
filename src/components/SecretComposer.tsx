import React, {useEffect, useMemo, useState} from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Loader2,
  RefreshCw,
  X,
} from 'lucide-react';
import {
  deriveWalletAddresses,
  generateBip39Mnemonic,
  isValidBip39Word,
  searchBip39Words,
  splitMnemonicWords,
  validateBip39Mnemonic,
  validateWalletDescriptor,
} from '../crypto/bip39Engine';
import {generateSecurePassword} from '../crypto/vaultCrypto';
import type {
  DescriptorNetwork,
  SecretType,
  SeedWordCount,
  VaultSecret,
} from '../types/vault';
import {NO_SUGGESTIONS_INPUT_PROPS} from '../utils/noSuggestionsProps';
import {InlineErrorAlert} from './AlertBanner';
import {WalletAddressesCard} from './WalletAddressesCard';

interface SecretComposerProps {
  editingSecret: VaultSecret | null;
  defaultType?: SecretType;
  isSaving: boolean;
  onCopySensitive?: (text: string) => Promise<void>;
  onSave: (secret: VaultSecret) => Promise<void>;
  onCancel: () => void;
}

const TYPE_LABELS: Record<SecretType, string> = {
  seedphrase: 'Seed Phrase',
  password: 'Password',
  descriptor: 'Descriptor',
  note: 'Secret Note',
};

function createSecretId(): string {
  if (typeof window.crypto.randomUUID === 'function') {
    return window.crypto.randomUUID();
  }
  const bytes = new Uint8Array(16);
  window.crypto.getRandomValues(bytes);
  return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
}

export const SecretComposer: React.FC<SecretComposerProps> = ({
  editingSecret,
  defaultType = 'seedphrase',
  isSaving,
  onCopySensitive,
  onSave,
  onCancel,
}) => {
  const type: SecretType = editingSecret?.type ?? defaultType;
  const [title, setTitle] = useState(editingSecret?.title ?? '');
  const [formError, setFormError] = useState<string | null>(null);

  useEffect(() => {
    if (isSaving) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        onCancel();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [isSaving, onCancel]);

  // Seed phrase state
  const initialSeed =
    editingSecret?.type === 'seedphrase' ? editingSecret : null;
  const [wordCount, setWordCount] = useState<SeedWordCount>(
    initialSeed ? initialSeed.wordCount : 12,
  );
  const [mnemonicInput, setMnemonicInput] = useState(
    initialSeed ? initialSeed.words.join(' ') : '',
  );
  const [passphrase, setPassphrase] = useState(initialSeed?.passphrase ?? '');
  const [derivationHint, setDerivationHint] = useState(
    initialSeed?.derivationHint ?? "m/84'/0'/0'",
  );

  // Password state
  const [username, setUsername] = useState(
    editingSecret?.type === 'password' ? editingSecret.username : '',
  );
  const [passwordValue, setPasswordValue] = useState(
    editingSecret?.type === 'password' ? editingSecret.password : '',
  );
  const [urlValue, setUrlValue] = useState(
    editingSecret?.type === 'password' ? editingSecret.url : '',
  );
  const [passwordNotes, setPasswordNotes] = useState(
    editingSecret?.type === 'password' ? editingSecret.notes : '',
  );
  const [pwLength, setPwLength] = useState(20);
  const [pwUpper, setPwUpper] = useState(true);
  const [pwLower, setPwLower] = useState(true);
  const [pwDigits, setPwDigits] = useState(true);
  const [pwSymbols, setPwSymbols] = useState(true);

  // Descriptor state
  const [descriptorValue, setDescriptorValue] = useState(
    editingSecret?.type === 'descriptor' ? editingSecret.descriptor : '',
  );
  const [network, setNetwork] = useState<DescriptorNetwork>(
    editingSecret?.type === 'descriptor' ? editingSecret.network : 'mainnet',
  );
  const [fingerprint, setFingerprint] = useState(
    editingSecret?.type === 'descriptor' ? editingSecret.fingerprint : '',
  );
  const [descriptorNotes, setDescriptorNotes] = useState(
    editingSecret?.type === 'descriptor' ? editingSecret.notes : '',
  );

  // Note state
  const [noteBody, setNoteBody] = useState(
    editingSecret?.type === 'note' ? editingSecret.body : '',
  );

  const parsedWords = useMemo(
    () => splitMnemonicWords(mnemonicInput),
    [mnemonicInput],
  );
  const checksumValid = useMemo(
    () => validateBip39Mnemonic(mnemonicInput),
    [mnemonicInput],
  );

  const lastTypedWord = useMemo(() => {
    if (!mnemonicInput || mnemonicInput.endsWith(' ')) return '';
    return parsedWords[parsedWords.length - 1] ?? '';
  }, [mnemonicInput, parsedWords]);

  const wordSuggestions = useMemo(() => {
    if (!lastTypedWord || isValidBip39Word(lastTypedWord)) return [];
    return searchBip39Words(lastTypedWord, 6);
  }, [lastTypedWord]);

  const descriptorCheck = useMemo(
    () => validateWalletDescriptor(descriptorValue),
    [descriptorValue],
  );

  const derivedAddresses = useMemo(
    () =>
      type === 'seedphrase'
        ? deriveWalletAddresses(mnemonicInput, passphrase, derivationHint)
        : null,
    [type, mnemonicInput, passphrase, derivationHint],
  );

  const handleGenerateSeed = () => {
    const generated = generateBip39Mnemonic(wordCount);
    setMnemonicInput(generated);
    setPassphrase('');
    setDerivationHint("m/84'/0'/0'");
    setFormError(null);
  };

  const applySuggestion = (word: string) => {
    const tokens = splitMnemonicWords(mnemonicInput);
    if (tokens.length === 0) {
      setMnemonicInput(`${word} `);
      return;
    }
    tokens[tokens.length - 1] = word;
    setMnemonicInput(`${tokens.join(' ')} `);
  };

  const handleGeneratePassword = () => {
    const next = generateSecurePassword(pwLength, {
      upper: pwUpper,
      lower: pwLower,
      digits: pwDigits,
      symbols: pwSymbols,
    });
    setPasswordValue(next);
    setFormError(null);
  };

  const persistSecret = async (secret: VaultSecret) => {
    try {
      await onSave(secret);
    } catch (error) {
      setFormError(
        error instanceof Error ? error.message : 'Failed to save vault entry.',
      );
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (isSaving) return;
    setFormError(null);

    const cleanTitle = title.trim();
    if (!cleanTitle) {
      setFormError('Provide a descriptive label for this vault entry.');
      return;
    }

    const now = new Date().toISOString();
    const base = {
      id: editingSecret?.id ?? createSecretId(),
      title: cleanTitle,
      createdAt: editingSecret?.createdAt ?? now,
      updatedAt: now,
    };

    if (type === 'seedphrase') {
      const words = splitMnemonicWords(mnemonicInput);
      if (words.length !== 12 && words.length !== 24) {
        setFormError('Seed phrase must contain exactly 12 or 24 BIP39 words.');
        return;
      }
      const invalidWords = words.filter((w) => !isValidBip39Word(w));
      if (invalidWords.length > 0) {
        setFormError(
          `Unknown BIP39 word(s): ${invalidWords.slice(0, 3).join(', ')}. Check spelling.`,
        );
        return;
      }
      const isValid = validateBip39Mnemonic(words.join(' '));
      if (!isValid) {
        setFormError('BIP39 checksum failed. Verify word order before saving.');
        return;
      }
      await persistSecret({
        ...base,
        type: 'seedphrase',
        words,
        wordCount: words.length as SeedWordCount,
        passphrase,
        derivationHint: derivationHint.trim(),
        checksumValid: isValid,
      });
      return;
    }

    if (type === 'password') {
      if (!passwordValue) {
        setFormError('Password value cannot be empty.');
        return;
      }
      await persistSecret({
        ...base,
        type: 'password',
        username: username.trim(),
        password: passwordValue,
        url: urlValue.trim(),
        notes: passwordNotes.trim(),
      });
      return;
    }

    if (type === 'descriptor') {
      if (!descriptorCheck.valid) {
        setFormError(descriptorCheck.error ?? 'Enter a valid wallet descriptor.');
        return;
      }
      await persistSecret({
        ...base,
        type: 'descriptor',
        descriptor: descriptorValue.trim(),
        network,
        fingerprint: fingerprint.trim(),
        notes: descriptorNotes.trim(),
      });
      return;
    }

    if (!noteBody.trim()) {
      setFormError('Secret note body cannot be empty.');
      return;
    }
    await persistSecret({
      ...base,
      type: 'note',
      body: noteBody.trim(),
    });
  };

  return (
    <form
      onSubmit={handleSubmit}
      autoComplete="off"
      className="rounded-[18px] border border-border-hairline bg-surface p-6 space-y-4"
    >
      <div className="flex items-center justify-between gap-4">
        <div>
          <h2 className="text-[17px] font-semibold leading-[1.375] tracking-[-0.022em] text-ink">
            {editingSecret ? `Edit ${TYPE_LABELS[type]}` : `New ${TYPE_LABELS[type]}`}
          </h2>
        </div>
        <button
          type="button"
          onClick={onCancel}
          aria-label="Close"
          title="Close"
          className="h-9 w-9 inline-flex items-center justify-center rounded-[8px] text-ink-muted hover:text-ink hover:bg-surface-subtle transition-colors shrink-0 active:scale-95"
        >
          <X className="w-4 h-4" />
        </button>
      </div>

      <div className="flex flex-col md:flex-row md:items-center gap-4">
        <input
          id="entry-title"
          type="text"
          value={title}
          onChange={(e) => setTitle(e.target.value)}
          placeholder="Name"
          aria-label="Name"
          {...NO_SUGGESTIONS_INPUT_PROPS}
          className="w-full md:flex-1 md:min-w-0 h-11 rounded-input border border-border-hairline bg-surface px-3.5 text-[15px] text-ink placeholder:text-ink-muted/75 focus:outline-none focus:border-focus-ring"
        />

        {type === 'seedphrase' && (
          <div className="flex flex-wrap items-center justify-between md:justify-end gap-2.5 shrink-0">
            <div className="inline-flex items-center gap-1 p-1 rounded-full bg-surface border border-border-hairline shrink-0">
              {([12, 24] as const).map((count) => (
                <button
                  key={count}
                  type="button"
                  onClick={() => setWordCount(count)}
                  className={`h-9 px-3 rounded-full text-xs font-mono font-medium tabular-nums transition-colors active:scale-95 ${
                    wordCount === count
                      ? 'bg-primary-soft text-accent-ink'
                      : 'text-ink-muted hover:text-ink'
                  }`}
                >
                  {count} Words
                </button>
              ))}
            </div>

            <button
              type="button"
              onClick={handleGenerateSeed}
              className="min-h-[38px] inline-flex items-center justify-center rounded-full bg-primary-soft px-4 text-[13px] font-semibold text-accent-ink hover:opacity-90 transition-opacity whitespace-nowrap shrink-0 active:scale-95"
            >
              <span>Generate</span>
            </button>
          </div>
        )}
      </div>

      {type === 'seedphrase' && (
        <div className="space-y-4">
          <div>
            <textarea
              id="mnemonic-textarea"
              rows={4}
              value={mnemonicInput}
              onChange={(e) => setMnemonicInput(e.target.value)}
              placeholder="Mnemonic Words (space separated)"
              {...NO_SUGGESTIONS_INPUT_PROPS}
              className="w-full h-32 resize-none no-scrollbar rounded-textarea border border-border-hairline bg-surface p-3.5 font-mono text-[14px] leading-relaxed text-ink placeholder:text-ink-muted/75 focus:outline-none focus:border-focus-ring"
            />

            {wordSuggestions.length > 0 && (
              <div className="mt-2 flex flex-wrap items-center gap-2">
                <span className="text-xs text-ink-muted">BIP39 matches:</span>
                {wordSuggestions.map((word) => (
                  <button
                    key={word}
                    type="button"
                    onClick={() => applySuggestion(word)}
                    className="h-9 rounded-[8px] border border-border-hairline bg-surface-subtle px-2.5 font-mono text-xs text-accent-ink hover:border-focus-ring transition-colors active:scale-95"
                  >
                    {word}
                  </button>
                ))}
              </div>
            )}

            <div className="mt-2 flex items-center justify-between gap-3">
              {parsedWords.length > 0 ? (
                <div className="min-w-0 flex items-center gap-2 text-xs">
                  {checksumValid ? (
                    <>
                      <CheckCircle2 className="w-4 h-4 text-accent-ink shrink-0" />
                      <span className="text-accent-ink font-medium truncate">
                        Valid BIP39 & SHA-256
                      </span>
                    </>
                  ) : (
                    <>
                      <AlertTriangle className="w-4 h-4 text-warning shrink-0" />
                      <span className="text-warning truncate">
                        Checksum incomplete or invalid
                      </span>
                    </>
                  )}
                </div>
              ) : (
                <div />
              )}

              <div className="shrink-0 ml-auto">
                <span className="font-mono text-xs tabular-nums text-ink-muted whitespace-nowrap">
                  {parsedWords.length} / {wordCount} words
                </span>
              </div>
            </div>
          </div>

          {derivedAddresses && (
            <WalletAddressesCard
              addresses={derivedAddresses}
              onCopy={
                onCopySensitive
                  ? (value) => onCopySensitive(value)
                  : undefined
              }
            />
          )}
        </div>
      )}

      {type === 'password' && (
        <div className="space-y-3.5">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <div>
              <input
                id="pw-username"
                type="text"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                placeholder="Username / Account"
                aria-label="Username / Account"
                {...NO_SUGGESTIONS_INPUT_PROPS}
                className="w-full h-11 rounded-input border border-border-hairline bg-surface px-3.5 text-[15px] text-ink placeholder:text-ink-muted/75 focus:outline-none focus:border-focus-ring"
              />
            </div>
            <div>
              <input
                id="pw-url"
                type="text"
                value={urlValue}
                onChange={(e) => setUrlValue(e.target.value)}
                placeholder="Service / Hostname"
                aria-label="Service / Hostname"
                {...NO_SUGGESTIONS_INPUT_PROPS}
                className="w-full h-11 rounded-input border border-border-hairline bg-surface px-3.5 text-[15px] text-ink placeholder:text-ink-muted/75 focus:outline-none focus:border-focus-ring"
              />
            </div>
          </div>

          <div>
            <div className="flex items-center justify-end gap-2 mb-1.5">
              <button
                type="button"
                onClick={handleGeneratePassword}
                className="h-9 inline-flex items-center gap-1.5 text-xs font-semibold text-accent-ink hover:opacity-80"
              >
                <RefreshCw className="w-3.5 h-3.5" />
                <span>Generate Strong Password</span>
              </button>
            </div>
            <input
              id="pw-secret"
              type="text"
              value={passwordValue}
              onChange={(e) => setPasswordValue(e.target.value)}
              placeholder="Password"
              aria-label="Password"
              {...NO_SUGGESTIONS_INPUT_PROPS}
              className="w-full h-11 rounded-input border border-border-hairline bg-surface px-3.5 font-mono text-[14px] text-ink placeholder:text-ink-muted/75 focus:outline-none focus:border-focus-ring"
            />
          </div>

          <div className="rounded-[14px] border border-border-hairline bg-surface p-4 space-y-3">
            <div className="flex items-center justify-between text-xs">
              <span className="text-ink-muted">Generator Length</span>
              <span className="font-mono text-ink">{pwLength} characters</span>
            </div>
            <input
              type="range"
              min={12}
              max={40}
              value={pwLength}
              onChange={(e) => setPwLength(Number(e.target.value))}
              aria-label="Password length"
              className="w-full accent-primary"
            />
            <div className="flex flex-wrap gap-2">
              {[
                {label: 'A-Z', checked: pwUpper, toggle: () => setPwUpper((v) => !v)},
                {label: 'a-z', checked: pwLower, toggle: () => setPwLower((v) => !v)},
                {label: '0-9', checked: pwDigits, toggle: () => setPwDigits((v) => !v)},
                {label: 'Symbols', checked: pwSymbols, toggle: () => setPwSymbols((v) => !v)},
              ].map((pool) => (
                <button
                  key={pool.label}
                  type="button"
                  onClick={pool.toggle}
                  className={`h-9 px-3 rounded-[8px] border text-xs font-mono transition-colors active:scale-95 ${
                    pool.checked
                      ? 'border-focus-ring bg-primary-soft text-accent-ink'
                      : 'border-border-hairline bg-surface text-ink-muted'
                  }`}
                >
                  {pool.label}
                </button>
              ))}
            </div>
          </div>

          <div>
            <textarea
              id="pw-notes"
              rows={2}
              value={passwordNotes}
              onChange={(e) => setPasswordNotes(e.target.value)}
              placeholder="Additional Notes"
              aria-label="Additional Notes"
              {...NO_SUGGESTIONS_INPUT_PROPS}
              className="w-full rounded-textarea border border-border-hairline bg-surface p-3.5 text-[15px] text-ink placeholder:text-ink-muted/75 focus:outline-none focus:border-focus-ring"
            />
          </div>
        </div>
      )}

      {type === 'descriptor' && (
        <div className="space-y-3.5">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <div className="h-11 grid grid-cols-2 gap-2 p-1 rounded-[11px] bg-surface border border-border-hairline">
              {(['mainnet', 'testnet'] as const).map((net) => (
                <button
                  key={net}
                  type="button"
                  onClick={() => setNetwork(net)}
                  className={`h-full rounded-lg text-xs font-medium capitalize transition-colors ${
                    network === net
                      ? 'bg-primary-soft text-accent-ink font-semibold'
                      : 'text-ink-muted hover:text-ink'
                  }`}
                >
                  {net}
                </button>
              ))}
            </div>
            <div>
              <input
                id="desc-fingerprint"
                type="text"
                value={fingerprint}
                onChange={(e) => setFingerprint(e.target.value)}
                placeholder="Master Fingerprint (Optional)"
                aria-label="Master Fingerprint (Optional)"
                {...NO_SUGGESTIONS_INPUT_PROPS}
                className="w-full h-11 rounded-input border border-border-hairline bg-surface px-3.5 font-mono text-[14px] text-ink placeholder:text-ink-muted/75 focus:outline-none focus:border-focus-ring"
              />
            </div>
          </div>

          <div>
            <textarea
              id="desc-body"
              rows={4}
              value={descriptorValue}
              onChange={(e) => setDescriptorValue(e.target.value)}
              placeholder="Output Descriptor"
              aria-label="Output Descriptor"
              {...NO_SUGGESTIONS_INPUT_PROPS}
              className="w-full rounded-textarea border border-border-hairline bg-surface p-3.5 font-mono text-xs leading-relaxed text-ink placeholder:text-ink-muted/75 focus:outline-none focus:border-focus-ring"
            />
            {descriptorValue.trim().length > 0 && (
              <div className="mt-2 flex items-center gap-2 text-xs">
                {descriptorCheck.valid ? (
                  <>
                    <CheckCircle2 className="w-4 h-4 text-accent-ink shrink-0" />
                    <span className="text-accent-ink font-medium">
                      Valid syntax · {descriptorCheck.kind}
                    </span>
                  </>
                ) : (
                  <>
                    <AlertTriangle className="w-4 h-4 text-warning shrink-0" />
                    <span className="text-warning">{descriptorCheck.error}</span>
                  </>
                )}
              </div>
            )}
          </div>

          <div>
            <textarea
              id="desc-notes"
              rows={2}
              value={descriptorNotes}
              onChange={(e) => setDescriptorNotes(e.target.value)}
              placeholder="Signer & Quorum Notes"
              aria-label="Signer & Quorum Notes"
              {...NO_SUGGESTIONS_INPUT_PROPS}
              className="w-full rounded-textarea border border-border-hairline bg-surface p-3.5 text-[15px] text-ink placeholder:text-ink-muted/75 focus:outline-none focus:border-focus-ring"
            />
          </div>
        </div>
      )}

      {type === 'note' && (
        <div>
          <textarea
            id="note-body"
            rows={6}
            value={noteBody}
            onChange={(e) => setNoteBody(e.target.value)}
            placeholder="Encrypted Note Content"
            aria-label="Encrypted Note Content"
            {...NO_SUGGESTIONS_INPUT_PROPS}
            className="w-full rounded-textarea border border-border-hairline bg-surface p-3.5 text-[15px] leading-relaxed text-ink placeholder:text-ink-muted/75 focus:outline-none focus:border-focus-ring"
          />
        </div>
      )}

      {formError && <InlineErrorAlert message={formError} />}

      <div className="grid grid-cols-2 gap-3">
        <button
          type="button"
          onClick={onCancel}
          className="w-full min-h-[44px] px-5 rounded-full border border-border-hairline bg-surface text-[14px] font-semibold text-ink-secondary hover:bg-surface-subtle transition-colors active:scale-95"
        >
          Cancel
        </button>
        <button
          type="submit"
          disabled={isSaving}
          aria-label={isSaving ? 'Saving' : undefined}
          className="w-full min-h-[44px] inline-flex items-center justify-center px-6 rounded-full border border-primary-border bg-primary hover:bg-primary-hover text-[14px] font-semibold text-on-primary disabled:opacity-60 transition-colors active:scale-95"
        >
          {isSaving ? (
            <Loader2 className="w-4 h-4 animate-spin" />
          ) : (
            <span>Save</span>
          )}
        </button>
      </div>
    </form>
  );
};
