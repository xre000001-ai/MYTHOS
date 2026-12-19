import { Info, Play, Volume2, VolumeX } from 'lucide-react';
import { useEffect, useState } from 'react';
import type { AppSettings, MediaItem } from '../types';

interface HeroCarouselProps {
  items: MediaItem[];
  settings: AppSettings;
  isPhone?: boolean;
  onPlay: (item: MediaItem) => void;
  onDetails: (item: MediaItem) => void;
}

export function HeroCarousel({ items, settings, isPhone = false, onPlay, onDetails }: HeroCarouselProps) {
  const [index, setIndex] = useState(0);
  const [muted, setMuted] = useState(true);
  const active = items[index];

  useEffect(() => {
    if (settings.trailerMotion) return; // Hold while ambient trailer motion plays
    const id = setInterval(() => {
      setIndex((i) => (i + 1) % items.length);
    }, 6500);
    return () => clearInterval(id);
  }, [items.length, settings.trailerMotion]);

  const rounded = settings.heroStyle === 'rounded';

  return (
    <section
      className={`relative w-full overflow-hidden transition-all duration-500 ${
        rounded ? (isPhone ? 'mt-14 px-3' : 'mx-auto mt-16 max-w-[1380px] px-4 sm:px-8') : ''
      }`}
    >
      <div
        className={`relative w-full overflow-hidden ${
          isPhone ? 'h-[580px]' : 'h-[78vh] min-h-[540px] max-h-[780px]'
        } ${rounded ? 'rounded-3xl' : ''}`}
      >
        {items.map((item, idx) => (
          <div
            key={item.id}
            className={`absolute inset-0 transition-opacity duration-1000 ${
              idx === index ? 'opacity-100' : 'opacity-0 pointer-events-none'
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

        {/* Zero-box atmospheric directional fades seamlessly into #060608 void */}
        <div className="pointer-events-none absolute inset-x-0 top-0 h-32 bg-gradient-to-b from-[#060608]/80 to-transparent" />
        <div className="pointer-events-none absolute inset-0 bg-gradient-to-r from-[#060608]/92 via-[#060608]/45 to-transparent" />
        <div
          className="pointer-events-none absolute inset-x-0 bottom-0 h-72"
          style={{
            background: settings.dynamicBg
              ? `linear-gradient(to bottom, transparent 0%, ${active.dominantHex}2a 42%, rgba(6,6,8,0.92) 82%, #060608 100%)`
              : 'linear-gradient(to bottom, transparent 0%, rgba(6,6,8,0.92) 82%, #060608 100%)',
          }}
        />

        {/* Hero Typography & Frameless Action Pills */}
        <div
          className={`absolute left-0 right-0 ${
            isPhone ? 'bottom-8 px-5' : 'bottom-14 px-6 sm:px-12 lg:px-16'
          }`}
        >
          <div className="max-w-xl animate-fade-up" key={active.id}>
            <div
              className={`mb-2.5 flex flex-wrap items-center font-semibold text-zinc-300/90 uppercase ${
                isPhone ? 'gap-2 text-[10px] tracking-[0.16em]' : 'gap-3 text-[11px] tracking-[0.22em]'
              }`}
            >
              <span style={{ color: 'var(--mythos-accent)' }}>{active.genres.join(' · ')}</span>
              <span className="text-zinc-500">•</span>
              <span>{active.year}</span>
              {!isPhone && (
                <>
                  <span className="text-zinc-500">•</span>
                  <span>{active.hdrTags.join(' / ')}</span>
                </>
              )}
            </div>

            <h1
              className={`font-black tracking-[-0.04em] text-white drop-shadow-[0_6px_30px_rgba(0,0,0,0.85)] ${
                isPhone ? 'text-[34px] leading-[1.02]' : 'text-4xl sm:text-6xl'
              }`}
            >
              {active.title}
            </h1>

            <p
              className={`text-zinc-300/95 ${
                isPhone
                  ? 'mt-2.5 line-clamp-2 text-[13px] leading-snug'
                  : 'mt-3.5 max-w-md text-[15px] leading-relaxed'
              }`}
            >
              {active.tagline} {!isPhone && active.overview}
            </p>

            <div className={`${isPhone ? 'mt-5 gap-2' : 'mt-7 gap-3'} flex flex-wrap items-center`}>
              <button
                onClick={() => onPlay(active)}
                className={`flex items-center gap-2 rounded-full bg-white font-bold text-[#060608] transition hover:bg-zinc-200 active:scale-95 ${
                  isPhone ? 'px-5 py-2.5 text-xs' : 'px-7 py-3 text-sm'
                }`}
              >
                <Play className="h-4 w-4 fill-current" />
                {active.resumeProgress > 0 ? 'Resume' : 'Play'}
              </button>

              <button
                onClick={() => onDetails(active)}
                className={`mythos-glass flex items-center gap-2 rounded-full font-semibold text-white transition hover:bg-white/15 active:scale-95 ${
                  isPhone ? 'px-4 py-2.5 text-xs' : 'px-6 py-3 text-sm'
                }`}
              >
                <Info className="h-4 w-4" />
                {isPhone ? 'Details' : 'Details & Streams'}
              </button>

              {settings.trailerMotion && (
                <button
                  onClick={() => setMuted((m) => !m)}
                  className={`mythos-glass flex items-center justify-center rounded-full text-white transition hover:bg-white/15 ${
                    isPhone ? 'h-9 w-9' : 'h-11 w-11'
                  }`}
                  title={muted ? 'Unmute preview' : 'Mute preview'}
                >
                  {muted ? <VolumeX className="h-4 w-4" /> : <Volume2 className="h-4 w-4" />}
                </button>
              )}
            </div>

            {/* Minimal razor carousel indicator */}
            <div className="mt-7 flex items-center gap-2">
              {items.map((it, i) => (
                <button
                  key={it.id}
                  onClick={() => setIndex(i)}
                  aria-label={`Show ${it.title}`}
                  className="h-[2.5px] rounded-full transition-all duration-300"
                  style={{
                    width: i === index ? 32 : 10,
                    backgroundColor: i === index ? 'var(--mythos-accent)' : 'rgba(255,255,255,0.28)',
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
