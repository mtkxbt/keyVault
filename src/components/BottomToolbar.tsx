import React from 'react';
import {Plus} from 'lucide-react';
import {Tooltip} from './Tooltip';

interface BottomToolbarProps {
  seedCount: number;
  isSeedsActive: boolean;
  onSelectSeeds: () => void;
  onAddSeed: () => void;
  addLabel?: string;
}

export const BottomToolbar: React.FC<BottomToolbarProps> = ({
  seedCount,
  isSeedsActive,
  onSelectSeeds,
  onAddSeed,
  addLabel = 'Add Seed',
}) => {
  return (
    <div className="fixed bottom-[max(1.25rem,env(safe-area-inset-bottom))] left-1/2 -translate-x-1/2 z-30 flex items-center gap-2.5">
      <nav aria-label="Primary navigation" className="inline-flex items-center">
        <Tooltip content="View seeds" side="top" align="center">
          <button
            type="button"
            onClick={onSelectSeeds}
            aria-current={isSeedsActive ? 'page' : undefined}
            className={`liquid-glass h-11 px-5 inline-flex items-center gap-2 rounded-full text-[14px] leading-none whitespace-nowrap active:scale-95 ${
              isSeedsActive
                ? 'text-accent-ink font-semibold'
                : 'text-ink-muted font-medium hover:text-ink'
            }`}
          >
            <span className="relative z-10">Seeds</span>
            <span
              className={`relative z-10 min-w-[20px] px-1.5 py-0.5 rounded-full font-mono text-[11px] font-medium tabular-nums leading-none text-center transition-colors ${
                isSeedsActive
                  ? 'bg-primary-soft text-accent-ink shadow-[inset_0_1px_0_rgba(255,255,255,0.65)] dark:bg-primary/20 dark:text-accent-ink dark:shadow-[inset_0_1px_0_rgba(255,255,255,0.14)]'
                  : 'bg-surface-subtle/75 text-ink-muted'
              }`}
            >
              {seedCount}
            </span>
          </button>
        </Tooltip>
      </nav>

      <Tooltip content={addLabel} side="top" align="center">
        <button
          type="button"
          onClick={onAddSeed}
          aria-label={addLabel}
          className="liquid-glass h-11 w-11 inline-flex items-center justify-center rounded-full text-accent-ink shrink-0 active:scale-95"
        >
          <Plus className="relative z-10 w-5 h-5 stroke-[2.25]" />
        </button>
      </Tooltip>
    </div>
  );
};
