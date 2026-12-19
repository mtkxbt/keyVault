import React, {useEffect, useRef, useState} from 'react';
import {
  Lock,
  Moon,
  MoreHorizontal,
  Settings,
  ShieldCheck,
  Sun,
} from 'lucide-react';
import type {ResolvedTheme} from '../hooks/useTheme';
import type {VaultTab} from '../types/vault';

interface VaultHeaderProps {
  activeTab: VaultTab;
  seedCount: number;
  resolvedTheme: ResolvedTheme;
  onSelectTab: (tab: Exclude<VaultTab, 'create'>) => void;
  onToggleTheme: () => void;
  onLock: () => void;
}

export const VaultHeader: React.FC<VaultHeaderProps> = ({
  activeTab,
  seedCount,
  resolvedTheme,
  onSelectTab,
  onToggleTheme,
  onLock,
}) => {
  const [moreMenuOpen, setMoreMenuOpen] = useState(false);
  const headerRef = useRef<HTMLElement | null>(null);

  const isDark = resolvedTheme === 'dark';

  useEffect(() => {
    if (!moreMenuOpen) return;

    const handlePointerDown = (event: MouseEvent | TouchEvent) => {
      if (
        headerRef.current &&
        !headerRef.current.contains(event.target as Node)
      ) {
        setMoreMenuOpen(false);
      }
    };

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setMoreMenuOpen(false);
      }
    };

    document.addEventListener('mousedown', handlePointerDown);
    document.addEventListener('touchstart', handlePointerDown);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handlePointerDown);
      document.removeEventListener('touchstart', handlePointerDown);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [moreMenuOpen]);

  const handleNavTabSelect = (tab: Exclude<VaultTab, 'create'>) => {
    onSelectTab(tab);
    setMoreMenuOpen(false);
  };

  const isSeedsActive = activeTab === 'vault';

  return (
    <header
      ref={headerRef}
      className="sticky top-0 z-30 h-16 border-b border-border-hairline bg-surface"
    >
      <div className="max-w-[1440px] mx-auto h-full px-4 sm:px-6 lg:px-8 flex items-center justify-between gap-4">
        <div className="h-full flex items-center gap-4 sm:gap-8 min-w-0">
          <button
            type="button"
            onClick={() => handleNavTabSelect('vault')}
            className="h-10 inline-flex items-center gap-2.5 text-left whitespace-nowrap shrink-0"
          >
            <ShieldCheck className="w-5 h-5 text-accent-ink shrink-0" />
            <span className="font-logo text-[19px] font-semibold tracking-[-0.02em] text-ink leading-none">
              keyVault
            </span>
          </button>

          <nav aria-label="Primary navigation" className="h-full flex items-center">
            <button
              type="button"
              onClick={() => handleNavTabSelect('vault')}
              className={`relative h-full px-2.5 inline-flex items-center gap-1.5 text-[14px] leading-none whitespace-nowrap shrink-0 transition-colors ${
                isSeedsActive
                  ? 'text-accent-ink font-semibold'
                  : 'text-ink-muted font-normal hover:text-ink'
              }`}
            >
              <span>Seeds</span>
              <span
                className={`min-w-[18px] px-1.5 py-0.5 rounded-full font-mono text-[11px] font-medium tabular-nums leading-none text-center transition-colors ${
                  isSeedsActive
                    ? 'bg-primary-soft text-accent-ink'
                    : 'bg-surface-subtle text-ink-muted'
                }`}
              >
                {seedCount}
              </span>
              {isSeedsActive && (
                <span
                  aria-hidden="true"
                  className="absolute inset-x-0 bottom-0 h-0.5 bg-accent-ink"
                />
              )}
            </button>
          </nav>
        </div>

        <div className="relative h-full flex items-center shrink-0">
          <button
            type="button"
            onClick={() => setMoreMenuOpen((prev) => !prev)}
            aria-haspopup="menu"
            aria-expanded={moreMenuOpen}
            aria-label="More options"
            className={`h-10 w-10 inline-flex items-center justify-center rounded-[8px] transition-colors shrink-0 active:scale-95 ${
              moreMenuOpen || activeTab === 'settings'
                ? 'bg-primary-soft text-accent-ink'
                : 'text-ink-muted hover:text-ink hover:bg-surface-subtle'
            }`}
          >
            <MoreHorizontal className="w-[18px] h-[18px]" />
          </button>

          {moreMenuOpen && (
            <div
              role="menu"
              aria-label="More options"
              className="absolute right-0 top-full mt-1 flex items-center gap-1 rounded-[14px] border border-border-hairline bg-surface p-1.5 shadow-md z-40"
            >
              <button
                type="button"
                role="menuitem"
                onClick={() => handleNavTabSelect('settings')}
                aria-label="Settings"
                title="Settings"
                className={`h-9 w-9 rounded-[8px] inline-flex items-center justify-center transition-colors shrink-0 active:scale-95 ${
                  activeTab === 'settings'
                    ? 'bg-primary-soft text-accent-ink'
                    : 'text-ink-muted hover:text-ink hover:bg-surface-subtle'
                }`}
              >
                <Settings className="w-4 h-4" />
              </button>

              <button
                type="button"
                role="menuitem"
                onClick={() => {
                  onToggleTheme();
                  setMoreMenuOpen(false);
                }}
                aria-label={isDark ? 'Light' : 'Dark'}
                title={isDark ? 'Light' : 'Dark'}
                className="h-9 w-9 rounded-[8px] inline-flex items-center justify-center text-ink-muted hover:text-ink hover:bg-surface-subtle transition-colors shrink-0 active:scale-95"
              >
                {isDark ? (
                  <Sun className="w-4 h-4" />
                ) : (
                  <Moon className="w-4 h-4" />
                )}
              </button>

              <button
                type="button"
                role="menuitem"
                onClick={() => {
                  setMoreMenuOpen(false);
                  onLock();
                }}
                aria-label="Lock Vault"
                title="Lock Vault"
                className="h-9 w-9 rounded-[8px] inline-flex items-center justify-center text-accent-ink hover:bg-surface-subtle transition-colors shrink-0 active:scale-95"
              >
                <Lock className="w-4 h-4" />
              </button>
            </div>
          )}
        </div>
      </div>
    </header>
  );
};
