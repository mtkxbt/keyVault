import React from 'react';
import {Search, X} from 'lucide-react';
import {NO_SUGGESTIONS_INPUT_PROPS} from '../utils/noSuggestionsProps';

interface SearchAddBarProps {
  value: string;
  onChange: (next: string) => void;
  placeholder?: string;
}

export const SearchAddBar: React.FC<SearchAddBarProps> = ({
  value,
  onChange,
  placeholder = 'Search vault...',
}) => {
  return (
    <div className="flex items-center justify-end w-full sm:w-auto">
      <div className="relative w-full sm:w-80 md:w-96 max-w-md">
        <Search className="w-4 h-4 text-ink-muted absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
        <input
          type="text"
          value={value}
          onChange={(e) => onChange(e.target.value)}
          placeholder={placeholder}
          aria-label={placeholder}
          {...NO_SUGGESTIONS_INPUT_PROPS}
          className={`w-full h-11 rounded-full border border-border-hairline bg-surface pl-10 ${
            value ? 'pr-11' : 'pr-4'
          } text-[15px] tracking-[-0.014em] text-ink placeholder:text-ink-muted/70 focus:outline-none focus:border-focus-ring transition-colors`}
        />
        {value && (
          <button
            type="button"
            onClick={() => onChange('')}
            aria-label="Clear search"
            className="h-8 w-8 absolute right-1.5 top-1/2 -translate-y-1/2 inline-flex items-center justify-center rounded-full text-ink-muted hover:text-ink hover:bg-surface-subtle transition-colors"
          >
            <X className="w-4 h-4" />
          </button>
        )}
      </div>
    </div>
  );
};
