import {
  Calendar,
  Check,
  Download,
  Fingerprint,
  HardDrive,
  Lock,
  Pause,
  Play,
  Trash2,
  User,
} from 'lucide-react';
import { useState } from 'react';
import { ALL_MEDIA, CALENDAR_RELEASES, USER_PROFILES } from '../data/catalog';
import type { DownloadItem, MediaItem } from '../types';

interface LibraryViewProps {
  savedIds: Set<string>;
  watchedIds: Set<string>;
  downloads: DownloadItem[];
  onToggleDownloadPause: (mediaId: string) => void;
  onRemoveDownload: (mediaId: string) => void;
  onSelect: (item: MediaItem) => void;
  onPlay: (item: MediaItem) => void;
}

const TASTE_DNA = [
  { genre: 'Sci-Fi', pct: 88, mins: 640 },
  { genre: 'Noir & Thriller', pct: 74, mins: 495 },
  { genre: 'Documentary', pct: 56, mins: 310 },
  { genre: 'Anime', pct: 48, mins: 240 },
  { genre: 'Drama', pct: 39, mins: 185 },
];

type LibTab = 'watchlist' | 'downloads' | 'calendar' | 'profiles' | 'insights';

export function LibraryView({
  savedIds,
  watchedIds,
  downloads,
  onToggleDownloadPause,
  onRemoveDownload,
  onSelect,
  onPlay,
}: LibraryViewProps) {
  const [tab, setTab] = useState<LibTab>('watchlist');
  const [activeProfile, setActiveProfile] = useState(USER_PROFILES[0].id);
  const [locked, setLocked] = useState(false);
  const [pinInput, setPinInput] = useState('');

  const savedItems = ALL_MEDIA.filter((m) => savedIds.has(m.id));
  const totalDownloadedGb = downloads.reduce((sum, d) => sum + d.sizeGb * (d.progress / 100), 0);

  if (locked) {
    return (
      <div className="flex min-h-screen flex-col items-center justify-center px-6 text-center">
        <div className="flex h-16 w-16 items-center justify-center rounded-full bg-white/[0.05]">
          <Lock className="h-7 w-7 text-zinc-300" />
        </div>
        <h2 className="mt-5 text-2xl font-semibold text-[#F5F3EE]">Profile Locked</h2>
        <p className="mt-1.5 text-xs text-zinc-500">Enter PIN (demo: 1234) or use biometric unlock</p>
        <input
          value={pinInput}
          onChange={(e) => {
            setPinInput(e.target.value);
            if (e.target.value === '1234') {
              setLocked(false);
              setPinInput('');
            }
          }}
          type="password"
          maxLength={4}
          placeholder="••••"
          className="mt-5 w-36 rounded-full bg-white/[0.08] py-2.5 text-center text-lg tracking-[0.5em] text-white outline-none"
        />
        <button
          onClick={() => setLocked(false)}
          className="mythos-glass mt-4 inline-flex items-center gap-2 rounded-full px-5 py-2.5 text-xs font-medium text-white hover:bg-white/15"
        >
          <Fingerprint className="h-4 w-4" style={{ color: 'var(--mythos-accent)' }} />
          Unlock with Biometrics
        </button>
      </div>
    );
  }

  const tabs: { id: LibTab; label: string }[] = [
    { id: 'watchlist', label: `Watchlist (${savedItems.length})` },
    { id: 'downloads', label: `Downloads (${downloads.length})` },
    { id: 'calendar', label: 'Calendar' },
    { id: 'profiles', label: 'Profiles' },
    { id: 'insights', label: 'Insights' },
  ];

  return (
    <div className="mx-auto min-h-screen max-w-[1440px] px-6 pb-28 pt-24 sm:px-12 lg:px-16">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-3xl font-semibold tracking-[-0.03em] text-[#F5F3EE] sm:text-4xl">Library</h1>
          <p className="mt-1 text-sm text-zinc-500">
            {savedItems.length} saved · {watchedIds.size} watched · {downloads.length} offline
          </p>
        </div>

        <button
          onClick={() => setLocked(true)}
          className="mythos-glass inline-flex items-center gap-2 rounded-full px-4 py-2 text-xs font-medium text-zinc-200 hover:bg-white/15"
        >
          <Lock className="h-3.5 w-3.5" />
          Lock Profile
        </button>
      </div>

      {/* Organized Section Pills */}
      <div className="no-scrollbar mt-7 flex gap-2 overflow-x-auto pb-1">
        {tabs.map((t) => (
          <button
            key={t.id}
            onClick={() => setTab(t.id)}
            className={`shrink-0 rounded-full px-4 py-2 text-xs font-medium transition ${
              tab === t.id ? 'font-semibold text-[#06070A]' : 'bg-white/[0.05] text-zinc-400 hover:text-white'
            }`}
            style={tab === t.id ? { backgroundColor: 'var(--mythos-accent)' } : undefined}
          >
            {t.label}
          </button>
        ))}
      </div>

      {/* WATCHLIST */}
      {tab === 'watchlist' && (
        <div className="mt-8 grid grid-cols-2 gap-x-5 gap-y-8 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6">
          {savedItems.map((item) => (
            <button key={item.id} onClick={() => onSelect(item)} className="group text-left">
              <div className="relative aspect-[2/3] w-full overflow-hidden rounded-xl bg-zinc-950 transition-transform duration-300 group-hover:-translate-y-1">
                <img
                  src={item.posterUrl}
                  alt={item.title}
                  className="h-full w-full object-cover transition-transform duration-500 group-hover:scale-105"
                />
                {watchedIds.has(item.id) && (
                  <span
                    className="absolute right-2 top-2 flex h-6 w-6 items-center justify-center rounded-full bg-black/70"
                    style={{ color: 'var(--mythos-accent)' }}
                  >
                    <Check className="h-3.5 w-3.5" />
                  </span>
                )}
              </div>
              <p className="mt-2 truncate text-[13px] font-medium text-zinc-100">{item.title}</p>
              <p className="text-[11px] text-zinc-500">
                {item.year} · ★ {item.rating.toFixed(1)}
              </p>
            </button>
          ))}
        </div>
      )}

      {/* OFFLINE DOWNLOADS MANAGER */}
      {tab === 'downloads' && (
        <div className="mt-8 max-w-3xl space-y-4">
          <div className="flex items-center justify-between rounded-2xl bg-white/[0.03] px-5 py-4">
            <div className="flex items-center gap-3">
              <HardDrive className="h-5 w-5" style={{ color: 'var(--mythos-accent)' }} />
              <div>
                <p className="text-sm font-medium text-[#F5F3EE]">Offline Storage</p>
                <p className="text-xs text-zinc-500">{totalDownloadedGb.toFixed(1)} GB used of 64.0 GB reserved</p>
              </div>
            </div>
            <div className="hidden h-1.5 w-36 overflow-hidden rounded-full bg-white/10 sm:block">
              <div
                className="h-full rounded-full"
                style={{
                  width: `${Math.min(100, (totalDownloadedGb / 64) * 100)}%`,
                  backgroundColor: 'var(--mythos-accent)',
                }}
              />
            </div>
          </div>

          {downloads.length === 0 ? (
            <div className="rounded-2xl bg-white/[0.02] px-6 py-12 text-center">
              <Download className="mx-auto h-6 w-6 text-zinc-600" />
              <p className="mt-2.5 text-sm text-zinc-300">No offline downloads</p>
              <p className="mt-1 text-xs text-zinc-500">Open any movie or episode and tap Download.</p>
            </div>
          ) : (
            downloads.map((d) => {
              const media = ALL_MEDIA.find((m) => m.id === d.mediaId);
              return (
                <div
                  key={d.mediaId}
                  className="flex items-center gap-4 rounded-2xl bg-white/[0.03] p-3.5"
                >
                  <img src={d.posterUrl} alt={d.title} className="h-20 w-14 shrink-0 rounded-lg object-cover" />
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-medium text-[#F5F3EE]">{d.title}</p>
                    <p className="text-xs text-zinc-500">
                      {d.quality} · {d.sizeGb} GB ·{' '}
                      <span className={d.status === 'completed' ? 'text-emerald-400' : 'text-zinc-300'}>
                        {d.status === 'completed' ? 'Ready offline' : `${Math.round(d.progress)}% ${d.status}`}
                      </span>
                    </p>
                    {d.status !== 'completed' && (
                      <div className="mt-2.5 h-1.5 w-full overflow-hidden rounded-full bg-white/10">
                        <div
                          className="h-full rounded-full transition-all duration-300"
                          style={{ width: `${d.progress}%`, backgroundColor: 'var(--mythos-accent)' }}
                        />
                      </div>
                    )}
                  </div>
                  <div className="flex items-center gap-1.5">
                    {d.status === 'completed' && media ? (
                      <button
                        onClick={() => onPlay(media)}
                        className="flex h-9 w-9 items-center justify-center rounded-full bg-white text-[#06070A] hover:bg-zinc-200"
                        title="Play Offline"
                      >
                        <Play className="h-3.5 w-3.5 fill-current" />
                      </button>
                    ) : (
                      <button
                        onClick={() => onToggleDownloadPause(d.mediaId)}
                        className="flex h-9 w-9 items-center justify-center rounded-full bg-white/[0.08] text-white hover:bg-white/15"
                        title={d.status === 'paused' ? 'Resume' : 'Pause'}
                      >
                        {d.status === 'paused' ? <Play className="h-3.5 w-3.5" /> : <Pause className="h-3.5 w-3.5" />}
                      </button>
                    )}
                    <button
                      onClick={() => onRemoveDownload(d.mediaId)}
                      className="flex h-9 w-9 items-center justify-center rounded-full text-zinc-500 hover:bg-white/10 hover:text-rose-400"
                      title="Delete Download"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>
              );
            })
          )}
        </div>
      )}

      {/* RELEASE CALENDAR */}
      {tab === 'calendar' && (
        <div className="mt-8 max-w-3xl space-y-3">
          {CALENDAR_RELEASES.map((ev) => (
            <button
              key={ev.title}
              onClick={() => onSelect(ev.item)}
              className="flex w-full items-center gap-5 rounded-2xl bg-white/[0.03] p-4 text-left transition hover:bg-white/[0.06]"
            >
              <div className="w-16 shrink-0 text-center">
                <p className="text-[10px] font-semibold tracking-widest uppercase" style={{ color: 'var(--mythos-accent)' }}>
                  {ev.day}
                </p>
                <p className="mt-0.5 text-sm font-semibold text-[#F5F3EE]">{ev.date}</p>
              </div>
              <img src={ev.item.posterUrl} alt={ev.title} className="h-16 w-11 shrink-0 rounded-lg object-cover" />
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-semibold text-[#F5F3EE]">{ev.title}</p>
                <p className="text-xs text-zinc-400">{ev.ep}</p>
              </div>
              <div className="flex items-center gap-1.5 text-xs text-zinc-500">
                <Calendar className="h-3.5 w-3.5" />
                {ev.time}
              </div>
            </button>
          ))}
        </div>
      )}

      {/* PROFILES SWITCHER */}
      {tab === 'profiles' && (
        <div className="mt-8 grid max-w-3xl grid-cols-1 gap-4 sm:grid-cols-3">
          {USER_PROFILES.map((p) => {
            const active = activeProfile === p.id;
            return (
              <button
                key={p.id}
                onClick={() => (p.locked && !active ? setLocked(true) : setActiveProfile(p.id))}
                className="rounded-2xl bg-white/[0.03] p-6 text-center transition hover:bg-white/[0.06]"
                style={active ? { boxShadow: 'inset 0 0 0 1.5px var(--mythos-accent)' } : undefined}
              >
                <div
                  className="mx-auto flex h-16 w-16 items-center justify-center rounded-full text-xl font-semibold text-[#06070A]"
                  style={{ backgroundColor: p.color }}
                >
                  {p.initials}
                </div>
                <p className="mt-3.5 flex items-center justify-center gap-1.5 text-sm font-semibold text-[#F5F3EE]">
                  {p.name}
                  {p.locked && <Lock className="h-3 w-3 text-zinc-500" />}
                </p>
                <p className="mt-0.5 text-xs text-zinc-500">{p.role}</p>
                {active && (
                  <p className="mt-2.5 text-[10px] font-semibold tracking-wider uppercase" style={{ color: 'var(--mythos-accent)' }}>
                    Active
                  </p>
                )}
              </button>
            );
          })}
          <button
            onClick={() => setTab('watchlist')}
            className="flex flex-col items-center justify-center rounded-2xl border border-dashed border-white/10 p-6 text-zinc-500 transition hover:border-white/25 hover:text-zinc-300"
          >
            <User className="h-6 w-6" />
            <span className="mt-2 text-xs font-medium">Manage PIN & Kids Mode</span>
          </button>
        </div>
      )}

      {/* TASTE DNA & INSIGHTS */}
      {tab === 'insights' && (
        <div className="mt-8 grid max-w-4xl grid-cols-1 gap-6 lg:grid-cols-2">
          <div className="rounded-2xl bg-white/[0.03] p-6">
            <h3 className="text-sm font-semibold text-[#F5F3EE]">Taste DNA</h3>
            <p className="mt-0.5 text-xs text-zinc-500">Based on your local watch history · zero telemetry</p>
            <div className="mt-6 space-y-4">
              {TASTE_DNA.map((row) => (
                <div key={row.genre}>
                  <div className="mb-1.5 flex justify-between text-xs">
                    <span className="text-zinc-200">{row.genre}</span>
                    <span className="font-mono text-zinc-500">{row.mins} min</span>
                  </div>
                  <div className="h-1.5 w-full overflow-hidden rounded-full bg-white/[0.07]">
                    <div
                      className="h-full rounded-full"
                      style={{ width: `${row.pct}%`, backgroundColor: 'var(--mythos-accent)' }}
                    />
                  </div>
                </div>
              ))}
            </div>
          </div>

          <div className="grid grid-cols-2 gap-4">
            {[
              { label: 'Hours Watched', value: '31.2h', note: 'This month' },
              { label: 'Titles Finished', value: '14', note: '+3 vs last month' },
              { label: 'Preferred Format', value: '4K DV', note: '74% of streams' },
              { label: 'Avg Rating', value: '8.7', note: 'Personal score' },
            ].map((stat) => (
              <div key={stat.label} className="flex flex-col justify-between rounded-2xl bg-white/[0.03] p-5">
                <p className="text-xs text-zinc-500">{stat.label}</p>
                <div>
                  <p className="text-2xl font-semibold text-[#F5F3EE]">{stat.value}</p>
                  <p className="mt-0.5 text-[11px] text-zinc-500">{stat.note}</p>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
