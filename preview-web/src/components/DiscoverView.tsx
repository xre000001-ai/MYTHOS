import { Search } from 'lucide-react';
import { useMemo, useState } from 'react';
import { ALL_MEDIA } from '../data/catalog';
import type { MediaItem } from '../types';

interface DiscoverViewProps {
  onSelect: (item: MediaItem) => void;
}

const GENRES = ['All', 'Sci-Fi', 'Noir', 'Thriller', 'Drama', 'Documentary', 'Anime', 'Mystery'];

export function DiscoverView({ onSelect }: DiscoverViewProps) {
  const [query, setQuery] = useState('');
  const [genre, setGenre] = useState('All');

  const items = useMemo(
    () =>
      ALL_MEDIA.filter((m) => {
        const matchGenre = genre === 'All' || m.genres.includes(genre);
        const matchQ =
          !query.trim() ||
          m.title.toLowerCase().includes(query.toLowerCase()) ||
          m.genres.some((g) => g.toLowerCase().includes(query.toLowerCase()));
        return matchGenre && matchQ;
      }),
    [query, genre]
  );

  return (
    <div className="min-h-screen px-6 pb-32 pt-24 sm:px-12 lg:px-16">
      <h1 className="text-3xl font-black tracking-[-0.03em] text-white sm:text-4xl">Discover</h1>
      <p className="mt-1 text-sm text-zinc-500">Zero-box catalog search across local, Jellyfin, WebDAV, and addon sources.</p>

      <div className="mythos-glass mt-6 flex max-w-xl items-center gap-3 rounded-full px-5 py-3">
        <Search className="h-4 w-4 text-zinc-500" />
        <input
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Search titles or genres..."
          className="w-full bg-transparent text-sm text-white placeholder-zinc-500 outline-none"
        />
      </div>

      <div className="no-scrollbar mt-5 flex gap-2 overflow-x-auto pb-1">
        {GENRES.map((g) => (
          <button
            key={g}
            onClick={() => setGenre(g)}
            className={`shrink-0 rounded-full px-4 py-1.5 text-xs font-semibold transition ${
              genre === g ? 'text-white' : 'bg-white/[0.06] text-zinc-400 hover:text-white'
            }`}
            style={genre === g ? { backgroundColor: 'var(--mythos-accent)' } : undefined}
          >
            {g}
          </button>
        ))}
      </div>

      <div className="mt-9 grid grid-cols-2 gap-x-4 gap-y-7 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6">
        {items.map((item) => (
          <button
            key={item.id}
            onClick={() => onSelect(item)}
            className="group text-left"
          >
            <div className="relative aspect-[2/3] w-full overflow-hidden rounded-xl bg-zinc-900">
              <img
                src={item.posterUrl}
                alt={item.title}
                className="h-full w-full object-cover transition-transform duration-500 group-hover:scale-105"
              />
              <div className="pointer-events-none absolute inset-x-0 bottom-0 h-16 bg-gradient-to-t from-black/80 to-transparent" />
              <span className="absolute bottom-2 right-2 text-[10px] font-bold text-amber-400">
                ★ {item.rating.toFixed(1)}
              </span>
            </div>
            <p className="mt-2 truncate text-[13px] font-semibold text-zinc-100 group-hover:text-white">
              {item.title}
            </p>
            <p className="text-[11px] text-zinc-500">
              {item.year} · {item.kind}
            </p>
          </button>
        ))}
      </div>
    </div>
  );
}
