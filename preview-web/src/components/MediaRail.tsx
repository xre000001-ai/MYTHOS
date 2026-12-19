import { Play } from 'lucide-react';
import type { MediaItem } from '../types';

interface MediaRailProps {
  title: string;
  items: MediaItem[];
  variant: 'continue' | 'poster' | 'ranked';
  accentUnderline: boolean;
  showCwTitle: boolean;
  showCwBadge: boolean;
  onSelect: (item: MediaItem) => void;
  onPlay: (item: MediaItem) => void;
}

export function MediaRail({
  title,
  items,
  variant,
  accentUnderline,
  showCwTitle,
  showCwBadge,
  onSelect,
  onPlay,
}: MediaRailProps) {
  return (
    <section className="relative px-6 sm:px-12 lg:px-16">
      <div className="mb-4">
        <h2 className="text-lg font-bold tracking-[-0.02em] text-white sm:text-xl">{title}</h2>
        {accentUnderline && (
          <div
            className="mt-1.5 h-[2.5px] w-9 rounded-full"
            style={{ backgroundColor: 'var(--mythos-accent)' }}
          />
        )}
      </div>

      <div className="no-scrollbar -mx-2 flex gap-4 overflow-x-auto px-2 pb-2">
        {items.map((item, idx) =>
          variant === 'continue' ? (
            <button
              key={`${title}-${item.id}`}
              onClick={() => onPlay(item)}
              className="group w-[260px] shrink-0 text-left sm:w-[300px]"
            >
              <div className="relative aspect-video w-full overflow-hidden rounded-xl bg-zinc-900">
                <img
                  src={item.backdropUrl}
                  alt={item.title}
                  className="h-full w-full object-cover transition-transform duration-500 group-hover:scale-105"
                />
                <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/75 via-transparent to-transparent" />
                <div className="absolute inset-0 flex items-center justify-center opacity-0 transition-opacity duration-200 group-hover:opacity-100">
                  <div className="mythos-glass flex h-11 w-11 items-center justify-center rounded-full">
                    <Play className="h-4 w-4 fill-white text-white" />
                  </div>
                </div>
                {showCwBadge && (
                  <span className="mythos-glass absolute right-2.5 top-2.5 rounded-md px-2 py-0.5 text-[10px] font-semibold tracking-wider text-white">
                    {item.nextUpLabel ?? `${Math.round(item.resumeProgress * 100)}%`}
                  </span>
                )}
                {/* Hairline 2.5px progress indicator — zero box chrome */}
                <div className="absolute inset-x-0 bottom-0 h-[3px] bg-white/15">
                  <div
                    className="h-full transition-all"
                    style={{
                      width: `${Math.max(8, item.resumeProgress * 100)}%`,
                      backgroundColor: 'var(--mythos-accent)',
                    }}
                  />
                </div>
              </div>
              {showCwTitle && (
                <div className="mt-2.5 flex items-baseline justify-between gap-2">
                  <span className="truncate text-[13px] font-semibold text-zinc-100 group-hover:text-white">
                    {item.title}
                  </span>
                  <span className="shrink-0 text-[11px] text-zinc-500">{item.runtimeMin}m</span>
                </div>
              )}
            </button>
          ) : (
            <button
              key={`${title}-${item.id}`}
              onClick={() => onSelect(item)}
              className={`group relative shrink-0 text-left ${
                variant === 'ranked' ? 'flex items-end pl-9' : ''
              }`}
            >
              {variant === 'ranked' && (
                <span
                  className="pointer-events-none absolute -bottom-2 left-0 select-none text-[112px] font-black leading-none tracking-tighter text-[#060608]"
                  style={{ WebkitTextStroke: '1.8px rgba(255,255,255,0.34)' }}
                >
                  {idx + 1}
                </span>
              )}
              <div className="relative aspect-[2/3] w-[142px] overflow-hidden rounded-xl bg-zinc-900 sm:w-[164px]">
                <img
                  src={item.posterUrl}
                  alt={item.title}
                  className="h-full w-full object-cover transition-transform duration-500 group-hover:scale-105"
                />
                <div className="pointer-events-none absolute inset-x-0 bottom-0 h-24 bg-gradient-to-t from-black/85 to-transparent opacity-0 transition-opacity duration-300 group-hover:opacity-100" />
                <div className="pointer-events-none absolute bottom-2.5 left-2.5 right-2.5 opacity-0 transition-opacity duration-300 group-hover:opacity-100">
                  <p className="truncate text-xs font-bold text-white">{item.title}</p>
                  <p className="text-[10px] text-zinc-300">
                    {item.year} · ★ {item.rating.toFixed(1)}
                  </p>
                </div>
              </div>
            </button>
          )
        )}
      </div>
    </section>
  );
}
