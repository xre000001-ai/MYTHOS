import {
  Bookmark,
  Check,
  Download,
  ExternalLink,
  Pin,
  Play,
  RotateCcw,
  Search,
  Sparkles,
  Star,
  X,
} from 'lucide-react';
import { useMemo, useState } from 'react';
import { DEMO_STREAMS } from '../data/catalog';
import { filterAndRankStreams } from '../engine/ranker';
import type { DeviceCaps, MediaItem, StreamSortMode } from '../types';

interface DetailsOverlayProps {
  item: MediaItem;
  isSaved: boolean;
  onToggleSave: () => void;
  onClose: () => void;
  onPlay: (streamLabel?: string) => void;
}

export function DetailsOverlay({ item, isSaved, onToggleSave, onClose, onPlay }: DetailsOverlayProps) {
  const [userRating, setUserRating] = useState(0);
  const [downloaded, setDownloaded] = useState(false);
  const [toast, setToast] = useState<string | null>(null);
  const [epSort, setEpSort] = useState<'asc' | 'desc' | 'rating' | 'unwatched'>('asc');
  const [epQuery, setEpQuery] = useState('');

  // Live Smart Stream Ranker Simulator state
  const [streamQuery, setStreamQuery] = useState('');
  const [sortMode, setSortMode] = useState<StreamSortMode>('best');
  const [hideLowQuality, setHideLowQuality] = useState(true);
  const [instantOnly, setInstantOnly] = useState(false);
  const [pinnedIds, setPinnedIds] = useState<Set<string>>(new Set());
  const [expandedStream, setExpandedStream] = useState<string | null>(null);
  const [caps, setCaps] = useState<DeviceCaps>({
    totalRamMb: 8192,
    supportsHevc: true,
    supportsAv1: true,
    supportedHdr: ['DV', 'HDR10+', 'HDR10'],
    network: 'wifi',
    saveDataOnCellular: true,
    preferredAudio: 'en',
  });

  const ranked = useMemo(
    () =>
      filterAndRankStreams(DEMO_STREAMS, caps, {
        query: streamQuery,
        hideLowQuality,
        instantOnly,
        pinnedProviderIds: pinnedIds,
        sortMode,
      }),
    [caps, streamQuery, hideLowQuality, instantOnly, pinnedIds, sortMode]
  );

  const episodes = useMemo(() => {
    const list = [...(item.episodes ?? [])].filter(
      (e) =>
        !epQuery.trim() ||
        e.title.toLowerCase().includes(epQuery.toLowerCase()) ||
        String(e.number) === epQuery.trim()
    );
    switch (epSort) {
      case 'asc':
        return list.sort((a, b) => a.number - b.number);
      case 'desc':
        return list.sort((a, b) => b.number - a.number);
      case 'rating':
        return list.sort((a, b) => b.rating - a.rating);
      case 'unwatched':
        return list.sort((a, b) => Number(a.progress >= 0.9) - Number(b.progress >= 0.9));
    }
  }, [item.episodes, epQuery, epSort]);

  const showToast = (msg: string) => {
    setToast(msg);
    setTimeout(() => setToast(null), 2200);
  };

  const togglePin = (providerId: string) => {
    setPinnedIds((prev) => {
      const next = new Set(prev);
      if (next.has(providerId)) next.delete(providerId);
      else next.add(providerId);
      return next;
    });
  };

  return (
    <div className="fixed inset-0 z-50 overflow-y-auto bg-[#060608]/95 backdrop-blur-xl">
      {/* Full-bleed atmospheric top hero */}
      <div className="relative h-[44vh] min-h-[300px] w-full overflow-hidden">
        <img src={item.backdropUrl} alt={item.title} className="h-full w-full object-cover" />
        <div
          className="absolute inset-0"
          style={{
            background: `linear-gradient(to bottom, rgba(6,6,8,0.45) 0%, ${item.dominantHex}28 50%, #060608 100%)`,
          }}
        />
        <button
          onClick={onClose}
          className="mythos-glass fixed right-5 top-5 z-10 flex h-10 w-10 items-center justify-center rounded-full text-white transition hover:bg-white/20"
          aria-label="Close details"
        >
          <X className="h-5 w-5" />
        </button>

        <div className="absolute bottom-6 left-0 right-0 mx-auto max-w-5xl px-6 sm:px-10">
          <p className="text-[11px] font-semibold tracking-[0.2em] text-zinc-300 uppercase">
            {item.year} · {item.ageRating} · {item.runtimeMin}m · ★ {item.rating.toFixed(1)} · {item.hdrTags.join(' / ')}
          </p>
          <h2 className="mt-2 text-3xl font-black tracking-[-0.03em] text-white sm:text-5xl">{item.title}</h2>
        </div>
      </div>

      <div className="mx-auto max-w-5xl px-6 pb-24 sm:px-10">
        {toast && (
          <div className="mythos-glass mb-5 inline-flex items-center gap-2 rounded-full px-4 py-1.5 text-xs font-semibold text-white">
            <Sparkles className="h-3.5 w-3.5" style={{ color: 'var(--mythos-accent)' }} />
            {toast}
          </div>
        )}

        {/* Primary Play CTA + borderless icon action row */}
        <div className="flex flex-wrap items-center gap-3">
          <button
            onClick={() => onPlay(ranked[0]?.candidate.title)}
            className="flex flex-1 items-center justify-center gap-2 rounded-full bg-white px-8 py-3.5 text-sm font-bold text-[#060608] transition hover:bg-zinc-200 sm:flex-none"
          >
            <Play className="h-4 w-4 fill-current" />
            {item.resumeProgress > 0 ? 'Resume Best Match' : 'Play Best Match'}
          </button>

          <button
            onClick={onToggleSave}
            className="flex flex-col items-center gap-1 px-4 py-1 text-zinc-200 transition hover:text-white"
          >
            {isSaved ? <Check className="h-5 w-5" style={{ color: 'var(--mythos-accent)' }} /> : <Bookmark className="h-5 w-5" />}
            <span className="text-[10px] tracking-wider uppercase">{isSaved ? 'Saved' : 'Library'}</span>
          </button>

          <button
            onClick={() => {
              setDownloaded(true);
              showToast('Queued in offline downloads');
            }}
            className="flex flex-col items-center gap-1 px-4 py-1 text-zinc-200 transition hover:text-white"
          >
            {downloaded ? <Check className="h-5 w-5 text-emerald-400" /> : <Download className="h-5 w-5" />}
            <span className="text-[10px] tracking-wider uppercase">{downloaded ? 'Queued' : 'Download'}</span>
          </button>

          <button
            onClick={() => onPlay('Start from Beginning')}
            className="flex flex-col items-center gap-1 px-4 py-1 text-zinc-200 transition hover:text-white"
          >
            <RotateCcw className="h-5 w-5" />
            <span className="text-[10px] tracking-wider uppercase">Restart</span>
          </button>

          <button
            onClick={() => showToast('External Android player chooser (ACTION_VIEW)')}
            className="flex flex-col items-center gap-1 px-4 py-1 text-zinc-200 transition hover:text-white"
          >
            <ExternalLink className="h-5 w-5" />
            <span className="text-[10px] tracking-wider uppercase">External</span>
          </button>
        </div>

        <p className="mt-6 max-w-2xl text-[15px] leading-relaxed text-zinc-300">{item.overview}</p>

        {/* 1-10 Star rating strip */}
        <div className="mt-6 flex flex-wrap items-center gap-3">
          <span className="text-[11px] font-semibold tracking-[0.18em] text-zinc-500 uppercase">Your Rating</span>
          <div className="flex items-center gap-1">
            {Array.from({ length: 10 }, (_, i) => i + 1).map((n) => (
              <button
                key={n}
                onClick={() => {
                  setUserRating(n);
                  showToast(`Rated ${n}/10 (queued for tracker sync)`);
                }}
                aria-label={`Rate ${n}`}
                className="transition hover:scale-110"
              >
                <Star
                  className={`h-4 w-4 ${
                    n <= userRating ? 'fill-amber-400 text-amber-400' : 'text-zinc-700'
                  }`}
                />
              </button>
            ))}
          </div>
          {userRating > 0 && <span className="text-xs font-bold text-amber-400">{userRating}/10</span>}
        </div>

        {/* LIVE Smart Stream Ranker Simulator (port of SmartStreamRanker.kt) */}
        <div className="mt-12 border-t border-white/[0.06] pt-8">
          <div className="flex flex-wrap items-end justify-between gap-4">
            <div>
              <p className="text-[10px] font-bold tracking-[0.22em] uppercase" style={{ color: 'var(--mythos-accent)' }}>
                Live Kotlin Engine Simulator
              </p>
              <h3 className="mt-1 text-xl font-bold text-white">Smart Stream Ranker</h3>
            </div>
            <div className="flex flex-wrap gap-2 text-xs">
              {(['best', 'quality', 'smallest', 'largest'] as StreamSortMode[]).map((m) => (
                <button
                  key={m}
                  onClick={() => setSortMode(m)}
                  className={`rounded-full px-3 py-1 font-medium transition ${
                    sortMode === m ? 'text-white' : 'bg-white/[0.06] text-zinc-400 hover:text-white'
                  }`}
                  style={sortMode === m ? { backgroundColor: 'var(--mythos-accent)' } : undefined}
                >
                  {m === 'best' ? 'Best Match' : m === 'quality' ? 'Quality' : m === 'smallest' ? 'Smallest' : 'Largest'}
                </button>
              ))}
            </div>
          </div>

          {/* Device Capability Toggles — frameless translucent pills */}
          <div className="mt-5 flex flex-wrap gap-2 text-[11px]">
            <button
              onClick={() => setCaps((c) => ({ ...c, totalRamMb: c.totalRamMb === 8192 ? 3500 : 8192 }))}
              className="mythos-glass rounded-full px-3.5 py-1.5 text-zinc-200 hover:bg-white/15"
            >
              RAM: <strong className="text-white">{caps.totalRamMb < 4096 ? '3.5 GB' : '8 GB'}</strong>
            </button>
            <button
              onClick={() => setCaps((c) => ({ ...c, network: c.network === 'wifi' ? 'cellular' : 'wifi' }))}
              className={`rounded-full px-3.5 py-1.5 transition ${
                caps.network === 'cellular' ? 'bg-amber-500/20 text-amber-300' : 'mythos-glass text-zinc-200'
              }`}
            >
              Network: <strong>{caps.network === 'wifi' ? 'Wi-Fi' : 'Cellular (Data Saver)'}</strong>
            </button>
            <button
              onClick={() => setCaps((c) => ({ ...c, supportsAv1: !c.supportsAv1 }))}
              className="mythos-glass rounded-full px-3.5 py-1.5 text-zinc-200 hover:bg-white/15"
            >
              HW AV1: <strong className={caps.supportsAv1 ? 'text-emerald-400' : 'text-zinc-500'}>{caps.supportsAv1 ? 'Yes' : 'No'}</strong>
            </button>
            <button
              onClick={() =>
                setCaps((c) => ({
                  ...c,
                  supportedHdr: c.supportedHdr.includes('DV') ? ['HDR10'] : ['DV', 'HDR10+', 'HDR10'],
                }))
              }
              className="mythos-glass rounded-full px-3.5 py-1.5 text-zinc-200 hover:bg-white/15"
            >
              Panel: <strong>{caps.supportedHdr.includes('DV') ? 'Dolby Vision' : 'HDR10 only'}</strong>
            </button>
            <button
              onClick={() =>
                setCaps((c) => ({
                  ...c,
                  preferredAudio: c.preferredAudio === 'en' ? 'bn' : c.preferredAudio === 'bn' ? 'ja' : 'en',
                }))
              }
              className="mythos-glass rounded-full px-3.5 py-1.5 text-zinc-200 hover:bg-white/15"
            >
              Audio: <strong>{caps.preferredAudio.toUpperCase()}</strong>
            </button>
            <button
              onClick={() => setHideLowQuality((v) => !v)}
              className="mythos-glass rounded-full px-3.5 py-1.5 text-zinc-200 hover:bg-white/15"
            >
              Hide CAM: <strong>{hideLowQuality ? 'On' : 'Off'}</strong>
            </button>
            <button
              onClick={() => setInstantOnly((v) => !v)}
              className="mythos-glass rounded-full px-3.5 py-1.5 text-zinc-200 hover:bg-white/15"
            >
              Instant Only: <strong>{instantOnly ? 'On' : 'Off'}</strong>
            </button>
          </div>

          <div className="mt-4 flex items-center gap-2 rounded-full bg-white/[0.05] px-4 py-2.5">
            <Search className="h-4 w-4 text-zinc-500" />
            <input
              value={streamQuery}
              onChange={(e) => setStreamQuery(e.target.value)}
              placeholder='Filter tokens (e.g. "4k bn", "hls multi", "local")'
              className="w-full bg-transparent text-sm text-white placeholder-zinc-500 outline-none"
            />
          </div>

          <div className="mt-4 divide-y divide-white/[0.05]">
            {ranked.map(({ candidate: s, totalScore, isPinned, factors }, idx) => (
              <div key={s.id} className="py-4">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <button
                    onClick={() => onPlay(s.title)}
                    className="flex-1 text-left transition hover:opacity-90"
                  >
                    <div className="flex flex-wrap items-center gap-2">
                      {idx === 0 && (
                        <span
                          className="rounded-full px-2 py-0.5 text-[10px] font-bold tracking-wider text-white uppercase"
                          style={{ backgroundColor: 'var(--mythos-accent)' }}
                        >
                          Best Match
                        </span>
                      )}
                      {s.lastUsed && (
                        <span className="rounded-full bg-white/10 px-2 py-0.5 text-[10px] font-medium text-zinc-200">
                          Last Used
                        </span>
                      )}
                      {isPinned && (
                        <span className="rounded-full bg-amber-500/20 px-2 py-0.5 text-[10px] font-semibold text-amber-300">
                          Pinned
                        </span>
                      )}
                      <span className="text-sm font-semibold text-white">{s.title}</span>
                    </div>
                    <p className="mt-1 text-xs text-zinc-400">
                      {s.providerName} · {s.resolution} · {s.hdr} · {s.codec} · {s.sizeGb.toFixed(1)} GB ·{' '}
                      {s.audioLanguages.join('/').toUpperCase()}
                    </p>
                  </button>

                  <div className="flex items-center gap-3">
                    <button
                      onClick={() => setExpandedStream(expandedStream === s.id ? null : s.id)}
                      className="text-right"
                      title="Inspect score breakdown"
                    >
                      <span className="block text-sm font-bold text-white">{totalScore}</span>
                      <span className="block text-[10px] text-zinc-500 uppercase">Score</span>
                    </button>
                    <button
                      onClick={() => togglePin(s.providerId)}
                      className={`flex h-8 w-8 items-center justify-center rounded-full transition ${
                        isPinned ? 'bg-amber-500/20 text-amber-300' : 'text-zinc-500 hover:text-white'
                      }`}
                      title="Pin provider to top"
                    >
                      <Pin className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>

                {expandedStream === s.id && (
                  <div className="mt-3 flex flex-wrap gap-x-5 gap-y-1.5 text-[11px] text-zinc-400">
                    {factors.map((f) => (
                      <span key={f.label}>
                        <strong className={f.delta >= 0 ? 'text-emerald-400' : 'text-rose-400'}>
                          {f.delta >= 0 ? `+${f.delta}` : f.delta}
                        </strong>{' '}
                        {f.label}: {f.reason}
                      </span>
                    ))}
                  </div>
                )}
              </div>
            ))}
          </div>
        </div>

        {/* Episode Navigator (Series) */}
        {item.episodes && item.episodes.length > 0 && (
          <div className="mt-12 border-t border-white/[0.06] pt-8">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <h3 className="text-xl font-bold text-white">Episodes</h3>
              <div className="flex items-center gap-2 text-xs">
                <input
                  value={epQuery}
                  onChange={(e) => setEpQuery(e.target.value)}
                  placeholder="Jump / filter ep..."
                  className="w-36 rounded-full bg-white/[0.06] px-3 py-1.5 text-xs text-white placeholder-zinc-500 outline-none"
                />
                {(['asc', 'desc', 'rating', 'unwatched'] as const).map((s) => (
                  <button
                    key={s}
                    onClick={() => setEpSort(s)}
                    className={`rounded-full px-3 py-1 text-[11px] capitalize ${
                      epSort === s ? 'bg-white text-black font-semibold' : 'text-zinc-400 hover:text-white'
                    }`}
                  >
                    {s}
                  </button>
                ))}
              </div>
            </div>

            <div className="mt-5 space-y-4">
              {episodes.map((ep) => (
                <button
                  key={ep.id}
                  onClick={() => onPlay(`E${ep.number} · ${ep.title}`)}
                  className="group flex w-full gap-4 text-left transition hover:opacity-95"
                >
                  <div className="relative aspect-video w-36 shrink-0 overflow-hidden rounded-lg bg-zinc-900 sm:w-44">
                    <img src={ep.stillUrl} alt={ep.title} className="h-full w-full object-cover" />
                    {ep.progress > 0 && (
                      <div className="absolute inset-x-0 bottom-0 h-[3px] bg-white/20">
                        <div
                          className="h-full"
                          style={{ width: `${ep.progress * 100}%`, backgroundColor: 'var(--mythos-accent)' }}
                        />
                      </div>
                    )}
                  </div>
                  <div className="flex-1 py-0.5">
                    <div className="flex items-baseline justify-between gap-2">
                      <span className="text-sm font-bold text-white group-hover:underline">
                        {ep.number}. {ep.title}
                      </span>
                      <span className="text-[11px] text-zinc-500">
                        {ep.runtimeMin}m · ★ {ep.rating.toFixed(1)}
                      </span>
                    </div>
                    <p className="mt-1 line-clamp-2 text-xs leading-relaxed text-zinc-400">{ep.overview}</p>
                    <p className="mt-1 text-[10px] text-zinc-600">Aired {ep.airDate}</p>
                  </div>
                </button>
              ))}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
