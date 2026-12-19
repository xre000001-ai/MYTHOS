import { Check, Info, Play, Plus, Volume2, VolumeX } from 'lucide-react';
import { useEffect, useState } from 'react';
import type { AppSettings, MediaItem } from '../types';

interface HeroCarouselProps {
  items: MediaItem[];
  settings: AppSettings;
  savedIds: Set<string>;
  isPhone?: boolean;
  onToggleSave: (id: string) => void;
  onPlay: (item: MediaItem) => void;
  onDetails: (item: MediaItem) => void;
}

export function HeroCarousel({
  items,
  settings,
  savedIds,
  isPhone = false,
  onToggleSave,
  onPlay,
  onDetails,
}: HeroCarouselProps) {
  const [index, setIndex] = useState(0);
  const [muted, setMuted] = useState(true);
  const active = items[index];
  const isSaved = savedIds.has(active.id);

  useEffect(() => {
    if (settings.trailerMotion) return;
    const id = setInterval(() => {
      setIndex((i) => (i + 1) % items.length);
    }, 7000);
    return () => clearInterval(id);
  }, [items.length, settings.trailerMotion]);

  const rounded = settings.heroStyle === 'rounded';

  return (
    <section
      className={`relative w-full overflow-hidden transition-all duration-500 ${
        rounded ? (isPhone ? 'mt-16 px-3' : 'mx-auto mt-20 max-w-[1440px] px-6 sm:px-10') : ''
      }`}
    >
      <div
        className={`relative w-full overflow-hidden ${
          isPhone ? 'h-[600px]' : 'h-[86vh] min-h-[580px] max-h-[860px]'
        } ${rounded ? 'rounded-[28px]' : ''}`}
      >
        {items.map((item, idx) => (
          <div
            key={item.id}
            className={`absolute inset-0 transition-opacity duration-[1200ms] ${
              idx === index ? 'opacity-100' : 'pointer-events-none opacity-0'
            }`}
          >
            <img
              src={item.backdropUrl}
              alt={item.title}
              className={`h-full w-full object-cover object-center ${
                settings.trailerMotion && idx === index ? 'animate-ken-burns' : ''
              }`}
            />
          </div>
        ))}

        {/* Refined cinema scrims — calm silk obsidian fade */}
        <div className="pointer-events-none absolute inset-x-0 top-0 h-36 bg-gradient-to-b from-[#060608]/85 via-[#060608]/35 to-transparent" />
        <div className="pointer-events-none absolute inset-0 bg-gradient-to-r from-[#060608]/92 via-[#060608]/38 to-transparent" />
        <div
          className="pointer-events-none absolute inset-x-0 bottom-0 h-80"
          style={{
            background: settings.dynamicBg
              ? `linear-gradient(to bottom, transparent 0%, ${active.dominantHex}22 45%, rgba(6,6,8,0.92) 84%, #060608 100%)`
              : 'linear-gradient(to bottom, transparent 0%, rgba(6,6,8,0.92) 84%, #060608 100%)',
          }}
        />

        {/* Editorial Hero Copy */}
        <div
          className={`absolute left-0 right-0 ${
            isPhone ? 'bottom-8 px-5' : 'bottom-16 px-8 sm:px-14 lg:px-20'
          }`}
        >
          <div className="max-w-2xl animate-fade-up" key={active.id}>
            <div
              className={`mb-3 flex flex-wrap items-center font-medium text-zinc-300 uppercase ${
                isPhone ? 'gap-2 text-[9px] tracking-[0.22em]' : 'gap-3 text-[10px] tracking-[0.28em]'
              }`}
            >
              <span style={{ color: 'var(--mythos-accent)' }}>FEATURED</span>
              <span className="h-2.5 w-px bg-white/25" />
              <span>{active.genres[0]}</span>
              <span className="h-2.5 w-px bg-white/25" />
              <span>{active.year}</span>
              {!isPhone && (
                <>
                  <span className="h-2.5 w-px bg-white/25" />
                  <span>{active.hdrTags.join('  ·  ')}</span>
                  <span className="h-2.5 w-px bg-white/25" />
                  <span>{Math.floor(active.runtimeMin / 60)}H {active.runtimeMin % 60}M</span>
                </>
              )}
            </div>

            <h1
              className={`text-[#F5F3EE] drop-shadow-[0_10px_36px_rgba(0,0,0,0.85)] ${
                settings.typographyStyle === 'editorial'
                  ? isPhone
                    ? 'font-serif text-[38px] font-normal italic leading-[1.02] tracking-[-0.02em]'
                    : 'font-serif text-5xl font-normal italic leading-[1.0] tracking-[-0.02em] sm:text-7xl'
                  : isPhone
                    ? 'text-[34px] font-semibold uppercase leading-[1.04] tracking-[0.04em]'
                    : 'text-4xl font-semibold uppercase leading-[1.04] tracking-[0.06em] sm:text-6xl'
              }`}
            >
              {active.title}
            </h1>

            <p
              className={`text-zinc-300/90 ${
                isPhone
                  ? 'mt-2.5 line-clamp-2 text-[12.5px] leading-relaxed'
                  : 'mt-4 max-w-lg text-[15px] leading-relaxed'
              }`}
            >
              <span className="font-serif italic text-[#F5F3EE]/95">{active.tagline}</span>{' '}
              {!isPhone && active.overview}
            </p>

            {/* Minimal luxury control bar */}
            <div className={`${isPhone ? 'mt-5 gap-2.5' : 'mt-8 gap-3'} flex flex-wrap items-center`}>
              <button
                onClick={() => onPlay(active)}
                className={`inline-flex items-center gap-2 rounded-full bg-[#F5F3EE] font-semibold text-[#060608] transition hover:bg-white active:scale-95 ${
                  isPhone ? 'px-5 py-2.5 text-xs' : 'px-8 py-3.5 text-[13px] tracking-wide'
                }`}
              >
                <Play className="h-3.5 w-3.5 fill-current" />
                {active.resumeProgress > 0 ? 'Continue Watching' : 'Watch Film'}
              </button>

              <button
                onClick={() => onDetails(active)}
                className={`mythos-glass inline-flex items-center gap-2 rounded-full font-medium text-[#F5F3EE] transition hover:bg-white/15 active:scale-95 ${
                  isPhone ? 'px-4 py-2.5 text-xs' : 'px-6 py-3.5 text-[13px]'
                }`}
              >
                <Info className="h-3.5 w-3.5" />
                {isPhone ? 'Info' : 'More Info'}
              </button>

              <button
                onClick={() => onToggleSave(active.id)}
                className={`mythos-glass flex items-center justify-center rounded-full text-[#F5F3EE] transition hover:bg-white/15 ${
                  isPhone ? 'h-9 w-9' : 'h-12 w-12'
                }`}
                title={isSaved ? 'Saved in Library' : 'Add to Library'}
              >
                {isSaved ? <Check className="h-4 w-4" style={{ color: 'var(--mythos-accent)' }} /> : <Plus className="h-4 w-4" />}
              </button>

              {settings.trailerMotion && (
                <button
                  onClick={() => setMuted((m) => !m)}
                  className={`mythos-glass flex items-center justify-center rounded-full text-[#F5F3EE] transition hover:bg-white/15 ${
                    isPhone ? 'h-9 w-9' : 'h-12 w-12'
                  }`}
                  title={muted ? 'Unmute preview' : 'Mute preview'}
                >
                  {muted ? <VolumeX className="h-4 w-4" /> : <Volume2 className="h-4 w-4" />}
                </button>
              )}
            </div>

            {/* Razor chapter dots */}
            <div className={`${isPhone ? 'mt-5' : 'mt-9'} flex items-center gap-2.5`}>
              {items.map((it, i) => (
                <button
                  key={it.id}
                  onClick={() => setIndex(i)}
                  aria-label={`Select ${it.title}`}
                  className="h-[2px] rounded-full transition-all duration-500"
                  style={{
                    width: i === index ? 36 : 12,
                    backgroundColor: i === index ? 'var(--mythos-accent)' : 'rgba(255,255,255,0.24)',
                  }}
                />
              ))}
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
