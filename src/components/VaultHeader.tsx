import React from 'react';
import {Lock, Moon, Settings, Sun} from 'lucide-react';
import type {ResolvedTheme} from '../hooks/useTheme';
import type {VaultTab} from '../types/vault';
import {Tooltip} from './Tooltip';

interface VaultHeaderProps {
  activeTab: VaultTab;
  resolvedTheme: ResolvedTheme;
  onSelectTab: (tab: Exclude<VaultTab, 'create'>) => void;
  onToggleTheme: () => void;
  onLock: () => void;
}

export const VaultHeader: React.FC<VaultHeaderProps> = ({
  activeTab,
  resolvedTheme,
  onSelectTab,
  onToggleTheme,
  onLock,
}) => {
  const isDark = resolvedTheme === 'dark';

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
        <button
          type="button"
          onClick={() => onSelectTab('vault')}
          className="h-10 inline-flex items-center text-left whitespace-nowrap shrink-0"
        >
          <span className="font-logo text-[19px] font-semibold tracking-[-0.02em] text-ink leading-none">
            keyVault
          </span>
        </button>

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
