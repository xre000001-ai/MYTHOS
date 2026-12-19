import { Bookmark, Compass, Home, Puzzle, Settings, Tv } from 'lucide-react';
import type { RouteTab } from '../types';

interface FloatingDockProps {
  active: RouteTab;
  showLiveTab: boolean;
  onSelect: (tab: RouteTab) => void;
}

export function FloatingDock({ active, showLiveTab, onSelect }: FloatingDockProps) {
  const items: { id: RouteTab; label: string; icon: typeof Home; dot?: boolean }[] = [
    { id: 'home', label: 'Home', icon: Home },
    { id: 'discover', label: 'Discover', icon: Compass },
    { id: 'addons', label: 'Addons', icon: Puzzle },
    ...(showLiveTab ? [{ id: 'livetv' as RouteTab, label: 'Live', icon: Tv, dot: true }] : []),
    { id: 'library', label: 'Library', icon: Bookmark },
    { id: 'settings', label: 'Settings', icon: Settings },
  ];

  return (
    <div className="fixed bottom-4 left-1/2 z-40 -translate-x-1/2 px-3">
      <nav
        aria-label="Mobile navigation"
        className="mythos-glass flex items-center gap-0.5 rounded-full px-2.5 py-2"
      >
        {items.map((item) => {
          const Icon = item.icon;
          const isSelected = active === item.id;
          return (
            <button
              key={item.id}
              onClick={() => onSelect(item.id)}
              className="group relative flex flex-col items-center gap-1 rounded-full px-3 py-1.5 transition active:scale-95"
              title={item.label}
            >
              <div className="relative">
                <Icon
                  className={`h-[18px] w-[18px] transition-colors ${
                    isSelected ? 'text-[#F5F3EE]' : 'text-zinc-500 group-hover:text-zinc-200'
                  }`}
                  strokeWidth={isSelected ? 2.1 : 1.7}
                />
                {item.dot && (
                  <span className="absolute -right-1 -top-0.5 h-1.5 w-1.5 rounded-full bg-rose-500" />
                )}
              </div>
              <span
                className="h-[2px] rounded-full transition-all duration-300"
                style={{
                  width: isSelected ? 12 : 0,
                  backgroundColor: 'var(--mythos-accent)',
                }}
              />
            </button>
          );
        })}
      </nav>
    </div>
  );
}
