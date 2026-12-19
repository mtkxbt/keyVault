import React from 'react';
import {Moon, Sun} from 'lucide-react';
import type {ResolvedTheme} from '../hooks/useTheme';

interface ThemeToggleButtonProps {
  resolvedTheme: ResolvedTheme;
  onToggle: () => void;
  floating?: boolean;
  className?: string;
}

export const ThemeToggleButton: React.FC<ThemeToggleButtonProps> = ({
  resolvedTheme,
  onToggle,
  floating = false,
  className = '',
}) => {
  const isDark = resolvedTheme === 'dark';

  return (
    <button
      type="button"
      onClick={onToggle}
      aria-label={isDark ? 'Switch to light mode' : 'Switch to dark mode'}
      title={isDark ? 'Switch to light mode' : 'Switch to dark mode'}
      className={`h-10 w-10 inline-flex items-center justify-center rounded-lg transition-colors shrink-0 active:scale-95 ${
        floating
          ? 'border border-border-hairline bg-surface text-ink-muted hover:text-ink hover:bg-surface-subtle shadow-sm'
          : 'text-ink-muted hover:text-ink hover:bg-surface-subtle'
      } ${className}`}
    >
      {isDark ? (
        <Sun className="w-[18px] h-[18px]" />
      ) : (
        <Moon className="w-[18px] h-[18px]" />
      )}
    </button>
  );
};
