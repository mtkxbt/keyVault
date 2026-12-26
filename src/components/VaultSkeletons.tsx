import React from 'react';

export const PageStartupSkeleton: React.FC = () => {
  return (
    <div className="min-h-screen bg-canvas text-ink flex flex-col">
      <header className="sticky top-0 z-30 h-16 border-b border-border-hairline bg-surface">
        <div className="max-w-[1440px] mx-auto h-full px-4 sm:px-6 lg:px-8 flex items-center justify-between gap-4">
          <div className="flex items-center gap-6 sm:gap-8">
            <div className="h-5 w-24 rounded-md bg-surface-subtle animate-pulse" />
            <div className="h-5 w-16 rounded-md bg-surface-subtle animate-pulse" />
          </div>
          <div className="h-10 w-10 rounded-lg bg-surface-subtle animate-pulse" />
        </div>
      </header>

      <main className="flex-1 w-full max-w-[1440px] mx-auto px-4 sm:px-6 lg:px-8 pt-8 pb-10">
        <div className="flex items-center justify-end gap-3">
          <div className="h-11 flex-1 sm:flex-none sm:w-80 md:w-96 max-w-md rounded-full border border-border-hairline bg-surface animate-pulse" />
          <div className="h-11 w-11 rounded-full bg-surface-subtle animate-pulse shrink-0" />
        </div>

        <div className="mt-6 grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-6">
          {[0, 1, 2, 3].map((item) => (
            <div
              key={item}
              className="h-32 rounded-[18px] border border-border-hairline bg-surface p-[var(--kv-space-card)] flex flex-col justify-between"
            >
              <div className="h-4 w-24 rounded-md bg-surface-subtle animate-pulse" />
              <div className="space-y-1.5">
                <div className="h-3 w-28 rounded-md bg-surface-subtle animate-pulse" />
                <div className="h-3 w-24 rounded-md bg-surface-subtle animate-pulse" />
              </div>
            </div>
          ))}
        </div>
      </main>
    </div>
  );
};
