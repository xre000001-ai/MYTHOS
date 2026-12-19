import { Play, Radio, Search } from 'lucide-react';
import { useMemo, useState } from 'react';
import { DEMO_EPG_MAP, HERO_ITEMS, SAMPLE_M3U } from '../data/catalog';
import { parseM3uPlaylist } from '../engine/m3uParser';
import type { MediaItem } from '../types';

interface LiveTvViewProps {
  onPlayChannel: (item: MediaItem, channelName: string) => void;
}

export function LiveTvView({ onPlayChannel }: LiveTvViewProps) {
  const [m3uText, setM3uText] = useState(SAMPLE_M3U);
  const [search, setSearch] = useState('');
  const [category, setCategory] = useState('All');
  const [showParser, setShowParser] = useState(false);

  const parsed = useMemo(() => parseM3uPlaylist(m3uText), [m3uText]);
  const categories = useMemo(
    () => ['All', ...Array.from(new Set(parsed.channels.map((c) => c.groupTitle)))],
    [parsed.channels]
  );

  const filtered = useMemo(
    () =>
      parsed.channels.filter((ch) => {
        const matchCat = category === 'All' || ch.groupTitle === category;
        const q = search.toLowerCase().trim();
        const matchQ = !q || ch.name.toLowerCase().includes(q) || ch.groupTitle.toLowerCase().includes(q);
        return matchCat && matchQ;
      }),
    [parsed.channels, category, search]
  );

  return (
    <div className="min-h-screen px-6 pb-32 pt-28 sm:px-14 lg:px-20">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-[10px] font-semibold tracking-[0.28em] uppercase" style={{ color: 'var(--mythos-accent)' }}>
            M3U / XMLTV Tuner
          </p>
          <div className="mt-1.5 flex items-center gap-2.5">
            <span className="h-2 w-2 rounded-full" style={{ backgroundColor: 'var(--mythos-accent)', boxShadow: '0 0 12px var(--mythos-accent)' }} />
            <h1 className="text-3xl font-semibold tracking-[-0.03em] text-[#F5F3EE] sm:text-4xl">Live & EPG</h1>
          </div>
          <p className="mt-1.5 text-sm text-zinc-500">
            Powered by the clean-room <code className="text-zinc-300">M3uParser</code> & XMLTV schedule engine. Bring your own playlists.
          </p>
        </div>

        <button
          onClick={() => setShowParser((v) => !v)}
          className="mythos-glass rounded-full px-5 py-2 text-xs font-semibold text-white hover:bg-white/15"
        >
          {showParser ? 'Hide M3U Editor' : 'Import / Test M3U8'}
        </button>
      </div>

      {showParser && (
        <div className="mt-6 max-w-3xl">
          <textarea
            value={m3uText}
            onChange={(e) => setM3uText(e.target.value)}
            rows={7}
            className="w-full rounded-2xl bg-white/[0.04] p-4 font-mono text-xs text-zinc-200 outline-none placeholder-zinc-600 focus:bg-white/[0.06]"
            placeholder="Paste #EXTM3U playlist..."
          />
          <div className="mt-2 flex flex-wrap gap-4 text-[11px] text-zinc-500">
            <span>Parsed <strong className="text-white">{parsed.channels.length}</strong> channels</span>
            <span>Auto-detected EPG: <strong className="text-zinc-300">{parsed.epgUrls.join(', ') || 'None'}</strong></span>
          </div>
        </div>
      )}

      <div className="mt-7 flex flex-wrap items-center gap-3">
        <div className="mythos-glass flex items-center gap-2.5 rounded-full px-4 py-2.5 sm:w-72">
          <Search className="h-4 w-4 text-zinc-500" />
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search channels or categories..."
            className="w-full bg-transparent text-xs text-white placeholder-zinc-500 outline-none"
          />
        </div>
        <div className="no-scrollbar flex gap-2 overflow-x-auto">
          {categories.map((cat) => (
            <button
              key={cat}
              onClick={() => setCategory(cat)}
              className={`shrink-0 rounded-full px-3.5 py-1.5 text-xs font-medium transition ${
                category === cat ? 'text-white' : 'bg-white/[0.06] text-zinc-400 hover:text-white'
              }`}
              style={category === cat ? { backgroundColor: 'var(--mythos-accent)' } : undefined}
            >
              {cat}
            </button>
          ))}
        </div>
      </div>

      {/* Zero-box EPG timeline rows */}
      <div className="mt-8 divide-y divide-white/[0.05]">
        {filtered.map((ch) => {
          const epg = (ch.tvgId && DEMO_EPG_MAP[ch.tvgId]) || {
            now: 'Live Program Stream',
            next: 'Upcoming Broadcast',
            progress: 0.45,
            time: 'LIVE',
          };
          return (
            <button
              key={ch.id}
              onClick={() => onPlayChannel(HERO_ITEMS[ch.number % HERO_ITEMS.length], `${ch.name} (LIVE)`)}
              className="group flex w-full flex-col gap-3 py-5 text-left transition hover:bg-white/[0.02] sm:flex-row sm:items-center sm:justify-between"
            >
              <div className="flex items-start gap-4">
                <span className="w-8 pt-0.5 font-mono text-sm font-bold text-zinc-600">
                  {String(ch.number).padStart(2, '0')}
                </span>
                <div>
                  <div className="flex flex-wrap items-center gap-2.5">
                    <Radio className="h-3.5 w-3.5 text-red-500" />
                    <span className="text-base font-bold text-white">{ch.name}</span>
                    <span
                      className="text-[10px] font-semibold tracking-widest uppercase"
                      style={{ color: 'var(--mythos-accent)' }}
                    >
                      {ch.groupTitle}
                    </span>
                  </div>
                  <p className="mt-1 text-sm text-zinc-300">
                    <span className="text-zinc-500">NOW · {epg.time} — </span>
                    {epg.now}
                  </p>
                  <p className="mt-0.5 text-xs text-zinc-500">NEXT · {epg.next}</p>
                </div>
              </div>

              <div className="flex items-center gap-4 pl-12 sm:w-56 sm:pl-0">
                <div className="h-[3px] flex-1 overflow-hidden rounded-full bg-white/15">
                  <div
                    className="h-full rounded-full"
                    style={{ width: `${epg.progress * 100}%`, backgroundColor: 'var(--mythos-accent)' }}
                  />
                </div>
                <span className="flex h-8 w-8 items-center justify-center rounded-full bg-white/5 text-white transition group-hover:bg-white group-hover:text-black">
                  <Play className="h-3.5 w-3.5 fill-current" />
                </span>
              </div>
            </button>
          );
        })}
      </div>
    </div>
  );
}
