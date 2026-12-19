import {
  ArrowLeft,
  Ear,
  EyeOff,
  Info,
  Pause,
  PictureInPicture2,
  Play,
  SlidersHorizontal,
  Subtitles,
  Sun,
  Volume2,
  VolumeX,
} from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { DEMO_SUBTITLES } from '../data/catalog';
import type { AppSettings, MediaItem, NightModeLevel } from '../types';

interface PlayerOverlayProps {
  item: MediaItem;
  streamLabel?: string;
  settings: AppSettings;
  onUpdateNightMode: (level: NightModeLevel) => void;
  onTogglePrivate: () => void;
  onClose: () => void;
}

export function PlayerOverlay({
  item,
  streamLabel,
  settings,
  onUpdateNightMode,
  onTogglePrivate,
  onClose,
}: PlayerOverlayProps) {
  const [playing, setPlaying] = useState(true);
  const [currentSec, setCurrentSec] = useState(14);
  const durationSec = 180;
  const [volumePct, setVolumePct] = useState(100); // 0 - 200% (Boost past 100%)
  const [brightnessPct, setBrightnessPct] = useState(95);
  const [controlsVisible, setControlsVisible] = useState(true);
  const [quality, setQuality] = useState('Auto (2160p)');
  const [activePanel, setActivePanel] = useState<'none' | 'subs' | 'audio' | 'quality' | 'info'>('none');
  const [hudMessage, setHudMessage] = useState<string | null>(null);
  const [hoverTime, setHoverTime] = useState<{ pct: number; sec: number } | null>(null);

  // Subtitle styler + Sync-by-Ear
  const [subOpacity, setSubOpacity] = useState(0.5);
  const [subPerLine, setSubPerLine] = useState(true);
  const [subShadow, setSubShadow] = useState(0.75);
  const [subBlur, setSubBlur] = useState(2);
  const [subSize, setSubSize] = useState(22);
  const [subOffsetMs, setSubOffsetMs] = useState(0);
  const [heardMark, setHeardMark] = useState<number | null>(null);
  const [sawMark, setSawMark] = useState<number | null>(null);

  // Real Web Audio ambient drone + GainNode (0-200% boost) + Night Mode EQ
  const audioRef = useRef<{
    ctx: AudioContext;
    gain: GainNode;
    filter: BiquadFilterNode;
  } | null>(null);
  const [audioActive, setAudioActive] = useState(false);

  const toggleAmbientAudio = () => {
    if (!audioRef.current) {
      const ctx = new AudioContext();
      const osc1 = ctx.createOscillator();
      const osc2 = ctx.createOscillator();
      const filter = ctx.createBiquadFilter();
      const gain = ctx.createGain();
      osc1.type = 'sine';
      osc1.frequency.value = 110;
      osc2.type = 'triangle';
      osc2.frequency.value = 164.81;
      filter.type = 'peaking';
      filter.frequency.value = 1600;
      filter.gain.value = 0;
      gain.gain.value = 0.04;
      osc1.connect(filter);
      osc2.connect(filter);
      filter.connect(gain);
      gain.connect(ctx.destination);
      osc1.start();
      osc2.start();
      audioRef.current = { ctx, gain, filter };
      setAudioActive(true);
    } else if (audioActive) {
      audioRef.current.ctx.suspend();
      setAudioActive(false);
    } else {
      audioRef.current.ctx.resume();
      setAudioActive(true);
    }
  };

  useEffect(() => {
    if (!audioRef.current) return;
    audioRef.current.gain.gain.value = (volumePct / 100) * 0.04;
    const boostMap: Record<NightModeLevel, number> = { off: 0, light: 6, medium: 10, strong: 15 };
    audioRef.current.filter.gain.value = boostMap[settings.nightMode] * 0.6;
  }, [volumePct, settings.nightMode]);

  useEffect(() => {
    return () => {
      audioRef.current?.ctx.close();
    };
  }, []);

  // Playback timer
  useEffect(() => {
    if (!playing) return;
    const id = setInterval(() => {
      setCurrentSec((s) => (s + 0.25 >= durationSec ? 0 : s + 0.25));
    }, 250);
    return () => clearInterval(id);
  }, [playing]);

  // Hardware keyboard shortcuts (matching MainActivity.kt)
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.code === 'Space') {
        e.preventDefault();
        setPlaying((p) => !p);
      } else if (e.key === 'ArrowRight') {
        setCurrentSec((s) => Math.min(durationSec, s + 10));
        flashHud('+10s');
      } else if (e.key === 'ArrowLeft') {
        setCurrentSec((s) => Math.max(0, s - 10));
        flashHud('-10s');
      } else if (e.key === 'ArrowUp') {
        setVolumePct((v) => {
          const next = Math.min(200, v + 10);
          flashHud(`Volume ${next}%${next > 100 ? ' BOOST' : ''}`);
          return next;
        });
      } else if (e.key === 'ArrowDown') {
        setVolumePct((v) => {
          const next = Math.max(0, v - 10);
          flashHud(`Volume ${next}%`);
          return next;
        });
      } else if (e.key === 'Escape') {
        onClose();
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  const flashHud = (text: string) => {
    setHudMessage(text);
    setTimeout(() => setHudMessage((curr) => (curr === text ? null : curr)), 1200);
  };

  const formatTime = (s: number) => {
    const m = Math.floor(s / 60);
    const sec = Math.floor(s % 60);
    return `${m}:${String(sec).padStart(2, '0')}`;
  };

  const effectiveSubTime = ((currentSec + subOffsetMs / 1000) % 19 + 19) % 19;
  const activeSub = DEMO_SUBTITLES.find((s) => effectiveSubTime >= s.start && effectiveSubTime < s.end);
  const showSkipIntro = currentSec >= 8 && currentSec <= 38;

  const markHeard = () => {
    const now = performance.now();
    setHeardMark(now);
    if (sawMark !== null) {
      const delta = Math.round(now - sawMark);
      setSubOffsetMs((o) => Math.max(-10000, Math.min(10000, o + delta)));
      flashHud(`Subtitle synced ${delta >= 0 ? '+' : ''}${delta}ms`);
      setHeardMark(null);
      setSawMark(null);
    } else {
      flashHud('Marked HEARD — now tap SAW');
    }
  };

  const markSaw = () => {
    const now = performance.now();
    setSawMark(now);
    if (heardMark !== null) {
      const delta = Math.round(heardMark - now);
      setSubOffsetMs((o) => Math.max(-10000, Math.min(10000, o + delta)));
      flashHud(`Subtitle synced ${delta >= 0 ? '+' : ''}${delta}ms`);
      setHeardMark(null);
      setSawMark(null);
    } else {
      flashHud('Marked SAW — now tap HEARD');
    }
  };

  return (
    <div
      className="fixed inset-0 z-[60] overflow-hidden bg-black select-none"
      onClick={() => {
        if (activePanel !== 'none') setActivePanel('none');
        else setControlsVisible((v) => !v);
      }}
    >
      {/* Animated cinematic canvas stand-in (works 100% offline inside iframe!) */}
      <div
        className="absolute inset-0 overflow-hidden"
        style={{ filter: `brightness(${brightnessPct / 100})` }}
      >
        <img
          src={item.backdropUrl}
          alt={item.title}
          className={`h-full w-full object-cover ${playing ? 'animate-ken-burns' : ''}`}
          style={{ animationPlayState: playing ? 'running' : 'paused' }}
        />
        <div className="absolute inset-0 bg-gradient-to-t from-black/60 via-transparent to-black/45" />
      </div>

      {/* Live Styled Subtitle Layer */}
      {activeSub && (
        <div className="pointer-events-none fixed inset-x-0 bottom-28 z-20 flex flex-col items-center px-6 text-center">
          {subPerLine ? (
            <div className="flex flex-col items-center gap-1">
              {activeSub.text.split('\n').map((line, i) => (
                <span
                  key={i}
                  className="rounded px-2.5 py-0.5 font-medium leading-snug text-white"
                  style={{
                    fontSize: `${subSize}px`,
                    backgroundColor: `rgba(0,0,0,${subOpacity})`,
                    textShadow: `0 2px ${subBlur * 3}px rgba(0,0,0,${subShadow}), 0 0 ${subBlur * 2}px rgba(0,0,0,${subShadow})`,
                  }}
                >
                  {line}
                </span>
              ))}
            </div>
          ) : (
            <span
              className="whitespace-pre-line rounded-lg px-4 py-1.5 font-medium leading-snug text-white"
              style={{
                fontSize: `${subSize}px`,
                backgroundColor: `rgba(0,0,0,${subOpacity})`,
                textShadow: `0 2px ${subBlur * 3}px rgba(0,0,0,${subShadow})`,
              }}
            >
              {activeSub.text}
            </span>
          )}
        </div>
      )}

      {/* Center Gesture / Keyboard HUD Pill */}
      {hudMessage && (
        <div className="mythos-glass pointer-events-none fixed left-1/2 top-1/2 z-40 -translate-x-1/2 -translate-y-1/2 rounded-full px-6 py-2.5 text-sm font-bold text-white">
          {hudMessage}
        </div>
      )}

      {/* Controls Overlay */}
      <div
        className={`fixed inset-0 z-30 flex flex-col justify-between transition-opacity duration-300 ${
          controlsVisible ? 'opacity-100' : 'pointer-events-none opacity-0'
        }`}
      >
        {/* Top Bar */}
        <div
          className="flex items-center justify-between gap-4 bg-gradient-to-b from-black/80 to-transparent px-6 py-5"
          onClick={(e) => e.stopPropagation()}
        >
          <div className="flex items-center gap-3">
            <button onClick={onClose} className="rounded-full p-2 text-white hover:bg-white/10" title="Exit (Esc)">
              <ArrowLeft className="h-5 w-5" />
            </button>
            <div>
              <h3 className="text-sm font-bold tracking-wide text-white sm:text-base">{item.title}</h3>
              <p className="text-[11px] text-zinc-400">
                {streamLabel ?? quality}
                {settings.privateViewing && ' · Private Viewing'}
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-1.5">
            <button
              onClick={toggleAmbientAudio}
              className={`rounded-full p-2 text-xs text-white ${settings.plainControls ? '' : 'mythos-glass'}`}
              title="Toggle demo audio synth"
            >
              {audioActive ? <Volume2 className="h-4 w-4 text-emerald-400" /> : <VolumeX className="h-4 w-4" />}
            </button>
            <button
              onClick={() => setActivePanel(activePanel === 'quality' ? 'none' : 'quality')}
              className={`rounded-full px-3 py-1.5 text-[11px] font-semibold text-white ${settings.plainControls ? '' : 'mythos-glass'}`}
            >
              {quality.split(' ')[0]}
            </button>
            <button
              onClick={() => setActivePanel(activePanel === 'subs' ? 'none' : 'subs')}
              className={`rounded-full p-2 text-white ${settings.plainControls ? '' : 'mythos-glass'}`}
              title="Subtitles & Sync-by-Ear"
            >
              <Subtitles className="h-4 w-4" />
            </button>
            <button
              onClick={() => setActivePanel(activePanel === 'audio' ? 'none' : 'audio')}
              className={`rounded-full p-2 text-white ${settings.plainControls ? '' : 'mythos-glass'}`}
              title="Audio DSP / Night Mode / Volume Boost"
            >
              <SlidersHorizontal className="h-4 w-4" />
            </button>
            <button
              onClick={() => setActivePanel(activePanel === 'info' ? 'none' : 'info')}
              className={`rounded-full p-2 text-white ${settings.plainControls ? '' : 'mythos-glass'}`}
              title="Playback info"
            >
              <Info className="h-4 w-4" />
            </button>
            <button
              onClick={() => {
                onTogglePrivate();
                flashHud(!settings.privateViewing ? 'Private Viewing ON' : 'Private Viewing OFF');
              }}
              className={`rounded-full p-2 ${settings.privateViewing ? 'text-rose-400' : 'text-white'} ${settings.plainControls ? '' : 'mythos-glass'}`}
              title="Private Viewing"
            >
              <EyeOff className="h-4 w-4" />
            </button>
            <button
              onClick={() => flashHud('PiP Mode ready on Android 8+')}
              className={`rounded-full p-2 text-white ${settings.plainControls ? '' : 'mythos-glass'}`}
              title="Picture-in-Picture"
            >
              <PictureInPicture2 className="h-4 w-4" />
            </button>
          </div>
        </div>

        {/* Center Play/Pause */}
        <div className="flex items-center justify-center" onClick={(e) => e.stopPropagation()}>
          <button
            onClick={() => setPlaying((p) => !p)}
            className="mythos-glass flex h-[72px] w-[72px] items-center justify-center rounded-full text-white transition hover:scale-105 active:scale-95"
            aria-label={playing ? 'Pause' : 'Play'}
          >
            {playing ? <Pause className="h-8 w-8" /> : <Play className="ml-1 h-8 w-8 fill-white" />}
          </button>
        </div>

        {/* Bottom Scrubber + Skip Intro right-aligned */}
        <div
          className="relative bg-gradient-to-t from-black/90 via-black/45 to-transparent px-6 pb-6 pt-12"
          onClick={(e) => e.stopPropagation()}
        >
          {showSkipIntro && (
            <button
              onClick={() => {
                setCurrentSec(40);
                flashHud('Skipped Intro');
              }}
              className="mythos-glass absolute bottom-24 right-6 rounded-full px-5 py-2 text-xs font-bold tracking-wide text-white transition hover:bg-white/20"
            >
              Skip Intro →
            </button>
          )}

          {/* Tap-to-seek timeline with hover preview thumbnail */}
          <div
            className="group relative py-3 cursor-pointer"
            onMouseMove={(e) => {
              const rect = e.currentTarget.getBoundingClientRect();
              const pct = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
              setHoverTime({ pct, sec: pct * durationSec });
            }}
            onMouseLeave={() => setHoverTime(null)}
            onClick={(e) => {
              const rect = e.currentTarget.getBoundingClientRect();
              const pct = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
              setCurrentSec(pct * durationSec);
            }}
          >
            {hoverTime && (
              <div
                className="pointer-events-none absolute -top-24 w-32 -translate-x-1/2 overflow-hidden rounded-lg bg-black shadow-2xl"
                style={{ left: `${Math.max(8, Math.min(92, hoverTime.pct * 100))}%` }}
              >
                <img src={item.backdropUrl} alt="" className="aspect-video w-full object-cover" />
                <div className="bg-black/85 py-0.5 text-center text-[10px] font-semibold text-white">
                  {formatTime(hoverTime.sec)}
                </div>
              </div>
            )}
            <div className="relative h-1 w-full rounded-full bg-white/20 transition-all group-hover:h-1.5">
              {/* Simulated buffered range */}
              <div
                className="absolute inset-y-0 left-0 rounded-full bg-white/30"
                style={{ width: `${Math.min(100, (currentSec / durationSec) * 100 + 18)}%` }}
              />
              {/* Active progress */}
              <div
                className="absolute inset-y-0 left-0 rounded-full"
                style={{
                  width: `${(currentSec / durationSec) * 100}%`,
                  backgroundColor: 'var(--mythos-accent)',
                }}
              />
            </div>
          </div>

          <div className="flex items-center justify-between text-[11px] font-medium text-zinc-400">
            <span>
              {formatTime(currentSec)} / {formatTime(durationSec)}
            </span>
            <div className="flex items-center gap-4">
              <span className="hidden sm:inline">Space · ←/→ Seek · ↑/↓ Boost · Esc Exit</span>
              {settings.showEndTime && <span>Ends in {formatTime(durationSec - currentSec)}</span>}
            </div>
          </div>
        </div>
      </div>

      {/* Floating side sheets */}
      {activePanel !== 'none' && (
        <div
          className="mythos-glass fixed right-5 top-20 z-50 w-[310px] rounded-2xl p-5 text-white shadow-2xl"
          onClick={(e) => e.stopPropagation()}
        >
          {activePanel === 'subs' && (
            <div className="space-y-3 text-xs">
              <h4 className="text-sm font-bold">Subtitle Styler & Sync-by-Ear</h4>
              <label className="flex items-center justify-between">
                <span>Background per line</span>
                <input type="checkbox" checked={subPerLine} onChange={(e) => setSubPerLine(e.target.checked)} />
              </label>
              <label className="block">
                <span className="text-zinc-400">Background opacity ({Math.round(subOpacity * 100)}%)</span>
                <input type="range" min="0" max="1" step="0.05" value={subOpacity} onChange={(e) => setSubOpacity(Number(e.target.value))} className="w-full" />
              </label>
              <label className="block">
                <span className="text-zinc-400">Font size ({subSize}px)</span>
                <input type="range" min="14" max="34" value={subSize} onChange={(e) => setSubSize(Number(e.target.value))} className="w-full" />
              </label>
              <label className="block">
                <span className="text-zinc-400">Outline blur ({subBlur}px) · Shadow ({Math.round(subShadow * 100)}%)</span>
                <input type="range" min="0" max="6" step="0.5" value={subBlur} onChange={(e) => setSubBlur(Number(e.target.value))} className="w-full" />
                <input type="range" min="0" max="1" step="0.05" value={subShadow} onChange={(e) => setSubShadow(Number(e.target.value))} className="w-full" />
              </label>
              <div className="border-t border-white/10 pt-3">
                <p className="mb-2 flex items-center gap-1.5 font-semibold">
                  <Ear className="h-3.5 w-3.5" style={{ color: 'var(--mythos-accent)' }} />
                  Sync by ear · Offset: {subOffsetMs}ms
                </p>
                <div className="flex gap-2">
                  <button onClick={markHeard} className="flex-1 rounded-full bg-white/10 py-1.5 font-semibold hover:bg-white/20">
                    Heard
                  </button>
                  <button onClick={markSaw} className="flex-1 rounded-full bg-white/10 py-1.5 font-semibold hover:bg-white/20">
                    Saw
                  </button>
                </div>
              </div>
            </div>
          )}

          {activePanel === 'audio' && (
            <div className="space-y-4 text-xs">
              <h4 className="text-sm font-bold">Audio DSP & Brightness</h4>
              <div>
                <span className="flex items-center justify-between text-zinc-400">
                  <span>Volume + Boost</span>
                  <strong className={volumePct > 100 ? 'text-amber-400' : 'text-white'}>
                    {volumePct}% {volumePct > 100 ? 'BOOST' : ''}
                  </strong>
                </span>
                <input type="range" min="0" max="200" value={volumePct} onChange={(e) => setVolumePct(Number(e.target.value))} className="mt-1 w-full" />
              </div>
              <div>
                <span className="flex items-center justify-between text-zinc-400">
                  <span className="flex items-center gap-1"><Sun className="h-3.5 w-3.5" /> Brightness</span>
                  <strong className="text-white">{brightnessPct}%</strong>
                </span>
                <input type="range" min="25" max="125" value={brightnessPct} onChange={(e) => setBrightnessPct(Number(e.target.value))} className="mt-1 w-full" />
              </div>
              <div>
                <p className="mb-2 text-zinc-400">Night Mode Dialogue Lift</p>
                <div className="grid grid-cols-2 gap-1.5">
                  {(['off', 'light', 'medium', 'strong'] as NightModeLevel[]).map((lvl) => (
                    <button
                      key={lvl}
                      onClick={() => onUpdateNightMode(lvl)}
                      className={`rounded-full py-1.5 font-semibold capitalize ${
                        settings.nightMode === lvl ? 'text-white' : 'bg-white/10 text-zinc-300'
                      }`}
                      style={settings.nightMode === lvl ? { backgroundColor: 'var(--mythos-accent)' } : undefined}
                    >
                      {lvl === 'off' ? 'Off' : lvl === 'light' ? 'Light +6dB' : lvl === 'medium' ? 'Med +10dB' : 'Strong +15dB'}
                    </button>
                  ))}
                </div>
              </div>
            </div>
          )}

          {activePanel === 'quality' && (
            <div className="space-y-1.5 text-xs">
              <h4 className="mb-2 text-sm font-bold">HLS Quality</h4>
              {['Auto (2160p)', '2160p · 11.2 Mbps', '1080p · 4.5 Mbps', '720p · 2.1 Mbps', '480p · 1.1 Mbps'].map((q) => (
                <button
                  key={q}
                  onClick={() => {
                    setQuality(q);
                    setActivePanel('none');
                    flashHud(`Quality: ${q}`);
                  }}
                  className={`flex w-full items-center justify-between rounded-lg px-3 py-2 text-left ${
                    quality === q ? 'bg-white/15 font-bold text-white' : 'text-zinc-300 hover:bg-white/5'
                  }`}
                >
                  <span>{q}</span>
                  {quality === q && <span style={{ color: 'var(--mythos-accent)' }}>●</span>}
                </button>
              ))}
            </div>
          )}

          {activePanel === 'info' && (
            <div className="space-y-2 text-xs text-zinc-300">
              <h4 className="text-sm font-bold text-white">Playback Telemetry</h4>
              <div className="flex justify-between"><span>Engine</span><span className="text-white">Media3 ExoPlayer (sim)</span></div>
              <div className="flex justify-between"><span>Video Decoder</span><span className="text-emerald-400">HEVC Main10 HW</span></div>
              <div className="flex justify-between"><span>Audio DSP</span><span className="text-white">{settings.nightMode.toUpperCase()} · {volumePct}%</span></div>
              <div className="flex justify-between"><span>Buffer Ahead</span><span className="text-white">32.4s</span></div>
              <div className="flex justify-between"><span>Dropped Frames</span><span className="text-white">0</span></div>
              <div className="flex justify-between"><span>Ended-Early Guard</span><span className="text-emerald-400">{settings.watchedThreshold}%</span></div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
