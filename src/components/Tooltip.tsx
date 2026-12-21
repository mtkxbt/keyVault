import React, {useEffect, useId, useRef, useState} from 'react';

export interface TooltipProps {
  content: string;
  side?: 'top' | 'bottom';
  align?: 'start' | 'center' | 'end';
  delayMs?: number;
  disabled?: boolean;
  className?: string;
  children: React.ReactElement<React.HTMLAttributes<HTMLElement>>;
}

const POSITION_CLASSES: Record<'top' | 'bottom', string> = {
  bottom: 'top-full mt-2',
  top: 'bottom-full mb-2',
};

const ALIGN_CLASSES: Record<'start' | 'center' | 'end', string> = {
  start: 'left-0',
  center: 'left-1/2 -translate-x-1/2',
  end: 'right-0',
};

const ARROW_POS_CLASSES: Record<
  'top' | 'bottom',
  Record<'start' | 'center' | 'end', string>
> = {
  bottom: {
    start: '-top-[4px] left-3 border-l border-t',
    center: '-top-[4px] left-1/2 -translate-x-1/2 border-l border-t',
    end: '-top-[4px] right-3 border-l border-t',
  },
  top: {
    start: '-bottom-[4px] left-3 border-r border-b',
    center: '-bottom-[4px] left-1/2 -translate-x-1/2 border-r border-b',
    end: '-bottom-[4px] right-3 border-r border-b',
  },
};

export const Tooltip: React.FC<TooltipProps> = ({
  content,
  side = 'bottom',
  align = 'center',
  delayMs = 180,
  disabled = false,
  className = '',
  children,
}) => {
  const [open, setOpen] = useState(false);
  const timerRef = useRef<number | null>(null);
  const tooltipId = useId();

  const clearTimer = () => {
    if (timerRef.current !== null) {
      window.clearTimeout(timerRef.current);
      timerRef.current = null;
    }
  };

  const show = (immediate = false) => {
    if (disabled) return;
    clearTimer();
    if (immediate || delayMs <= 0) {
      setOpen(true);
      return;
    }
    timerRef.current = window.setTimeout(() => {
      setOpen(true);
      timerRef.current = null;
    }, delayMs);
  };

  const hide = () => {
    clearTimer();
    setOpen(false);
  };

  useEffect(() => {
    if (disabled && open) {
      hide();
    }
  }, [disabled, open]);

  useEffect(() => {
    if (!open) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        hide();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [open]);

  useEffect(() => clearTimer, []);

  const childProps = children.props;

  const enhancedChild = React.cloneElement(children, {
    'aria-describedby': open ? tooltipId : childProps['aria-describedby'],
    onPointerEnter: (event) => {
      if (event.pointerType !== 'touch') {
        show(false);
      }
      childProps.onPointerEnter?.(event);
    },
    onPointerLeave: (event) => {
      hide();
      childProps.onPointerLeave?.(event);
    },
    onFocus: (event) => {
      if (event.currentTarget.matches(':focus-visible')) {
        show(true);
      }
      childProps.onFocus?.(event);
    },
    onBlur: (event) => {
      hide();
      childProps.onBlur?.(event);
    },
    onClick: (event) => {
      hide();
      childProps.onClick?.(event);
    },
  });

  return (
    <span className={`relative inline-flex items-center ${className}`}>
      {enhancedChild}
      {open && !disabled && (
        <span
          id={tooltipId}
          role="tooltip"
          className={`pointer-events-none absolute z-50 ${POSITION_CLASSES[side]} ${ALIGN_CLASSES[align]} animate-tooltip-in`}
        >
          <span className="relative inline-flex items-center rounded-[8px] border border-transparent bg-ink px-2.5 py-1.5 text-[12px] font-medium leading-none tracking-[-0.006em] text-white shadow-[0_6px_18px_rgba(4,17,29,0.18)] whitespace-nowrap dark:border-border-hairline dark:bg-surface-subtle dark:text-ink dark:shadow-[0_8px_22px_rgba(0,0,0,0.45)]">
            <span
              aria-hidden="true"
              className={`absolute h-[7px] w-[7px] rotate-45 border-transparent bg-ink dark:border-border-hairline dark:bg-surface-subtle ${ARROW_POS_CLASSES[side][align]}`}
            />
            <span className="relative">{content}</span>
          </span>
        </span>
      )}
    </span>
  );
};
