import React from 'react';
import {WifiOff} from 'lucide-react';
import {useOnlineStatus} from '../hooks/useOnlineStatus';

export const OfflineIndicator: React.FC = () => {
  const isOnline = useOnlineStatus();

  if (isOnline) return null;

  return (
    <div
      role="status"
      aria-live="polite"
      className="fixed bottom-4 left-4 z-40 inline-flex items-center gap-2 rounded-[14px] border border-border-hairline bg-surface px-4 py-2.5 text-[13px] font-medium text-warning shadow-sm"
    >
      <WifiOff className="w-3.5 h-3.5 shrink-0" />
      <span className="leading-none">Offline</span>
    </div>
  );
};
