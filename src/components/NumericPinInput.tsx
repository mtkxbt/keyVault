import React, {useEffect, useRef, useState} from 'react';
import {Eye, EyeOff} from 'lucide-react';
import {PIN_MAX_LENGTH, sanitizeNumericPin} from '../crypto/vaultCrypto';
import {NO_SUGGESTIONS_INPUT_PROPS} from '../utils/noSuggestionsProps';

interface NumericPinInputProps {
  id?: string;
  value: string;
  onChange: (nextPin: string) => void;
  placeholder?: string;
  disabled?: boolean;
  autoFocus?: boolean;
  autoComplete?: string;
  showVisibilityToggle?: boolean;
  large?: boolean;
}

export const NumericPinInput: React.FC<NumericPinInputProps> = ({
  id,
  value,
  onChange,
  placeholder = 'Enter numeric PIN',
  disabled = false,
  autoFocus = false,
  autoComplete = 'off',
  showVisibilityToggle = false,
  large = false,
}) => {
  const [visible, setVisible] = useState(false);
  const inputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    if (autoFocus && !disabled) {
      inputRef.current?.focus({preventScroll: true});
    }
  }, [autoFocus, disabled]);

  return (
    <div className="relative">
      <input
        ref={inputRef}
        id={id}
        type={visible ? 'text' : 'password'}
        inputMode="numeric"
        pattern="[0-9]*"
        maxLength={PIN_MAX_LENGTH}
        value={value}
        onChange={(e) => onChange(sanitizeNumericPin(e.target.value))}
        disabled={disabled}
        placeholder={placeholder}
        autoFocus={autoFocus}
        {...NO_SUGGESTIONS_INPUT_PROPS}
        autoComplete={autoComplete}
        className={`w-full rounded-[11px] border border-border-hairline bg-surface pl-4 font-mono text-ink placeholder:font-sans placeholder:text-[14px] placeholder:tracking-normal placeholder:text-ink-muted/75 focus:outline-none focus:border-focus-ring disabled:opacity-50 transition-colors ${
          showVisibilityToggle ? 'pr-12' : 'pr-4'
        } ${
          large
            ? 'h-12 text-[17px] tracking-widest'
            : 'h-11 text-[14px] tracking-wider'
        }`}
      />
      {showVisibilityToggle && (
        <button
          type="button"
          onClick={() => setVisible((v) => !v)}
          className="absolute right-1 top-1/2 -translate-y-1/2 h-9 w-9 inline-flex items-center justify-center rounded-[8px] text-ink-muted hover:text-ink hover:bg-surface-subtle transition-colors active:scale-95"
          aria-label={visible ? 'Hide PIN' : 'Show PIN'}
        >
          {visible ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
        </button>
      )}
    </div>
  );
};
