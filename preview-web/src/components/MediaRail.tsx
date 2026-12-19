import { ChevronLeft, ChevronRight, Info, Play, X } from 'lucide-react';
import { useRef } from 'react';
import type { MediaItem } from '../types';

interface MediaRailProps {
  title: string;
  eyebrow?: string;
  items: MediaItem[];
  variant: 'continue' | 'poster' | 'ranked';
  showCwTitle: boolean;
  showCwBadge: boolean;
  onSelect: (item: MediaItem) => void;
  onPlay: (item: MediaItem) => void;
  onRemoveCw?: (id: string) => void;
}

export function MediaRail({
  title,
  eyebrow,
  items,
  variant,
  showCwTitle,
  showCwBadge,
  onSelect,
  onPlay,
  onRemoveCw,
}: MediaRailProps) {
  const scrollerRef = useRef<HTMLDivElement | null>(null);

  const scrollByDir = (dir: -1 | 1) => {
    scrollerRef.current?.scrollBy({ left: dir * 560, behavior: 'smooth' });
  };

  if (items.length === 0) return null;

  return (
    <section className="group/rail relative mx-auto max-w-[1440px] px-6 sm:px-12 lg:px-16">
      <div className="mb-4 flex items-end justify-between">
        <div>
          {eyebrow && (
            <p className="mb-1 text-[10px] font-semibold tracking-[0.22em] text-zinc-500 uppercase">
              {eyebrow}
            </p>
          )}
          <h2 className="text-[19px] font-semibold tracking-[-0.02em] text-[#F5F3EE] sm:text-[21px]">
            {title}
          </h2>
        </div>

        <div className="hidden items-center gap-1.5 opacity-0 transition-opacity duration-200 group-hover/rail:opacity-100 md:flex">
          <button
            onClick={() => scrollByDir(-1)}
            className="mythos-glass flex h-8 w-8 items-center justify-center rounded-full text-zinc-300 hover:text-white"
            aria-label="Scroll left"
          >
            <ChevronLeft className="h-4 w-4" />
          </button>
          <button
            onClick={() => scrollByDir(1)}
            className="mythos-glass flex h-8 w-8 items-center justify-center rounded-full text-zinc-300 hover:text-white"
            aria-label="Scroll right"
          >
            <ChevronRight className="h-4 w-4" />
          </button>
        </div>
      </div>

      <div ref={scrollerRef} className="no-scrollbar -mx-2 flex gap-4 overflow-x-auto px-2 pb-2">
        {items.map((item, idx) =>
          variant === 'continue' ? (
            <div key={`${title}-${item.id}`} className="group relative w-[276px] shrink-0 sm:w-[320px]">
              <button
                onClick={() => onSelect(item)}
                className="relative block aspect-video w-full overflow-hidden rounded-xl bg-zinc-950 transition-transform duration-300 group-hover:-translate-y-0.5"
              >
                <img
                  src={item.backdropUrl}
                  alt={item.title}
                  onError={(e) => {
                    (e.currentTarget as HTMLImageElement).src = './assets/hero_solstice.jpg';
                  }}
                  className="h-full w-full object-cover transition-transform duration-700 group-hover:scale-105"
                />
                <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/80 via-black/10 to-transparent" />
                <div className="pointer-events-none absolute inset-0 rounded-xl ring-1 ring-inset ring-white/[0.06] transition group-hover:ring-white/20" />

                {showCwBadge && (
                  <span className="mythos-glass absolute left-2.5 top-2.5 rounded-full px-2.5 py-0.5 text-[10px] font-medium text-[#F5F3EE]">
                    {item.nextUpLabel ?? `${Math.round(item.resumeProgress * 100)}%`}
                  </span>
                )}

                <div className="absolute inset-x-0 bottom-0 h-[3px] bg-white/15">
                  <div
                    className="h-full"
                    style={{
                      width: `${Math.max(8, item.resumeProgress * 100)}%`,
                      backgroundColor: 'var(--mythos-accent)',
                    }}
                  />
                </div>
              </button>

              {/* Quick hover actions */}
              <div className="absolute right-2.5 top-2.5 flex items-center gap-1 opacity-0 transition group-hover:opacity-100">
                <button
                  onClick={(e) => {
                    e.stopPropagation();
                    onPlay(item);
                  }}
                  className="mythos-glass flex h-7 w-7 items-center justify-center rounded-full text-white hover:bg-white hover:text-black"
                  title="Resume"
                >
                  <Play className="h-3 w-3 fill-current" />
                </button>
                <button
                  onClick={(e) => {
                    e.stopPropagation();
                    onSelect(item);
                  }}
                  className="mythos-glass flex h-7 w-7 items-center justify-center rounded-full text-white hover:bg-white/25"
                  title="Details"
                >
                  <Info className="h-3 w-3" />
                </button>
                {onRemoveCw && (
                  <button
                    onClick={(e) => {
                      e.stopPropagation();
                      onRemoveCw(item.id);
                    }}
                    className="mythos-glass flex h-7 w-7 items-center justify-center rounded-full text-zinc-300 hover:bg-rose-500/80 hover:text-white"
                    title="Remove from Continue Watching"
                  >
                    <X className="h-3 w-3" />
                  </button>
                )}
              </div>

              {showCwTitle && (
                <div className="mt-2.5 flex items-baseline justify-between gap-2 px-0.5">
                  <span className="truncate text-[13px] font-medium text-zinc-200">{item.title}</span>
                  <span className="shrink-0 text-[11px] text-zinc-500">
                    {item.kind === 'Series' ? item.nextUpLabel ?? 'Series' : `${item.runtimeMin}m`}
                  </span>
                </div>
              )}
            </div>
          ) : (
            <button
              key={`${title}-${item.id}`}
              onClick={() => onSelect(item)}
              className={`group relative shrink-0 text-left ${variant === 'ranked' ? 'flex items-end pl-10' : ''}`}
            >
              {variant === 'ranked' && (
                <span
                  className="pointer-events-none absolute -bottom-2 left-0 select-none font-serif text-[116px] italic leading-none tracking-tighter text-[#06070A]"
                  style={{ WebkitTextStroke: '1.2px rgba(245,243,238,0.28)' }}
                >
                  {idx + 1}
                </span>
              )}
              <div className="relative aspect-[2/3] w-[152px] overflow-hidden rounded-xl bg-zinc-950 transition-all duration-300 group-hover:-translate-y-1 sm:w-[180px]">
                <img
                  src={item.posterUrl}
                  alt={item.title}
                  onError={(e) => {
                    (e.currentTarget as HTMLImageElement).src = './assets/poster_orbit.jpg';
                  }}
                  className="h-full w-full object-cover transition-transform duration-700 group-hover:scale-105"
                />
                <div className="pointer-events-none absolute inset-0 rounded-xl ring-1 ring-inset ring-white/[0.05] transition group-hover:ring-white/25" />
                <div className="pointer-events-none absolute inset-x-0 bottom-0 h-28 bg-gradient-to-t from-black/90 via-black/40 to-transparent opacity-0 transition-opacity duration-300 group-hover:opacity-100" />
                <div className="pointer-events-none absolute bottom-3 left-3 right-3 opacity-0 transition-opacity duration-300 group-hover:opacity-100">
                  <p className="truncate text-xs font-semibold text-[#F5F3EE]">{item.title}</p>
                  <p className="mt-0.5 text-[10.5px] text-zinc-300">
                    {item.year} · ★ {item.rating.toFixed(1)}
                  </p>
                </div>
              </div>
              {variant !== 'ranked' && (
                <div className="mt-2 w-[152px] px-0.5 sm:w-[180px]">
                  <p className="truncate text-[12.5px] font-medium text-zinc-200 group-hover:text-white">
                    {item.title}
                  </p>
                  <p className="text-[10.5px] text-zinc-500">
                    {item.year} · ★ {item.rating.toFixed(1)}
                  </p>
                </div>
              )}
            </button>
          )
        )}
      </div>
    </section>
  );
}
