import { Bookmark, Compass, Home, Layers, Settings, Tv } from 'lucide-react';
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
    ...(showLiveTab ? [{ id: 'livetv' as RouteTab, label: 'Live', icon: Tv, dot: true }] : []),
    { id: 'library', label: 'Library', icon: Bookmark },
    { id: 'architecture', label: 'Repo', icon: Layers },
    { id: 'settings', label: 'Settings', icon: Settings },
  ];

  return (
    <div className="fixed bottom-5 left-1/2 z-40 -translate-x-1/2 px-3">
      <nav
        aria-label="Primary navigation"
        className="mythos-glass flex items-center gap-1 rounded-full px-3 py-2 shadow-[0_18px_48px_rgba(0,0,0,0.65)]"
      >
        {items.map((item) => {
          const Icon = item.icon;
          const isSelected = active === item.id;
          return (
            <button
              key={item.id}
              onClick={() => onSelect(item.id)}
              className="group relative flex flex-col items-center gap-1 rounded-full px-3.5 py-2 transition-transform active:scale-95"
              title={item.label}
            >
              <div className="relative">
                <Icon
                  className={`h-[19px] w-[19px] transition-colors ${
                    isSelected ? 'text-white' : 'text-zinc-500 group-hover:text-zinc-200'
                  }`}
                  strokeWidth={isSelected ? 2.2 : 1.75}
                />
                {item.dot && (
                  <span className="absolute -right-1 -top-0.5 h-1.5 w-1.5 rounded-full bg-red-500 shadow-[0_0_8px_#ef4444]" />
                )}
              </div>
              <span
                className="h-[2.5px] rounded-full transition-all duration-300"
                style={{
                  width: isSelected ? 14 : 0,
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
