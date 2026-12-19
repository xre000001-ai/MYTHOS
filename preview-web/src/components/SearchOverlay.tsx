import { Clock, Search, Sparkles, X } from 'lucide-react';
import { useEffect, useMemo, useRef, useState } from 'react';
import { ALL_MEDIA } from '../data/catalog';
import type { MediaItem } from '../types';

interface SearchOverlayProps {
  addonItems: MediaItem[];
  onSelect: (item: MediaItem) => void;
  onClose: () => void;
}

const QUICK_TAGS = ['Sci-Fi', 'Noir', 'Thriller', 'Documentary', 'Anime', '4K', 'Drama'];

export function SearchOverlay({ addonItems, onSelect, onClose }: SearchOverlayProps) {
  const [query, setQuery] = useState('');
  const inputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    inputRef.current?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  const pool = useMemo(() => {
    const seen = new Set<string>();
    return [...ALL_MEDIA, ...addonItems].filter((m) => {
      const k = m.title.toLowerCase();
      if (seen.has(k)) return false;
      seen.add(k);
      return true;
    });
  }, [addonItems]);

  const results = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return pool.slice(0, 8);
    return pool.filter(
      (m) =>
        m.title.toLowerCase().includes(q) ||
        m.genres.some((g) => g.toLowerCase().includes(q)) ||
        m.kind.toLowerCase().includes(q) ||
        (m.director ?? '').toLowerCase().includes(q) ||
        (m.hdrTags ?? []).some((h) => h.toLowerCase().includes(q))
    );
  }, [pool, query]);

  return (
    <div
      className="fixed inset-0 z-50 flex items-start justify-center bg-[#040508]/85 px-4 pt-20 backdrop-blur-2xl animate-fade-up"
      onClick={onClose}
    >
      <div
        className="w-full max-w-3xl overflow-hidden rounded-3xl bg-[#0D0F14]/95 shadow-[0_40px_120px_rgba(0,0,0,0.85)] ring-1 ring-white/[0.08]"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center gap-3.5 border-b border-white/[0.06] px-6 py-4">
          <Search className="h-5 w-5 shrink-0 text-zinc-400" />
          <input
            ref={inputRef}
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search movies, series, directors, genres, or 4K..."
            className="w-full bg-transparent text-base text-[#F5F3EE] placeholder-zinc-500 outline-none"
          />
          {query && (
            <button onClick={() => setQuery('')} className="text-xs text-zinc-400 hover:text-white">
              Clear
            </button>
          )}
          <button
            onClick={onClose}
            className="flex h-8 w-8 items-center justify-center rounded-full bg-white/[0.06] text-zinc-400 hover:text-white"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="no-scrollbar flex gap-2 overflow-x-auto border-b border-white/[0.05] px-6 py-3">
          {QUICK_TAGS.map((tag) => (
            <button
              key={tag}
              onClick={() => setQuery(tag)}
              className="shrink-0 rounded-full bg-white/[0.05] px-3.5 py-1 text-xs text-zinc-300 transition hover:bg-white/12 hover:text-white"
            >
              {tag}
            </button>
          ))}
        </div>

        <div className="max-h-[60vh] overflow-y-auto p-5">
          <p className="mb-3 flex items-center gap-1.5 px-1 text-[10px] font-semibold tracking-[0.22em] text-zinc-500 uppercase">
            {query ? <Sparkles className="h-3 w-3" /> : <Clock className="h-3 w-3" />}
            {query ? `${results.length} Result${results.length === 1 ? '' : 's'}` : 'Trending Now'}
          </p>

          {results.length === 0 ? (
            <p className="py-12 text-center text-sm text-zinc-500">No matches for “{query}”.</p>
          ) : (
            <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
              {results.map((item) => (
                <button
                  key={item.id}
                  onClick={() => {
                    onSelect(item);
                    onClose();
                  }}
                  className="group flex items-center gap-3.5 rounded-2xl p-2 text-left transition hover:bg-white/[0.06]"
                >
                  <img
                    src={item.posterUrl}
                    alt={item.title}
                    onError={(e) => {
                      (e.currentTarget as HTMLImageElement).src = './assets/poster_orbit.jpg';
                    }}
                    className="h-16 w-11 shrink-0 rounded-lg object-cover"
                  />
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-medium text-[#F5F3EE] group-hover:text-white">
                      {item.title}
                    </p>
                    <p className="mt-0.5 text-[11px] text-zinc-500">
                      {item.year} · {item.kind} · ★ {item.rating.toFixed(1)}
                    </p>
                    <p className="truncate text-[10px] text-zinc-600">{item.genres.join(' · ')}</p>
                  </div>
                </button>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
