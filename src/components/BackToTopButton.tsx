import React, {useEffect, useState} from 'react';
import {ArrowUp} from 'lucide-react';

export const BackToTopButton: React.FC = () => {
  const [visible, setVisible] = useState(false);

  useEffect(() => {
    const onScroll = () => {
      setVisible(window.scrollY > 240);
    };
    onScroll();
    window.addEventListener('scroll', onScroll, {passive: true});
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  if (!visible) return null;

  return (
    <button
      type="button"
      onClick={() => window.scrollTo({top: 0, behavior: 'smooth'})}
      aria-label="Back to top"
      title="Back to top"
      className="fixed bottom-5 right-5 z-40 h-11 w-11 inline-flex items-center justify-center rounded-full border border-border-hairline bg-surface text-ink shadow-sm hover:border-focus-ring hover:text-accent-ink transition-all active:scale-95"
    >
      <ArrowUp className="w-5 h-5" />
    </button>
  );
};
