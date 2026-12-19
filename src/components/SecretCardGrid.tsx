import React, {useMemo} from 'react';
import {
  deriveWalletAddressesCached,
  shortenAddress,
} from '../crypto/bip39Engine';
import type {VaultSecret} from '../types/vault';

export function secretSummaryLine(secret: VaultSecret): string {
  switch (secret.type) {
    case 'seedphrase':
      return `BIP39 · ${secret.wordCount} words`;
    case 'password':
      return secret.username
        ? `Password · ${secret.username}`
        : 'Password Credential';
    case 'descriptor':
      return `Descriptor · ${secret.network}`;
    case 'note':
      return 'Encrypted Note';
  }
}

interface SecretCardProps {
  item: VaultSecret;
  onSelect: (secret: VaultSecret) => void;
}

const SecretCard: React.FC<SecretCardProps> = React.memo(({item, onSelect}) => {
  const addresses = useMemo(() => {
    if (item.type !== 'seedphrase') return null;
    return deriveWalletAddressesCached(
      item.id,
      item.words.join(' '),
      item.passphrase,
      item.derivationHint,
    );
  }, [item]);

  return (
    <button
      type="button"
      onClick={() => onSelect(item)}
      className="w-full flex flex-col justify-between rounded-[18px] border border-border-hairline bg-surface p-6 text-left hover:bg-surface-subtle/40 transition-colors active:scale-95"
    >
      <h3 className="text-[17px] font-semibold leading-[1.375] tracking-[-0.022em] text-ink break-words">
        {item.title}
      </h3>
      {addresses ? (
        <div className="mt-2.5 w-full space-y-0.5 font-mono text-xs text-ink-muted">
          <div className="truncate">{shortenAddress(addresses.ethAddress)}</div>
          <div className="flex items-baseline justify-between gap-2">
            <div className="min-w-0 truncate">
              {shortenAddress(addresses.btcAddress)}
            </div>
            {item.type === 'seedphrase' && (
              <span className="shrink-0 font-mono text-[11px] font-medium tabular-nums text-ink-muted whitespace-nowrap">
                {item.wordCount} Words
              </span>
            )}
          </div>
        </div>
      ) : (
        <div className="mt-2 text-xs text-ink-muted truncate">
          {secretSummaryLine(item)}
        </div>
      )}
    </button>
  );
});

interface SecretCardGridProps {
  secrets: VaultSecret[];
  onSelect: (secret: VaultSecret) => void;
}

export const SecretCardGrid: React.FC<SecretCardGridProps> = ({
  secrets,
  onSelect,
}) => {
  if (secrets.length === 0) {
    return (
      <div className="flex-1 flex items-center justify-center py-16 text-center text-[14px] text-ink-muted">
        No matching entries.
      </div>
    );
  }

  return (
    <div className="mt-6 grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-5">
      {secrets.map((item) => (
        <SecretCard key={item.id} item={item} onSelect={onSelect} />
      ))}
    </div>
  );
};
