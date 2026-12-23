import React, {useState} from 'react';
import {Check, Copy} from 'lucide-react';
import type {DerivedWalletAddresses} from '../crypto/bip39Engine';

interface WalletAddressesCardProps {
  addresses: DerivedWalletAddresses;
  masked?: boolean;
  onCopy?: (value: string, label: string) => void | Promise<void>;
}

export const WalletAddressesCard: React.FC<WalletAddressesCardProps> = ({
  addresses,
  masked = false,
  onCopy,
}) => {
  const [copiedKey, setCopiedKey] = useState<'btc' | 'eth' | null>(null);

  const handleCopyAddress = async (
    key: 'btc' | 'eth',
    value: string,
    label: string,
  ) => {
    if (masked) return;
    if (onCopy) {
      await onCopy(value, label);
    } else {
      try {
        await navigator.clipboard.writeText(value);
      } catch {
        // Ignore clipboard permission failure
        return;
      }
    }
    setCopiedKey(key);
    window.setTimeout(() => {
      setCopiedKey((prev) => (prev === key ? null : prev));
    }, 2000);
  };

  const rows: Array<{
    key: 'btc' | 'eth';
    network: string;
    address: string;
    copyLabel: string;
  }> = [
    {
      key: 'eth',
      network: 'EVM',
      address: addresses.ethAddress,
      copyLabel: 'EVM address copied',
    },
    {
      key: 'btc',
      network: 'Bitcoin',
      address: addresses.btcAddress,
      copyLabel: 'Bitcoin address copied',
    },
  ];

  return (
    <div className="w-full space-y-2.5">
      {rows.map((row) => (
        <div
          key={row.key}
          className="w-full flex items-center justify-between gap-3 rounded-[11px] border border-border-hairline bg-surface px-3.5 py-2.5"
        >
          <span className="min-w-0 flex-1 font-mono text-xs text-ink leading-[1.5] break-all">
            {masked ? '••••••••••••••••••••••••••••••••••••••••' : row.address}
          </span>
          <button
            type="button"
            disabled={masked}
            onClick={() =>
              void handleCopyAddress(row.key, row.address, row.copyLabel)
            }
            aria-label={
              masked ? `Reveal to copy ${row.network} address` : `Copy ${row.network} address`
            }
            title={
              masked ? `Reveal to copy ${row.network} address` : `Copy ${row.network} address`
            }
            className="h-8 w-8 inline-flex items-center justify-center rounded-[8px] text-ink-muted hover:text-ink hover:bg-surface-subtle transition-colors shrink-0 active:scale-95 disabled:opacity-40 disabled:cursor-not-allowed disabled:hover:text-ink-muted disabled:hover:bg-transparent disabled:active:scale-100"
          >
            {copiedKey === row.key ? (
              <Check className="w-3.5 h-3.5 text-accent-ink" />
            ) : (
              <Copy className="w-3.5 h-3.5" />
            )}
          </button>
        </div>
      ))}
    </div>
  );
};
