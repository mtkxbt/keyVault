import React from 'react';
import {Lock, Moon, Settings, Sun} from 'lucide-react';
import type {ResolvedTheme} from '../hooks/useTheme';
import type {VaultTab} from '../types/vault';
import {Tooltip} from './Tooltip';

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
  const isDark = resolvedTheme === 'dark';
  const isSeedsActive = activeTab === 'vault';

  const actions = [
    {
      key: 'theme',
      label: isDark ? 'Light mode' : 'Dark mode',
      align: 'center' as const,
      icon: isDark ? (
        <Sun className="w-[18px] h-[18px] shrink-0" />
      ) : (
        <Moon className="w-[18px] h-[18px] shrink-0" />
      ),
      active: false,
      onClick: onToggleTheme,
    },
    {
      key: 'settings',
      label: 'Settings',
      align: 'center' as const,
      icon: <Settings className="w-[18px] h-[18px] shrink-0" />,
      active: activeTab === 'settings',
      onClick: () => onSelectTab('settings'),
    },
    {
      key: 'lock',
      label: 'Lock vault',
      align: 'end' as const,
      icon: <Lock className="w-[18px] h-[18px] shrink-0" />,
      active: false,
      onClick: onLock,
    },
  ];

  return (
    <header className="sticky top-0 z-30 h-16 border-b border-border-hairline bg-surface">
      <div className="max-w-[1440px] mx-auto h-full px-4 sm:px-6 lg:px-8 flex items-center justify-between gap-4">
        <div className="flex items-center gap-4 sm:gap-6 min-w-0">
          <button
            type="button"
            onClick={() => onSelectTab('vault')}
            className="h-10 inline-flex items-center text-left whitespace-nowrap shrink-0"
          >
            <span className="font-logo text-[19px] font-semibold tracking-[-0.02em] text-ink leading-none">
              keyVault
            </span>
          </button>

          <nav aria-label="Primary navigation" className="inline-flex items-center">
            <Tooltip content="View seeds" side="bottom" align="start" delayMs={150}>
              <button
                type="button"
                onClick={() => onSelectTab('vault')}
                aria-current={isSeedsActive ? 'page' : undefined}
                className={`h-9 px-3.5 inline-flex items-center gap-2 rounded-full text-[14px] leading-none whitespace-nowrap transition-colors active:scale-95 ${
                  isSeedsActive
                    ? 'bg-primary-soft text-accent-ink font-semibold'
                    : 'text-ink-muted font-medium hover:text-ink hover:bg-surface-subtle'
                }`}
              >
                <span>Seeds</span>
                <span
                  className={`min-w-[20px] px-1.5 py-0.5 rounded-full font-mono text-[11px] font-medium tabular-nums leading-none text-center transition-colors ${
                    isSeedsActive
                      ? 'bg-surface text-accent-ink'
                      : 'bg-surface-subtle text-ink-muted'
                  }`}
                >
                  {seedCount}
                </span>
              </button>
            </Tooltip>
          </nav>
        </div>

        <div className="flex items-center gap-1 shrink-0">
          {actions.map((item) => (
            <Tooltip
              key={item.key}
              content={item.label}
              side="bottom"
              align={item.align}
              delayMs={150}
            >
              <button
                type="button"
                aria-label={item.label}
                aria-current={item.active ? 'page' : undefined}
                onClick={item.onClick}
                className={`h-10 w-10 inline-flex items-center justify-center rounded-[8px] transition-colors active:scale-95 ${
                  item.active
                    ? 'bg-primary-soft text-accent-ink'
                    : 'text-ink-muted hover:text-ink hover:bg-surface-subtle'
                }`}
              >
                {item.icon}
              </button>
            </Tooltip>
          ))}
        </div>
      </div>
    </header>
  );
};
