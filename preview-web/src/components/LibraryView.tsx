import { Calendar, Fingerprint, Lock } from 'lucide-react';
import { useState } from 'react';
import { ALL_MEDIA } from '../data/catalog';
import type { MediaItem } from '../types';

interface LibraryViewProps {
  savedIds: Set<string>;
  onSelect: (item: MediaItem) => void;
}

const TASTE_DNA = [
  { genre: 'Sci-Fi', pct: 88, mins: 640 },
  { genre: 'Noir & Thriller', pct: 74, mins: 495 },
  { genre: 'Documentary', pct: 56, mins: 310 },
  { genre: 'Anime', pct: 48, mins: 240 },
  { genre: 'Drama', pct: 39, mins: 185 },
];

export function LibraryView({ savedIds, onSelect }: LibraryViewProps) {
  const [view, setView] = useState<'library' | 'calendar'>('library');
  const [locked, setLocked] = useState(false);
  const [pinInput, setPinInput] = useState('');
  const savedItems = ALL_MEDIA.filter((m) => savedIds.has(m.id));

  if (locked) {
    return (
      <div className="flex min-h-screen flex-col items-center justify-center px-6 text-center">
        <Lock className="h-8 w-8 text-zinc-400" />
        <h2 className="mt-4 text-2xl font-bold text-white">Profile Locked</h2>
        <p className="mt-1 text-xs text-zinc-500">Demo PIN: 1234 — or tap biometric unlock</p>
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
          className="mt-5 w-32 rounded-full bg-white/[0.08] py-2.5 text-center text-lg tracking-[0.5em] text-white outline-none"
        />
        <button
          onClick={() => setLocked(false)}
          className="mythos-glass mt-4 flex items-center gap-2 rounded-full px-5 py-2 text-xs font-semibold text-white hover:bg-white/15"
        >
          <Fingerprint className="h-4 w-4" style={{ color: 'var(--mythos-accent)' }} />
          Biometric Unlock (Demo)
        </button>
      </div>
    );
  }

  return (
    <div className="min-h-screen px-6 pb-32 pt-24 sm:px-12 lg:px-16">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-3xl font-black tracking-[-0.03em] text-white sm:text-4xl">Library & Insights</h1>
          <p className="mt-1 text-sm text-zinc-500">Active Profile: <strong className="text-zinc-200">Primary</strong> · Local Room DB · Zero telemetry</p>
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={() => setView(view === 'library' ? 'calendar' : 'library')}
            className="mythos-glass flex items-center gap-1.5 rounded-full px-4 py-2 text-xs font-semibold text-white"
          >
            <Calendar className="h-3.5 w-3.5" />
            {view === 'library' ? 'Calendar' : 'Posters'}
          </button>
          <button
            onClick={() => setLocked(true)}
            className="mythos-glass flex items-center gap-1.5 rounded-full px-4 py-2 text-xs font-semibold text-zinc-200"
          >
            <Lock className="h-3.5 w-3.5" />
            Test PIN Lock
          </button>
        </div>
      </div>

      {/* Borderless Profile Taste DNA spectrum */}
      <div className="mt-10 max-w-2xl">
        <div className="flex items-baseline justify-between">
          <span className="text-[11px] font-bold tracking-[0.2em] uppercase" style={{ color: 'var(--mythos-accent)' }}>
            Taste DNA
          </span>
          <span className="text-xs text-zinc-500">31.2 hrs watched · 9-day streak</span>
        </div>
        <div className="mt-4 space-y-3.5">
          {TASTE_DNA.map((slice) => (
            <div key={slice.genre}>
              <div className="mb-1 flex justify-between text-xs">
                <span className="font-medium text-zinc-200">{slice.genre}</span>
                <span className="text-zinc-500">{slice.mins}m · {slice.pct}%</span>
              </div>
              <div className="h-[3px] w-full overflow-hidden rounded-full bg-white/10">
                <div
                  className="h-full rounded-full transition-all duration-700"
                  style={{ width: `${slice.pct}%`, backgroundColor: 'var(--mythos-accent)' }}
                />
              </div>
            </div>
          ))}
        </div>
      </div>

      {view === 'library' ? (
        <div className="mt-12">
          <h2 className="mb-4 text-lg font-bold text-white">Saved Collection ({savedItems.length})</h2>
          <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-5">
            {savedItems.map((item) => (
              <button key={item.id} onClick={() => onSelect(item)} className="group text-left">
                <div className="aspect-[2/3] overflow-hidden rounded-xl bg-zinc-900">
                  <img
                    src={item.posterUrl}
                    alt={item.title}
                    className="h-full w-full object-cover transition-transform duration-500 group-hover:scale-105"
                  />
                </div>
                <p className="mt-2 truncate text-xs font-semibold text-zinc-200">{item.title}</p>
              </button>
            ))}
          </div>
        </div>
      ) : (
        <div className="mt-12 max-w-2xl divide-y divide-white/[0.06]">
          <h2 className="pb-4 text-lg font-bold text-white">Upcoming Air Dates</h2>
          {[
            { date: 'SAT · DEC 20', title: 'Kurokaze Nocturne', ep: 'S1 · E5 — Signal Fade' },
            { date: 'MON · DEC 22', title: 'Room of Ashes', ep: 'S1 · E8 — Margin Notes' },
            { date: 'FRI · DEC 26', title: 'Eclipse of Solstice', ep: 'Director’s Commentary Track' },
          ].map((ev) => (
            <div key={ev.title} className="flex items-center justify-between py-4">
              <div>
                <p className="text-[10px] font-bold tracking-[0.2em]" style={{ color: 'var(--mythos-accent)' }}>
                  {ev.date}
                </p>
                <p className="mt-0.5 text-sm font-bold text-white">{ev.title}</p>
                <p className="text-xs text-zinc-500">{ev.ep}</p>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
