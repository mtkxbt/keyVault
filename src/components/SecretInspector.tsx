import React, {useEffect, useMemo, useState} from 'react';
import {
  CheckCircle2,
  Copy,
  Eye,
  EyeOff,
  X,
} from 'lucide-react';
import {deriveWalletAddressesCached} from '../crypto/bip39Engine';
import type {VaultSecret} from '../types/vault';
import {ConfirmDialog} from './ConfirmDialog';
import {WalletAddressesCard} from './WalletAddressesCard';

interface SecretInspectorProps {
  secret: VaultSecret;
  clipboardSeconds: number;
  onCopySensitive: (text: string) => Promise<void>;
  onClearClipboard: () => Promise<void>;
  onEdit: (secret: VaultSecret) => void;
  onDelete: (id: string) => Promise<void>;
  onClose?: () => void;
}

const REVEAL_DURATION_SEC = 30;

export const SecretInspector: React.FC<SecretInspectorProps> = ({
  secret,
  clipboardSeconds,
  onCopySensitive,
  onClearClipboard,
  onEdit,
  onDelete,
  onClose,
}) => {
  const [revealSeconds, setRevealSeconds] = useState(0);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);

  // Reset reveal and delete confirmation whenever the selected secret changes
  useEffect(() => {
    setRevealSeconds(0);
    setConfirmDelete(false);
  }, [secret.id]);

  useEffect(() => {
    if (!onClose || confirmDelete) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [onClose, confirmDelete]);

  // Auto-mask timer
  useEffect(() => {
    if (revealSeconds <= 0) return;
    const timer = window.setInterval(() => {
      setRevealSeconds((prev) => Math.max(0, prev - 1));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [revealSeconds]);

  const isRevealed = revealSeconds > 0;

  const handleCopy = (text: string) => {
    void onCopySensitive(text);
  };

  const handleClearClipboardNow = () => {
    void onClearClipboard();
  };

  const handleConfirmDelete = async () => {
    setIsDeleting(true);
    try {
      await onDelete(secret.id);
      setConfirmDelete(false);
    } finally {
      setIsDeleting(false);
    }
  };

  const copyPayload = (() => {
    switch (secret.type) {
      case 'seedphrase':
        return secret.words.join(' ');
      case 'password':
        return secret.password;
      case 'descriptor':
        return secret.descriptor;
      case 'note':
        return secret.body;
    }
  })();

  const derivedAddresses = useMemo(() => {
    if (secret.type !== 'seedphrase') return null;
    return deriveWalletAddressesCached(
      secret.id,
      secret.words.join(' '),
      secret.passphrase,
      secret.derivationHint,
    );
  }, [secret]);

  return (
    <div className="rounded-[18px] border border-border-hairline bg-surface p-6">
      {/* Card Header matching VaultCardHeader anatomy */}
      <div className="flex items-center justify-between gap-3">
        <div className="min-w-0 flex-1">
          <h2 className="text-[17px] font-semibold tracking-[-0.022em] text-ink break-words">
            {secret.title}
          </h2>
        </div>

        {onClose && (
          <div className="flex items-center shrink-0">
            <button
              type="button"
              onClick={onClose}
              aria-label="Close"
              title="Close"
              className="h-9 w-9 inline-flex items-center justify-center rounded-[8px] text-ink-muted hover:text-ink hover:bg-surface-subtle transition-colors active:scale-95"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        )}
      </div>

      {/* Action controls: Reveal & Copy */}
      <div className="mt-4 flex flex-wrap items-center justify-end gap-2.5">
        <div className="flex items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={() =>
              setRevealSeconds((prev) => (prev > 0 ? 0 : REVEAL_DURATION_SEC))
            }
            aria-label={
              isRevealed
                ? `Hide secret (${revealSeconds}s)`
                : 'Reveal secret (30s)'
            }
            title={
              isRevealed
                ? `Hide secret (${revealSeconds}s)`
                : 'Reveal secret (30s)'
            }
            className={`h-9 w-9 inline-flex items-center justify-center rounded-full transition-colors active:scale-95 ${
              isRevealed
                ? 'border border-[var(--color-accent-ink)]/35 bg-primary-soft text-accent-ink'
                : 'border border-primary-border bg-primary hover:bg-primary-hover text-on-primary'
            }`}
          >
            {isRevealed ? (
              <EyeOff className="w-4 h-4" />
            ) : (
              <Eye className="w-4 h-4" />
            )}
          </button>

          <button
            type="button"
            onClick={() => void handleCopy(copyPayload)}
            aria-label="Copy value"
            title="Copy value"
            className="h-9 w-9 inline-flex items-center justify-center rounded-full border border-border-hairline bg-surface text-ink-secondary hover:bg-surface-subtle transition-colors active:scale-95"
          >
            <Copy className="w-4 h-4 text-accent-ink" />
          </button>
        </div>

        {clipboardSeconds > 0 && (
          <div className="min-w-0 flex items-center gap-2 text-xs font-mono tabular-nums text-accent-ink whitespace-nowrap">
            <CheckCircle2 className="w-3.5 h-3.5 shrink-0" />
            <span>{clipboardSeconds}s</span>
            <button
              type="button"
              onClick={() => void handleClearClipboardNow()}
              className="underline text-ink-muted hover:text-ink shrink-0"
            >
              Clear
            </button>
          </div>
        )}
      </div>

      {/* Type-specific display */}
      <div className="mt-4">
        {secret.type === 'seedphrase' && (
          <div className="space-y-4">
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-2.5">
              {secret.words.map((word, index) => (
                <div
                  key={`${index}-${word}`}
                  className="flex items-center gap-2.5 rounded-[11px] border border-border-hairline bg-surface px-3 py-2.5"
                >
                  <span className="font-mono text-xs tabular-nums text-ink-muted w-5 text-right select-none">
                    {String(index + 1).padStart(2, '0')}
                  </span>
                  <span className="font-mono text-[14px] text-ink tracking-wide">
                    {isRevealed ? word : '••••••'}
                  </span>
                </div>
              ))}
            </div>

            {derivedAddresses && (
              <WalletAddressesCard
                addresses={derivedAddresses}
                masked={!isRevealed}
                onCopy={(value) => void handleCopy(value)}
              />
            )}
          </div>
        )}

        {secret.type === 'password' && (
          <div className="space-y-3">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div className="rounded-[11px] border border-border-hairline bg-surface p-3.5 flex items-center justify-between gap-3">
                <div className="min-w-0">
                  <div className="text-xs text-ink-muted">
                    Username / Account
                  </div>
                  <div className="mt-1 font-mono text-[14px] text-ink truncate">
                    {secret.username || 'Not specified'}
                  </div>
                </div>
                {secret.username && (
                  <button
                    type="button"
                    onClick={() => void handleCopy(secret.username)}
                    className="h-9 w-9 flex items-center justify-center rounded-lg text-ink-muted hover:text-ink hover:bg-surface-subtle transition-colors shrink-0"
                    aria-label="Copy username"
                    title="Copy username"
                  >
                    <Copy className="w-4 h-4" />
                  </button>
                )}
              </div>
              <div className="rounded-[11px] border border-border-hairline bg-surface p-3.5">
                <div className="text-xs text-ink-muted">Service / Hostname</div>
                <div className="mt-1 font-mono text-[14px] text-ink truncate">
                  {secret.url || 'Not specified'}
                </div>
              </div>
            </div>

            <div className="rounded-[11px] border border-border-hairline bg-surface p-3.5">
              <div className="text-xs text-ink-muted">Password</div>
              <div className="mt-1.5 font-mono text-[15px] text-ink break-all">
                {isRevealed ? secret.password : '••••••••••••••••••••'}
              </div>
            </div>

            {secret.notes && (
              <div className="rounded-[11px] border border-border-hairline bg-surface p-3.5">
                <div className="text-xs text-ink-muted">Notes</div>
                <p className="mt-1.5 text-[14px] text-ink whitespace-pre-wrap leading-relaxed">
                  {isRevealed
                    ? secret.notes
                    : 'Reveal secret to view notes.'}
                </p>
              </div>
            )}
          </div>
        )}

        {secret.type === 'descriptor' && (
          <div className="space-y-3">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div className="rounded-[11px] border border-border-hairline bg-surface p-3.5">
                <div className="text-xs text-ink-muted">Network</div>
                <div className="mt-1 font-mono text-[14px] text-ink capitalize">
                  {secret.network}
                </div>
              </div>
              <div className="rounded-[11px] border border-border-hairline bg-surface p-3.5">
                <div className="text-xs text-ink-muted">Master Fingerprint</div>
                <div className="mt-1 font-mono text-[14px] text-ink">
                  {secret.fingerprint || 'Not specified'}
                </div>
              </div>
            </div>

            <div className="rounded-[11px] border border-border-hairline bg-surface p-3.5">
              <div className="text-xs text-ink-muted">Output Descriptor</div>
              <pre className="mt-2 font-mono text-xs text-ink whitespace-pre-wrap break-all leading-relaxed">
                {isRevealed
                  ? secret.descriptor
                  : '••••••••••••••••••••••••••••••••••••••••••••••••••••••••'}
              </pre>
            </div>

            {secret.notes && (
              <div className="rounded-[11px] border border-border-hairline bg-surface p-3.5">
                <div className="text-xs text-ink-muted">Quorum Notes</div>
                <p className="mt-1.5 text-[14px] text-ink whitespace-pre-wrap leading-relaxed">
                  {isRevealed
                    ? secret.notes
                    : 'Reveal secret to view notes.'}
                </p>
              </div>
            )}
          </div>
        )}

        {secret.type === 'note' && (
          <div className="rounded-[11px] border border-border-hairline bg-surface p-3.5">
            <div className="text-xs text-ink-muted">Encrypted Note</div>
            <p className="mt-2 text-[14px] text-ink whitespace-pre-wrap leading-relaxed">
              {isRevealed
                ? secret.body
                : '••••••••••••••••••••••••••••••••••••••••'}
            </p>
          </div>
        )}
      </div>

      <div className="mt-4 font-mono text-xs tabular-nums text-ink-muted">
        Updated{' '}
        {new Date(secret.updatedAt).toLocaleString(undefined, {
          dateStyle: 'short',
          timeStyle: 'short',
        })}
      </div>

      <div className="mt-5 grid grid-cols-2 gap-3">
        <button
          type="button"
          onClick={() => setConfirmDelete(true)}
          className="w-full min-h-[44px] px-5 rounded-full bg-danger-soft text-[14px] font-semibold text-danger hover:opacity-90 transition-opacity active:scale-95"
        >
          Delete
        </button>
        <button
          type="button"
          onClick={() => onEdit(secret)}
          className="w-full min-h-[44px] px-6 rounded-full border border-primary-border bg-primary hover:bg-primary-hover text-[14px] font-semibold text-on-primary transition-colors active:scale-95"
        >
          Edit
        </button>
      </div>

      <ConfirmDialog
        open={confirmDelete}
        title="Delete Secret"
        description={`Permanently delete "${secret.title}" from this vault?`}
        confirmLabel="Delete"
        isBusy={isDeleting}
        onCancel={() => setConfirmDelete(false)}
        onConfirm={() => void handleConfirmDelete()}
      />
    </div>
  );
};
