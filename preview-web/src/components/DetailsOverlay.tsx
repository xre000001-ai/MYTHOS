import {
  Check,
  ChevronDown,
  ChevronRight,
  Download,
  ExternalLink,
  Eye,
  Film,
  Layers,
  Pin,
  Play,
  Plus,
  Search,
  Share2,
  SlidersHorizontal,
  Star,
  X,
} from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import { ALL_MEDIA, DEMO_STREAMS } from '../data/catalog';
import { filterAndRankStreams } from '../engine/ranker';
import type {
  AddonExternalLink,
  DeviceCaps,
  MediaItem,
  StreamCandidate,
  StreamSortMode,
} from '../types';

interface DetailsOverlayProps {
  item: MediaItem;
  extraStreams?: StreamCandidate[];
  externalLinks?: AddonExternalLink[];
  isSaved: boolean;
  isWatched: boolean;
  isDownloaded: boolean;
  onToggleSave: () => void;
  onToggleWatched: () => void;
  onQueueDownload: (item: MediaItem) => void;
  onSelectRelated: (item: MediaItem) => void;
  onClose: () => void;
  onPlay: (streamLabel?: string) => void;
  onToast?: (msg: string) => void;
}

export function DetailsOverlay({
  item,
  extraStreams = [],
  externalLinks = [],
  isSaved,
  isWatched,
  isDownloaded,
  onToggleSave,
  onToggleWatched,
  onQueueDownload,
  onSelectRelated,
  onClose,
  onPlay,
  onToast,
}: DetailsOverlayProps) {
  const hasEpisodes = Boolean(item.episodes && item.episodes.length > 0);
  const [activeTab, setActiveTab] = useState<'episodes' | 'overview' | 'cast' | 'related'>(
    hasEpisodes ? 'episodes' : 'overview'
  );
  const [userRating, setUserRating] = useState(0);
  const [epSort, setEpSort] = useState<'asc' | 'desc' | 'rating'>('asc');
  const [watchedEps, setWatchedEps] = useState<Set<string>>(
    () => new Set((item.episodes ?? []).filter((e) => e.progress >= 1).map((e) => e.id))
  );

  // Clean slide-over Sources Drawer — NEVER dumped below the movie details!
  const [sourcesOpen, setSourcesOpen] = useState(false);
  const [sortMode, setSortMode] = useState<StreamSortMode>('best');
  const [streamQuery, setStreamQuery] = useState('');
  const [hideLowQuality, setHideLowQuality] = useState(true);
  const [pinnedIds, setPinnedIds] = useState<Set<string>>(new Set());
  const [expandedReasonId, setExpandedReasonId] = useState<string | null>(null);
  const [caps] = useState<DeviceCaps>({
    totalRamMb: 8192,
    supportsHevc: true,
    supportsAv1: true,
    supportedHdr: ['DV', 'HDR10+', 'HDR10'],
    network: 'wifi',
    saveDataOnCellular: true,
    preferredAudio: 'en',
  });

  useEffect(() => {
    setActiveTab(item.episodes?.length ? 'episodes' : 'overview');
    setWatchedEps(new Set((item.episodes ?? []).filter((e) => e.progress >= 1).map((e) => e.id)));
    setSourcesOpen(false);
  }, [item.id, item.episodes]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        if (sourcesOpen) setSourcesOpen(false);
        else onClose();
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose, sourcesOpen]);

  const sortedEpisodes = useMemo(() => {
    const list = [...(item.episodes ?? [])];
    if (epSort === 'desc') return list.sort((a, b) => b.number - a.number);
    if (epSort === 'rating') return list.sort((a, b) => b.rating - a.rating);
    return list.sort((a, b) => a.number - b.number);
  }, [item.episodes, epSort]);

  const related = useMemo(() => {
    const primaryGenre = item.genres[0];
    return ALL_MEDIA.filter((m) => m.id !== item.id)
      .sort((a, b) => {
        const aHit = a.genres.includes(primaryGenre) ? 1 : 0;
        const bHit = b.genres.includes(primaryGenre) ? 1 : 0;
        return bHit - aHit || b.rating - a.rating;
      })
      .slice(0, 6);
  }, [item]);

  const ranked = useMemo(
    () =>
      filterAndRankStreams([...extraStreams, ...DEMO_STREAMS], caps, {
        query: streamQuery,
        hideLowQuality,
        instantOnly: false,
        pinnedProviderIds: pinnedIds,
        sortMode,
      }),
    [extraStreams, caps, streamQuery, hideLowQuality, pinnedIds, sortMode]
  );

  const tabs: { id: 'episodes' | 'overview' | 'cast' | 'related'; label: string }[] = [
    ...(hasEpisodes ? [{ id: 'episodes' as const, label: `Episodes (${item.episodes?.length})` }] : []),
    { id: 'overview', label: 'Overview' },
    { id: 'cast', label: 'Cast & Crew' },
    { id: 'related', label: 'More Like This' },
  ];

  const runtimeLabel =
    item.kind === 'Series'
      ? `${item.episodes?.length ?? 1} Episodes · ${item.runtimeMin}m avg`
      : `${Math.floor(item.runtimeMin / 60)}h ${item.runtimeMin % 60}m`;

  return (
    <div className="fixed inset-0 z-40 overflow-y-auto bg-[#06070A] animate-fade-up">
      {/* Close Button */}
      <button
        onClick={onClose}
        aria-label="Close"
        className="mythos-glass fixed right-6 top-6 z-50 flex h-10 w-10 items-center justify-center rounded-full text-zinc-200 transition hover:bg-white/20 hover:text-white"
      >
        <X className="h-5 w-5" />
      </button>

      {/* Full-Bleed Cinema Hero */}
      <div className="relative h-[58vh] min-h-[420px] max-h-[620px] w-full overflow-hidden">
        <img
          src={item.backdropUrl}
          alt={item.title}
          onError={(e) => {
            (e.currentTarget as HTMLImageElement).src = './assets/hero_solstice.jpg';
          }}
          className="h-full w-full object-cover object-center"
        />
        <div className="absolute inset-0 bg-gradient-to-t from-[#06070A] via-[#06070A]/45 to-black/25" />
        <div className="absolute inset-0 bg-gradient-to-r from-[#06070A]/92 via-[#06070A]/35 to-transparent" />

        <div className="absolute bottom-0 left-0 right-0 mx-auto max-w-[1320px] px-6 pb-8 sm:px-12 lg:px-16">
          {/* Metadata strip */}
          <div className="mb-3 flex flex-wrap items-center gap-2 text-[11px] font-medium text-zinc-300">
            <span>{item.kind}</span>
            <span className="text-zinc-600">·</span>
            <span>{item.year}</span>
            <span className="text-zinc-600">·</span>
            <span>{runtimeLabel}</span>
            <span className="text-zinc-600">·</span>
            <span className="rounded bg-white/10 px-1.5 py-0.5 text-[10px] font-semibold text-zinc-200">
              {item.ageRating}
            </span>
            <span className="text-zinc-600">·</span>
            <span className="flex items-center gap-1 font-semibold" style={{ color: 'var(--mythos-accent)' }}>
              <Star className="h-3 w-3 fill-current" />
              {item.rating.toFixed(1)}
            </span>
            {item.hdrTags.slice(0, 2).map((h) => (
              <span
                key={h}
                className="rounded border border-white/15 bg-black/40 px-1.5 py-0.5 text-[9.5px] font-semibold tracking-wider text-zinc-200"
              >
                {h}
              </span>
            ))}
          </div>

          <h1 className="max-w-3xl text-4xl font-semibold tracking-[-0.03em] text-[#F5F3EE] sm:text-6xl">
            {item.title}
          </h1>

          {item.tagline && (
            <p className="mt-2.5 max-w-2xl font-serif text-base italic text-zinc-300 sm:text-lg">
              {item.tagline}
            </p>
          )}

          {/* Primary Action Row — clean, cinema-first (NO streams dumped underneath!) */}
          <div className="mt-6 flex flex-wrap items-center gap-3">
            <button
              onClick={() => onPlay(ranked[0]?.candidate.title)}
              className="inline-flex items-center gap-2.5 rounded-full bg-[#F5F3EE] px-7 py-3 text-sm font-semibold text-[#06070A] transition hover:scale-[1.02] hover:bg-white"
            >
              <Play className="h-4 w-4 fill-current" />
              {item.resumeProgress > 0 ? 'Resume' : 'Play'}
            </button>

            <button
              onClick={() => setSourcesOpen(true)}
              className="mythos-glass inline-flex items-center gap-2 rounded-full px-5 py-3 text-sm font-medium text-[#F5F3EE] transition hover:bg-white/15"
            >
              <Layers className="h-4 w-4" style={{ color: 'var(--mythos-accent)' }} />
              Sources
              <ChevronRight className="h-3.5 w-3.5 text-zinc-400" />
            </button>

            <button
              onClick={() => onPlay('Trailer Preview')}
              className="mythos-glass inline-flex items-center gap-2 rounded-full px-5 py-3 text-sm font-medium text-zinc-200 transition hover:bg-white/15 hover:text-white"
            >
              <Film className="h-4 w-4" />
              Trailer
            </button>

            <button
              onClick={onToggleSave}
              className="mythos-glass flex h-11 w-11 items-center justify-center rounded-full text-zinc-200 transition hover:bg-white/15 hover:text-white"
              title={isSaved ? 'Remove from Watchlist' : 'Add to Watchlist'}
            >
              {isSaved ? <Check className="h-4 w-4" style={{ color: 'var(--mythos-accent)' }} /> : <Plus className="h-4 w-4" />}
            </button>

            <button
              onClick={onToggleWatched}
              className="mythos-glass flex h-11 w-11 items-center justify-center rounded-full text-zinc-200 transition hover:bg-white/15 hover:text-white"
              title={isWatched ? 'Mark Unwatched' : 'Mark Watched'}
            >
              <Eye className="h-4 w-4" style={isWatched ? { color: 'var(--mythos-accent)' } : undefined} />
            </button>

            <button
              onClick={() => onQueueDownload(item)}
              className="mythos-glass flex h-11 w-11 items-center justify-center rounded-full text-zinc-200 transition hover:bg-white/15 hover:text-white"
              title={isDownloaded ? 'Downloaded Offline' : 'Download for Offline'}
            >
              {isDownloaded ? (
                <Check className="h-4 w-4 text-emerald-400" />
              ) : (
                <Download className="h-4 w-4" />
              )}
            </button>

            <button
              onClick={() => onToast?.(`Share link copied for “${item.title}”`)}
              className="mythos-glass flex h-11 w-11 items-center justify-center rounded-full text-zinc-200 transition hover:bg-white/15 hover:text-white"
              title="Share"
            >
              <Share2 className="h-4 w-4" />
            </button>
          </div>
        </div>
      </div>

      {/* Main Details Content */}
      <div className="mx-auto max-w-[1320px] px-6 pb-24 pt-6 sm:px-12 lg:px-16">
        {/* Clean Synopsis + Quick Meta Grid */}
        <div className="grid grid-cols-1 gap-8 border-b border-white/[0.06] pb-8 lg:grid-cols-3">
          <p className="text-[15px] leading-relaxed text-zinc-300 lg:col-span-2">{item.overview}</p>
          <div className="grid grid-cols-2 gap-x-6 gap-y-3 text-xs">
            <div>
              <p className="text-zinc-500">Genres</p>
              <p className="mt-0.5 font-medium text-zinc-200">{item.genres.join(', ')}</p>
            </div>
            <div>
              <p className="text-zinc-500">Director</p>
              <p className="mt-0.5 font-medium text-zinc-200">{item.director ?? '—'}</p>
            </div>
            <div>
              <p className="text-zinc-500">Studio</p>
              <p className="mt-0.5 font-medium text-zinc-200">{item.studio ?? item.sourceBadge ?? 'Independent'}</p>
            </div>
            <div>
              <p className="text-zinc-500">Audio</p>
              <p className="mt-0.5 font-medium text-zinc-200">{item.audioTags.join(' · ') || 'Stereo'}</p>
            </div>
          </div>
        </div>

        {/* Clean Tab Bar */}
        <div className="no-scrollbar mt-7 flex gap-7 overflow-x-auto border-b border-white/[0.06]">
          {tabs.map((t) => {
            const active = activeTab === t.id;
            return (
              <button
                key={t.id}
                onClick={() => setActiveTab(t.id)}
                className={`relative shrink-0 pb-3.5 text-sm font-medium transition ${
                  active ? 'text-[#F5F3EE]' : 'text-zinc-500 hover:text-zinc-200'
                }`}
              >
                {t.label}
                {active && (
                  <span
                    className="absolute inset-x-0 bottom-0 h-[2px] rounded-full"
                    style={{ backgroundColor: 'var(--mythos-accent)' }}
                  />
                )}
              </button>
            );
          })}
        </div>

        {/* TAB 1: EPISODES (Series) */}
        {activeTab === 'episodes' && hasEpisodes && (
          <div className="mt-7">
            <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
              <div className="inline-flex items-center gap-2 rounded-full bg-white/[0.06] px-4 py-1.5 text-xs font-semibold text-[#F5F3EE]">
                Season 1
                <ChevronDown className="h-3.5 w-3.5 text-zinc-400" />
              </div>
              <div className="flex items-center gap-1.5">
                {(['asc', 'desc', 'rating'] as const).map((s) => (
                  <button
                    key={s}
                    onClick={() => setEpSort(s)}
                    className={`rounded-full px-3.5 py-1.5 text-[11px] font-medium transition ${
                      epSort === s ? 'bg-white text-[#06070A]' : 'bg-white/[0.05] text-zinc-400 hover:text-white'
                    }`}
                  >
                    {s === 'asc' ? 'Order' : s === 'desc' ? 'Newest' : 'Top Rated'}
                  </button>
                ))}
              </div>
            </div>

            <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
              {sortedEpisodes.map((ep) => {
                const done = watchedEps.has(ep.id);
                return (
                  <div
                    key={ep.id}
                    className="group flex gap-4 rounded-2xl bg-white/[0.025] p-3 transition hover:bg-white/[0.055]"
                  >
                    <button
                      onClick={() => onPlay(`S1 E${ep.number} · ${ep.title}`)}
                      className="relative aspect-video w-40 shrink-0 overflow-hidden rounded-xl bg-zinc-950"
                    >
                      <img
                        src={ep.stillUrl}
                        alt={ep.title}
                        className="h-full w-full object-cover transition duration-500 group-hover:scale-105"
                      />
                      <div className="absolute inset-0 flex items-center justify-center bg-black/25 opacity-0 transition group-hover:opacity-100">
                        <Play className="h-6 w-6 fill-white text-white" />
                      </div>
                      <span className="absolute bottom-2 left-2 rounded bg-black/70 px-1.5 py-0.5 text-[10px] font-semibold text-white">
                        {ep.runtimeMin}m
                      </span>
                      {ep.progress > 0 && ep.progress < 1 && (
                        <div className="absolute inset-x-0 bottom-0 h-[2px] bg-white/20">
                          <div
                            className="h-full"
                            style={{ width: `${ep.progress * 100}%`, backgroundColor: 'var(--mythos-accent)' }}
                          />
                        </div>
                      )}
                    </button>

                    <div className="flex min-w-0 flex-1 flex-col justify-between py-0.5">
                      <div>
                        <div className="flex items-start justify-between gap-2">
                          <p className="truncate text-sm font-semibold text-[#F5F3EE]">
                            {ep.number}. {ep.title}
                          </p>
                          <button
                            onClick={() =>
                              setWatchedEps((prev) => {
                                const next = new Set(prev);
                                if (next.has(ep.id)) next.delete(ep.id);
                                else next.add(ep.id);
                                return next;
                              })
                            }
                            className="shrink-0 text-zinc-500 transition hover:text-white"
                            title={done ? 'Watched' : 'Mark Watched'}
                          >
                            <Check
                              className="h-4 w-4"
                              style={done ? { color: 'var(--mythos-accent)' } : undefined}
                            />
                          </button>
                        </div>
                        <p className="mt-1 line-clamp-2 text-xs leading-relaxed text-zinc-400">{ep.overview}</p>
                      </div>
                      <div className="flex items-center gap-2.5 text-[10.5px] text-zinc-500">
                        <span>{ep.airDate}</span>
                        <span>·</span>
                        <span style={{ color: 'var(--mythos-accent)' }}>★ {ep.rating.toFixed(1)}</span>
                        <span>·</span>
                        <span>Skip Intro</span>
                      </div>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        )}

        {/* TAB 2: OVERVIEW (Rating, Specs, Legal WatchHub links) */}
        {activeTab === 'overview' && (
          <div className="mt-7 grid grid-cols-1 gap-8 lg:grid-cols-3">
            <div className="space-y-6 lg:col-span-2">
              <div className="rounded-2xl bg-white/[0.025] p-6">
                <p className="text-xs font-semibold tracking-[0.2em] text-zinc-400 uppercase">Rate This Title</p>
                <div className="mt-4 flex flex-wrap items-center gap-1.5">
                  {Array.from({ length: 10 }, (_, i) => i + 1).map((n) => (
                    <button
                      key={n}
                      onClick={() => {
                        setUserRating(n);
                        onToast?.(`Rated “${item.title}” ${n}/10`);
                      }}
                      className="transition hover:scale-110"
                    >
                      <Star
                        className={`h-6 w-6 ${n <= userRating ? 'fill-current' : 'text-zinc-700'}`}
                        style={n <= userRating ? { color: 'var(--mythos-accent)' } : undefined}
                      />
                    </button>
                  ))}
                  {userRating > 0 && (
                    <span className="ml-3 text-sm font-semibold text-[#F5F3EE]">{userRating} / 10</span>
                  )}
                </div>
              </div>

              <div className="grid grid-cols-2 gap-4 rounded-2xl bg-white/[0.025] p-6 sm:grid-cols-4">
                <div>
                  <p className="text-[11px] text-zinc-500">Release Year</p>
                  <p className="mt-1 text-sm font-semibold text-[#F5F3EE]">{item.year}</p>
                </div>
                <div>
                  <p className="text-[11px] text-zinc-500">Country</p>
                  <p className="mt-1 text-sm font-semibold text-[#F5F3EE]">{item.country ?? 'International'}</p>
                </div>
                <div>
                  <p className="text-[11px] text-zinc-500">Language</p>
                  <p className="mt-1 text-sm font-semibold text-[#F5F3EE]">{item.language ?? 'English'}</p>
                </div>
                <div>
                  <p className="text-[11px] text-zinc-500">Video Formats</p>
                  <p className="mt-1 text-sm font-semibold text-[#F5F3EE]">{item.hdrTags.join(' · ')}</p>
                </div>
              </div>
            </div>

            {/* Legal Availability & Quick Sources Card */}
            <div className="space-y-4">
              <div className="rounded-2xl bg-white/[0.025] p-6">
                <p className="text-xs font-semibold tracking-[0.2em] text-zinc-400 uppercase">Playback & Availability</p>
                <p className="mt-2 text-xs leading-relaxed text-zinc-400">
                  Play directly with your best matched source or open the Sources drawer to choose a specific file or mirror.
                </p>
                <button
                  onClick={() => setSourcesOpen(true)}
                  className="mt-4 inline-flex w-full items-center justify-center gap-2 rounded-full bg-white/[0.08] py-2.5 text-xs font-semibold text-[#F5F3EE] transition hover:bg-white/15"
                >
                  <Layers className="h-3.5 w-3.5" style={{ color: 'var(--mythos-accent)' }} />
                  Browse {ranked.length} Available Sources
                </button>

                {externalLinks.length > 0 && (
                  <div className="mt-4 space-y-2 border-t border-white/[0.06] pt-4">
                    <p className="text-[10px] font-semibold tracking-[0.18em] text-zinc-500 uppercase">
                      Official Services
                    </p>
                    {externalLinks.slice(0, 3).map((lnk) => (
                      <a
                        key={lnk.externalUrl}
                        href={lnk.externalUrl}
                        target="_blank"
                        rel="noreferrer"
                        className="flex items-center justify-between rounded-xl bg-black/35 px-3.5 py-2.5 text-xs font-medium text-zinc-200 transition hover:bg-black/60"
                      >
                        <span>
                          {lnk.name} · {lnk.title}
                        </span>
                        <ExternalLink className="h-3.5 w-3.5 text-zinc-500" />
                      </a>
                    ))}
                  </div>
                )}
              </div>
            </div>
          </div>
        )}

        {/* TAB 3: CAST & CREW */}
        {activeTab === 'cast' && (
          <div className="mt-7 grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
            {(item.cast ?? [
              { name: item.director ?? 'Ensemble Cast', role: 'Director', initials: 'DR', tint: '#333C4D' },
              { name: 'Lead Performer', role: 'Main Role', initials: 'LP', tint: '#4A3A28' },
              { name: 'Cinematography', role: 'Director of Photography', initials: 'DP', tint: '#1C3F3C' },
            ]).map((person) => (
              <div key={person.name} className="rounded-2xl bg-white/[0.025] p-4 text-center">
                <div
                  className="mx-auto flex h-16 w-16 items-center justify-center rounded-full text-lg font-semibold text-[#F5F3EE] ring-1 ring-white/10"
                  style={{ backgroundColor: person.tint }}
                >
                  {person.initials}
                </div>
                <p className="mt-3 truncate text-sm font-medium text-[#F5F3EE]">{person.name}</p>
                <p className="mt-0.5 truncate text-xs text-zinc-500">{person.role}</p>
              </div>
            ))}
          </div>
        )}

        {/* TAB 4: MORE LIKE THIS */}
        {activeTab === 'related' && (
          <div className="mt-7 grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
            {related.map((m) => (
              <button
                key={m.id}
                onClick={() => onSelectRelated(m)}
                className="group text-left"
              >
                <div className="relative aspect-[2/3] w-full overflow-hidden rounded-xl bg-zinc-950 transition-transform duration-300 group-hover:-translate-y-1">
                  <img
                    src={m.posterUrl}
                    alt={m.title}
                    className="h-full w-full object-cover transition-transform duration-500 group-hover:scale-105"
                  />
                </div>
                <p className="mt-2 truncate text-xs font-medium text-zinc-200 group-hover:text-white">{m.title}</p>
                <p className="text-[10.5px] text-zinc-500">
                  {m.year} · ★ {m.rating.toFixed(1)}
                </p>
              </button>
            ))}
          </div>
        )}
      </div>

      {/* CLEAN SLIDE-OVER SOURCES DRAWER (Only opens when user clicks "Sources"!) */}
      {sourcesOpen && (
        <div
          className="fixed inset-0 z-50 flex justify-end bg-black/70 backdrop-blur-sm"
          onClick={() => setSourcesOpen(false)}
        >
          <div
            className="flex h-full w-full max-w-xl flex-col bg-[#0B0D12] shadow-2xl ring-1 ring-white/[0.08]"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between border-b border-white/[0.06] px-6 py-5">
              <div>
                <h2 className="text-lg font-semibold text-[#F5F3EE]">Choose Source</h2>
                <p className="text-xs text-zinc-500">{item.title} · {ranked.length} sources available</p>
              </div>
              <button
                onClick={() => setSourcesOpen(false)}
                className="flex h-9 w-9 items-center justify-center rounded-full bg-white/[0.06] text-zinc-300 hover:bg-white/15 hover:text-white"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="space-y-3 border-b border-white/[0.06] px-6 py-4">
              <div className="flex items-center gap-2.5 rounded-full bg-white/[0.06] px-4 py-2">
                <Search className="h-4 w-4 text-zinc-500" />
                <input
                  value={streamQuery}
                  onChange={(e) => setStreamQuery(e.target.value)}
                  placeholder="Filter by quality, codec, language..."
                  className="w-full bg-transparent text-xs text-white placeholder-zinc-500 outline-none"
                />
              </div>

              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex gap-1.5">
                  {(['best', 'quality', 'smallest', 'largest'] as StreamSortMode[]).map((m) => (
                    <button
                      key={m}
                      onClick={() => setSortMode(m)}
                      className={`rounded-full px-3 py-1 text-[11px] font-medium capitalize transition ${
                        sortMode === m ? 'text-[#06070A]' : 'bg-white/[0.05] text-zinc-400 hover:text-white'
                      }`}
                      style={sortMode === m ? { backgroundColor: 'var(--mythos-accent)' } : undefined}
                    >
                      {m}
                    </button>
                  ))}
                </div>
                <button
                  onClick={() => setHideLowQuality((v) => !v)}
                  className="flex items-center gap-1 rounded-full bg-white/[0.05] px-3 py-1 text-[11px] text-zinc-400 hover:text-white"
                >
                  <SlidersHorizontal className="h-3 w-3" />
                  {hideLowQuality ? 'CAM Hidden' : 'Show All'}
                </button>
              </div>
            </div>

            <div className="flex-1 space-y-2.5 overflow-y-auto px-6 py-4">
              {ranked.map((r, i) => {
                const s = r.candidate;
                const open = expandedReasonId === s.id;
                return (
                  <div
                    key={s.id}
                    className="rounded-2xl bg-white/[0.03] p-4 transition hover:bg-white/[0.06]"
                  >
                    <div className="flex items-start justify-between gap-3">
                      <button
                        onClick={() => onPlay(`${s.providerName} · ${s.resolution} ${s.hdr}`)}
                        className="min-w-0 flex-1 text-left"
                      >
                        <div className="flex flex-wrap items-center gap-2">
                          {i === 0 && (
                            <span
                              className="rounded-full px-2 py-0.5 text-[9.5px] font-bold tracking-wider text-[#06070A] uppercase"
                              style={{ backgroundColor: 'var(--mythos-accent)' }}
                            >
                              Best Match
                            </span>
                          )}
                          <span className="rounded bg-white/10 px-1.5 py-0.5 text-[10px] font-semibold text-white">
                            {s.resolution}
                          </span>
                          {s.hdr !== 'SDR' && (
                            <span className="rounded bg-white/10 px-1.5 py-0.5 text-[10px] font-semibold text-zinc-200">
                              {s.hdr}
                            </span>
                          )}
                          <span className="text-[11px] text-zinc-500">{s.codec} · {s.sizeGb} GB</span>
                        </div>
                        <p className="mt-2 truncate text-sm font-medium text-[#F5F3EE]">{s.title}</p>
                        <p className="mt-0.5 text-xs text-zinc-500">
                          {s.providerName} · {s.audioLayout} · {s.audioLanguages.join('/').toUpperCase()}
                        </p>
                      </button>

                      <button
                        onClick={() =>
                          setPinnedIds((prev) => {
                            const next = new Set(prev);
                            if (next.has(s.providerId)) next.delete(s.providerId);
                            else next.add(s.providerId);
                            return next;
                          })
                        }
                        className="rounded-full p-2 text-zinc-500 transition hover:bg-white/10 hover:text-white"
                        title="Pin provider"
                      >
                        <Pin
                          className="h-3.5 w-3.5"
                          style={pinnedIds.has(s.providerId) ? { color: 'var(--mythos-accent)' } : undefined}
                        />
                      </button>
                    </div>

                    <button
                      onClick={() => setExpandedReasonId(open ? null : s.id)}
                      className="mt-2.5 text-[10.5px] font-medium text-zinc-500 hover:text-zinc-300"
                    >
                      {open ? 'Hide score breakdown' : `Score ${r.totalScore} · Why this rank?`}
                    </button>

                    {open && (
                      <div className="mt-2 flex flex-wrap gap-1.5">
                        {r.factors.map((f) => (
                          <span
                            key={f.label}
                            className="rounded-md bg-black/45 px-2 py-1 text-[10px] text-zinc-300"
                          >
                            {f.label}{' '}
                            <span className={f.delta >= 0 ? 'text-emerald-400' : 'text-rose-400'}>
                              {f.delta >= 0 ? `+${f.delta}` : f.delta}
                            </span>
                          </span>
                        ))}
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
