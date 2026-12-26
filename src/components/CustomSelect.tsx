import React, {useEffect, useId, useRef, useState} from 'react';
import {Check, ChevronDown} from 'lucide-react';

export interface SelectOption<T extends string | number> {
  value: T;
  label: string;
  subtitle?: string;
}

interface CustomSelectProps<T extends string | number> {
  id?: string;
  value: T | null;
  options: Array<SelectOption<T>>;
  onChange: (nextValue: T) => void;
  placeholder?: string;
  disabled?: boolean;
  compact?: boolean;
  ariaLabel?: string;
  valuePrefix?: string;
}

export function CustomSelect<T extends string | number>({
  id,
  value,
  options,
  onChange,
  placeholder = 'Select option',
  disabled = false,
  compact = false,
  ariaLabel,
  valuePrefix,
}: CustomSelectProps<T>) {
  const [open, setOpen] = useState(false);
  const [focusedIndex, setFocusedIndex] = useState(() =>
    Math.max(
      0,
      options.findIndex((o) => o.value === value),
    ),
  );
  const containerRef = useRef<HTMLDivElement | null>(null);
  const listboxId = useId();

  const selectedOption = options.find((o) => o.value === value);

  useEffect(() => {
    if (!open) return;
    const handlePointerDown = (e: MouseEvent | TouchEvent) => {
      if (
        containerRef.current &&
        !containerRef.current.contains(e.target as Node)
      ) {
        setOpen(false);
      }
    };
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handlePointerDown);
    document.addEventListener('touchstart', handlePointerDown);
    window.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handlePointerDown);
      document.removeEventListener('touchstart', handlePointerDown);
      window.removeEventListener('keydown', handleKeyDown);
    };
  }, [open]);

  const handleTriggerKeyDown = (e: React.KeyboardEvent<HTMLButtonElement>) => {
    if (disabled) return;
    if (e.key === 'ArrowDown') {
      e.preventDefault();
      if (!open) {
        setOpen(true);
        setFocusedIndex(
          Math.max(
            0,
            options.findIndex((o) => o.value === value),
          ),
        );
      } else {
        setFocusedIndex((idx) => (idx + 1) % options.length);
      }
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      if (!open) {
        setOpen(true);
      } else {
        setFocusedIndex((idx) => (idx - 1 + options.length) % options.length);
      }
    } else if (e.key === 'Enter' || e.key === ' ') {
      if (open && options[focusedIndex]) {
        e.preventDefault();
        onChange(options[focusedIndex].value);
        setOpen(false);
      }
    }
  };

  return (
    <div ref={containerRef} className="relative">
      <button
        id={id}
        type="button"
        disabled={disabled}
        aria-haspopup="listbox"
        aria-expanded={open}
        aria-controls={listboxId}
        aria-label={ariaLabel}
        onClick={() => {
          if (!disabled) {
            setFocusedIndex(
              Math.max(
                0,
                options.findIndex((o) => o.value === value),
              ),
            );
            setOpen((prev) => !prev);
          }
        }}
        onKeyDown={handleTriggerKeyDown}
        className={`w-full ${
          compact ? 'h-10' : 'h-11'
        } flex items-center justify-between gap-2 rounded-input border bg-surface px-4 text-left text-[14px] transition-colors disabled:opacity-50 ${
          open
            ? 'border-focus-ring'
            : 'border-border-hairline hover:border-ink-muted/50'
        }`}
      >
        <span
          className={`truncate ${
            selectedOption ? 'text-ink' : 'text-ink-muted/75'
          }`}
        >
          {selectedOption
            ? `${valuePrefix ? `${valuePrefix}: ` : ''}${selectedOption.label}`
            : placeholder}
        </span>
        <ChevronDown
          className={`w-4 h-4 text-ink-muted shrink-0 transition-transform duration-150 ${
            open ? 'rotate-180' : ''
          }`}
        />
      </button>

      {open && (
        <ul
          id={listboxId}
          role="listbox"
          className="absolute left-0 right-0 z-40 mt-1.5 max-h-56 overflow-y-auto rounded-[14px] border border-border-hairline bg-surface p-1 shadow-sm"
        >
          {options.map((option, idx) => {
            const isSelected = option.value === value;
            const isHighlighted = idx === focusedIndex;
            return (
              <li key={String(option.value)} role="option" aria-selected={isSelected}>
                <button
                  type="button"
                  onMouseEnter={() => setFocusedIndex(idx)}
                  onClick={() => {
                    onChange(option.value);
                    setOpen(false);
                  }}
                  className={`w-full flex items-center justify-between gap-2 rounded-[8px] px-3 py-2.5 text-left text-[14px] transition-colors ${
                    isSelected
                      ? 'bg-primary-soft text-accent-ink font-semibold'
                      : isHighlighted
                        ? 'bg-surface-subtle text-ink'
                        : 'text-ink hover:bg-surface-subtle'
                  }`}
                >
                  <div className="min-w-0">
                    <div className="truncate">{option.label}</div>
                    {option.subtitle && (
                      <div className="font-mono text-[11px] tabular-nums text-ink-muted truncate">
                        {option.subtitle}
                      </div>
                    )}
                  </div>
                  {isSelected && (
                    <Check className="w-3.5 h-3.5 text-accent-ink shrink-0" />
                  )}
                </button>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
