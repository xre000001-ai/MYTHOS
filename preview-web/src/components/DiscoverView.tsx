import { ArrowUpDown, Search } from 'lucide-react';
import { useMemo, useState } from 'react';
import { ALL_MEDIA } from '../data/catalog';
import type { MediaItem } from '../types';

interface DiscoverViewProps {
  addonItems?: MediaItem[];
  onSelect: (item: MediaItem) => void;
}

const TYPES = ['All', 'Movie', 'Series', 'Anime', 'Documentary'] as const;
const GENRES = ['All', 'Sci-Fi', 'Noir', 'Thriller', 'Drama', 'Documentary', 'Mystery', 'History', 'Nature'];

export function DiscoverView({ addonItems = [], onSelect }: DiscoverViewProps) {
  const [query, setQuery] = useState('');
  const [kind, setKind] = useState<(typeof TYPES)[number]>('All');
  const [genre, setGenre] = useState('All');
  const [sort, setSort] = useState<'rating' | 'year' | 'title'>('rating');

  const items = useMemo(() => {
    const seen = new Set<string>();
    const combined = [...ALL_MEDIA, ...addonItems].filter((m) => {
      const k = m.title.toLowerCase();
      if (seen.has(k)) return false;
      seen.add(k);
      return true;
    });

    return combined
      .filter((m) => {
        const matchKind = kind === 'All' || m.kind === kind;
        const matchGenre = genre === 'All' || m.genres.includes(genre);
        const q = query.trim().toLowerCase();
        const matchQ =
          !q ||
          m.title.toLowerCase().includes(q) ||
          m.genres.some((g) => g.toLowerCase().includes(q)) ||
          (m.director ?? '').toLowerCase().includes(q);
        return matchKind && matchGenre && matchQ;
      })
      .sort((a, b) =>
        sort === 'rating' ? b.rating - a.rating : sort === 'year' ? b.year - a.year : a.title.localeCompare(b.title)
      );
  }, [addonItems, query, kind, genre, sort]);

  return (
    <div className="mx-auto min-h-screen max-w-[1440px] px-6 pb-28 pt-24 sm:px-12 lg:px-16">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-3xl font-semibold tracking-[-0.03em] text-[#F5F3EE] sm:text-4xl">Discover</h1>
          <p className="mt-1 text-sm text-zinc-500">{items.length} titles ready to explore</p>
        </div>

        <button
          onClick={() => setSort((s) => (s === 'rating' ? 'year' : s === 'year' ? 'title' : 'rating'))}
          className="mythos-glass inline-flex items-center gap-2 rounded-full px-4 py-2 text-xs font-medium text-zinc-200 hover:bg-white/15"
        >
          <ArrowUpDown className="h-3.5 w-3.5" />
          Sort: {sort === 'rating' ? 'Top Rated' : sort === 'year' ? 'Newest' : 'Title A–Z'}
        </button>
      </div>

      {/* Organized Search + Type + Genre Bar */}
      <div className="mt-6 flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
        <div className="mythos-glass flex w-full max-w-md items-center gap-3 rounded-full px-4 py-2.5">
          <Search className="h-4 w-4 text-zinc-500" />
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search titles, genres, directors..."
            className="w-full bg-transparent text-sm text-[#F5F3EE] placeholder-zinc-500 outline-none"
          />
        </div>

        <div className="no-scrollbar flex gap-1.5 overflow-x-auto pb-1">
          {TYPES.map((t) => (
            <button
              key={t}
              onClick={() => setKind(t)}
              className={`shrink-0 rounded-full px-4 py-1.5 text-xs font-medium transition ${
                kind === t ? 'bg-[#F5F3EE] font-semibold text-[#06070A]' : 'bg-white/[0.05] text-zinc-400 hover:text-white'
              }`}
            >
              {t === 'All' ? 'All Types' : t}
            </button>
          ))}
        </div>
      </div>

      <div className="no-scrollbar mt-3 flex gap-2 overflow-x-auto pb-1">
        {GENRES.map((g) => (
          <button
            key={g}
            onClick={() => setGenre(g)}
            className={`shrink-0 rounded-full px-3.5 py-1 text-[11.5px] font-medium transition ${
              genre === g ? 'font-semibold text-[#06070A]' : 'text-zinc-500 hover:text-zinc-200'
            }`}
            style={genre === g ? { backgroundColor: 'var(--mythos-accent)' } : undefined}
          >
            {g}
          </button>
        ))}
      </div>

      {/* Poster Grid — clicking ANY poster opens Details */}
      <div className="mt-8 grid grid-cols-2 gap-x-5 gap-y-8 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6">
        {items.map((item) => (
          <button key={item.id} onClick={() => onSelect(item)} className="group text-left">
            <div className="relative aspect-[2/3] w-full overflow-hidden rounded-xl bg-zinc-950 transition-transform duration-300 group-hover:-translate-y-1">
              <img
                src={item.posterUrl}
                alt={item.title}
                onError={(e) => {
                  (e.currentTarget as HTMLImageElement).src = './assets/poster_orbit.jpg';
                }}
                className="h-full w-full object-cover transition-transform duration-500 group-hover:scale-105"
              />
              <div className="pointer-events-none absolute inset-x-0 bottom-0 h-20 bg-gradient-to-t from-black/85 to-transparent" />
              <span className="absolute bottom-2.5 right-2.5 font-mono text-[10px] font-semibold text-[#F5F3EE]">
                ★ {item.rating.toFixed(1)}
              </span>
            </div>
            <p className="mt-2 truncate text-[13px] font-medium text-zinc-100 group-hover:text-white">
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
