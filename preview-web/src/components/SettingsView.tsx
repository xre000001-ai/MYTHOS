import {
  Check,
  Copy,
  GitBranch,
  Palette,
  Puzzle,
  Shield,
  Sliders,
  Sparkles,
  Subtitles,
  Tv,
} from 'lucide-react';
import { useState } from 'react';
import { ACCENT_THEMES } from '../data/catalog';
import type {
  AppSettings,
  GlassMode,
  HeroStyle,
  InstalledAddon,
  MediaItem,
  NightModeLevel,
  TypographyStyle,
} from '../types';
import { AddonsView } from './AddonsView';

type SettingsSection = 'appearance' | 'addons' | 'playback' | 'subtitles' | 'livetv' | 'privacy' | 'launch';

interface SettingsViewProps {
  settings: AppSettings;
  installedAddons: InstalledAddon[];
  onChange: (patch: Partial<AppSettings>) => void;
  onInstallAddon: (addon: InstalledAddon) => void;
  onToggleAddon: (id: string) => void;
  onRemoveAddon: (id: string) => void;
  onSelectMedia: (item: MediaItem) => void;
  onPlayMedia: (item: MediaItem) => void;
}

const SECTIONS: { id: SettingsSection; label: string; icon: typeof Palette }[] = [
  { id: 'appearance', label: 'Appearance', icon: Palette },
  { id: 'addons', label: 'Addons & Sources', icon: Puzzle },
  { id: 'playback', label: 'Playback & Audio', icon: Sliders },
  { id: 'subtitles', label: 'Subtitles Stage', icon: Subtitles },
  { id: 'livetv', label: 'Live TV & EPG', icon: Tv },
  { id: 'privacy', label: 'Profiles & Privacy', icon: Shield },
  { id: 'launch', label: 'GitHub & APK', icon: GitBranch },
];

const LAUNCH_CMD = `cd MYTHOS
git remote add origin https://github.com/<your-username>/MYTHOS.git
git push -u origin main
git tag v1.0.0 && git push origin v1.0.0`;

export function SettingsView({
  settings,
  installedAddons,
  onChange,
  onInstallAddon,
  onToggleAddon,
  onRemoveAddon,
  onSelectMedia,
  onPlayMedia,
}: SettingsViewProps) {
  const [section, setSection] = useState<SettingsSection>('appearance');
  const [copied, setCopied] = useState(false);

  const sub = settings.subtitles;
  const updateSub = (patch: Partial<typeof sub>) =>
    onChange({ subtitles: { ...sub, ...patch } });

  const eqHeights: Record<NightModeLevel, number[]> = {
    off: [28, 30, 28, 30, 28, 30],
    light: [24, 34, 48, 52, 40, 32],
    medium: [20, 38, 64, 70, 52, 36],
    strong: [16, 42, 82, 88, 64, 40],
  };

  return (
    <div className="min-h-screen px-6 pb-28 pt-24 sm:px-12 lg:px-16">
      <div className="mx-auto flex max-w-[1320px] flex-col gap-10 lg:flex-row">
        {/* Left Sticky Studio Rail */}
        <aside className="lg:sticky lg:top-24 lg:h-fit lg:w-64 lg:shrink-0">
          <p className="text-[10px] font-semibold tracking-[0.28em] uppercase" style={{ color: 'var(--mythos-accent)' }}>
            Preferences Studio
          </p>
          <h1 className="mt-1.5 text-3xl font-semibold tracking-[-0.03em] text-[#F5F3EE]">Settings</h1>

          <nav className="no-scrollbar mt-7 flex gap-1.5 overflow-x-auto pb-2 lg:flex-col lg:overflow-visible">
            {SECTIONS.map((s) => {
              const Icon = s.icon;
              const active = section === s.id;
              return (
                <button
                  key={s.id}
                  onClick={() => setSection(s.id)}
                  className={`relative flex shrink-0 items-center gap-3 rounded-xl px-4 py-2.5 text-left text-[13px] font-medium transition ${
                    active ? 'bg-white/[0.07] text-[#F5F3EE]' : 'text-zinc-500 hover:bg-white/[0.03] hover:text-zinc-200'
                  }`}
                >
                  {active && (
                    <span
                      className="hidden h-4 w-[2.5px] rounded-full lg:block"
                      style={{ backgroundColor: 'var(--mythos-accent)' }}
                    />
                  )}
                  <Icon className="h-4 w-4 shrink-0" strokeWidth={1.8} />
                  <span>{s.label}</span>
                  {s.id === 'addons' && installedAddons.length > 0 && (
                    <span
                      className="ml-auto rounded-full px-1.5 py-0.5 text-[9px] font-bold text-[#060608]"
                      style={{ backgroundColor: 'var(--mythos-accent)' }}
                    >
                      {installedAddons.length}
                    </span>
                  )}
                </button>
              );
            })}
          </nav>
        </aside>

        {/* Right Interactive Studio Canvas */}
        <div className="min-w-0 flex-1">
          {section === 'appearance' && (
            <div className="space-y-9 animate-fade-up">
              {/* Live Mini Hero Preview Card */}
              <div className="relative overflow-hidden rounded-3xl">
                <img
                  src="./assets/hero_solstice.jpg"
                  alt="Live theme preview"
                  className={`h-52 w-full object-cover transition-transform duration-700 ${
                    settings.trailerMotion ? 'scale-105' : ''
                  }`}
                />
                <div className="absolute inset-0 bg-gradient-to-r from-[#060608]/95 via-[#060608]/50 to-transparent" />
                <div className="absolute inset-0 flex flex-col justify-end p-7">
                  <span
                    className="text-[9px] font-semibold tracking-[0.28em] uppercase"
                    style={{ color: 'var(--mythos-accent)' }}
                  >
                    Live Surface Preview
                  </span>
                  <h2
                    className={`mt-1 text-2xl font-semibold text-[#F5F3EE] ${
                      settings.typographyStyle === 'editorial' ? 'font-serif italic tracking-tight' : 'tracking-[-0.03em]'
                    }`}
                  >
                    Eclipse of Solstice
                  </h2>
                  <div className="mt-3 flex items-center gap-2.5">
                    <span className="rounded-full bg-[#F5F3EE] px-4 py-1 text-[11px] font-semibold text-[#060608]">
                      Play
                    </span>
                    <span className="mythos-glass rounded-full px-4 py-1 text-[11px] text-[#F5F3EE]">
                      Glass: {settings.glassMode}
                    </span>
                  </div>
                </div>
              </div>

              {/* Palette Swatch Cards */}
              <div>
                <h3 className="mb-3.5 text-xs font-semibold tracking-[0.22em] text-zinc-400 uppercase">
                  Signature Palette
                </h3>
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                  {ACCENT_THEMES.map((t) => {
                    const selected = settings.accentId === t.id;
                    return (
                      <button
                        key={t.id}
                        onClick={() => onChange({ accentId: t.id })}
                        className="group relative flex items-center justify-between overflow-hidden rounded-2xl p-4 text-left transition"
                        style={{
                          background: t.swatchBg,
                          boxShadow: selected
                            ? `inset 0 0 0 1.5px ${t.primary}`
                            : 'inset 0 0 0 1px rgba(255,255,255,0.06)',
                        }}
                      >
                        <div>
                          <p className="text-sm font-semibold text-[#F5F3EE]">{t.label}</p>
                          <p className="mt-0.5 text-[11px] text-zinc-400">{t.subtitle}</p>
                        </div>
                        <span
                          className="h-6 w-6 rounded-full shadow-lg transition-transform group-hover:scale-110"
                          style={{ backgroundColor: t.primary }}
                        />
                      </button>
                    );
                  })}
                </div>
              </div>

              {/* Glass Intensity Visual Selector */}
              <div>
                <h3 className="mb-3.5 text-xs font-semibold tracking-[0.22em] text-zinc-400 uppercase">
                  Frosted Glass Depth
                </h3>
                <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                  {(['off', 'dark', 'balanced', 'vivid'] as GlassMode[]).map((mode) => (
                    <button
                      key={mode}
                      onClick={() => onChange({ glassMode: mode })}
                      className="relative overflow-hidden rounded-2xl p-1 text-left transition"
                      style={{
                        boxShadow:
                          settings.glassMode === mode
                            ? 'inset 0 0 0 1.5px var(--mythos-accent)'
                            : 'inset 0 0 0 1px rgba(255,255,255,0.06)',
                      }}
                    >
                      <div className="relative h-16 overflow-hidden rounded-xl">
                        <img src="./assets/hero_solstice.jpg" alt="" className="h-full w-full object-cover object-right brightness-110" />
                        <div
                          className="absolute inset-2 flex items-center justify-center rounded-lg border border-white/10"
                          style={{
                            background:
                              mode === 'off'
                                ? 'rgba(6,6,8,0.97)'
                                : mode === 'dark'
                                  ? 'rgba(10,11,16,0.72)'
                                  : mode === 'balanced'
                                    ? 'rgba(16,18,24,0.44)'
                                    : 'rgba(255,255,255,0.12)',
                            backdropFilter: mode === 'off' ? 'none' : `blur(${mode === 'dark' ? 8 : mode === 'balanced' ? 14 : 22}px)`,
                          }}
                        >
                          <span className="font-mono text-[9px] tracking-[0.2em] text-white/80 uppercase">
                            {mode === 'off' ? 'Solid' : mode === 'vivid' ? 'Frost+' : mode === 'dark' ? 'Smoked' : 'Glass'}
                          </span>
                        </div>
                      </div>
                      <p className="px-2 py-2 text-center text-[11px] font-semibold capitalize text-[#F5F3EE]">
                        {mode}
                      </p>
                    </button>
                  ))}
                </div>
              </div>

              {/* Clean Toggles */}
              <div className="rounded-2xl bg-white/[0.025] px-6 divide-y divide-white/[0.05]">
                <ChoiceRow
                  label="Hero Style"
                  desc="Edge-to-edge full-bleed canvas or inset rounded gallery frame."
                  options={['full', 'rounded'] as HeroStyle[]}
                  value={settings.heroStyle}
                  onSelect={(v) => onChange({ heroStyle: v })}
                />
                <ChoiceRow
                  label="Display Typography"
                  desc="Editorial serif contrast vs crisp minimal neo-grotesque."
                  options={['editorial', 'minimal'] as TypographyStyle[]}
                  value={settings.typographyStyle}
                  onSelect={(v) => onChange({ typographyStyle: v })}
                />
                <ToggleRow
                  label="35mm Film Grain Texture"
                  desc="Subtle 3% theatrical grain overlay for deep OLED richness."
                  checked={settings.filmGrain}
                  onToggle={() => onChange({ filmGrain: !settings.filmGrain })}
                />
                <ToggleRow
                  label="Dynamic Ambient Color Bleed"
                  desc="Pulls hero artwork mood smoothly into the obsidian void."
                  checked={settings.dynamicBg}
                  onToggle={() => onChange({ dynamicBg: !settings.dynamicBg })}
                />
                <ToggleRow
                  label="Hero Trailer Motion"
                  desc="Gentle Ken Burns cinematic drift while hovering on Home."
                  checked={settings.trailerMotion}
                  onToggle={() => onChange({ trailerMotion: !settings.trailerMotion })}
                />
                <ToggleRow
                  label="Continue Watching Titles & Badges"
                  desc="Show title labels below 16:9 resume stills."
                  checked={settings.cwShowTitle}
                  onToggle={() => onChange({ cwShowTitle: !settings.cwShowTitle, cwShowBadge: !settings.cwShowBadge })}
                />
              </div>
            </div>
          )}

          {section === 'addons' && (
            <div className="animate-fade-up">
              <AddonsView
                embedded
                installed={installedAddons}
                onInstall={onInstallAddon}
                onToggle={onToggleAddon}
                onRemove={onRemoveAddon}
                onSelectMedia={onSelectMedia}
                onPlayMedia={onPlayMedia}
              />
            </div>
          )}

          {section === 'playback' && (
            <div className="space-y-8 animate-fade-up">
              <div>
                <h3 className="mb-3.5 text-xs font-semibold tracking-[0.22em] text-zinc-400 uppercase">
                  Night Mode Dialogue Lift (DynamicsProcessing)
                </h3>
                <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                  {(['off', 'light', 'medium', 'strong'] as NightModeLevel[]).map((lvl) => {
                    const active = settings.nightMode === lvl;
                    const bars = eqHeights[lvl];
                    return (
                      <button
                        key={lvl}
                        onClick={() => onChange({ nightMode: lvl })}
                        className="rounded-2xl bg-white/[0.03] p-4 text-left transition"
                        style={{
                          boxShadow: active
                            ? 'inset 0 0 0 1.5px var(--mythos-accent)'
                            : 'inset 0 0 0 1px rgba(255,255,255,0.06)',
                        }}
                      >
                        <div className="flex h-10 items-end gap-1.5">
                          {bars.map((h, i) => (
                            <span
                              key={i}
                              className="flex-1 rounded-full transition-all duration-300"
                              style={{
                                height: `${h}%`,
                                backgroundColor: active ? 'var(--mythos-accent)' : 'rgba(255,255,255,0.22)',
                              }}
                            />
                          ))}
                        </div>
                        <p className="mt-3 text-xs font-semibold capitalize text-[#F5F3EE]">
                          {lvl === 'off' ? 'Off' : lvl === 'light' ? 'Light · +6 dB' : lvl === 'medium' ? 'Med · +10 dB' : 'Strong · +15 dB'}
                        </p>
                      </button>
                    );
                  })}
                </div>
              </div>

              <div className="rounded-2xl bg-white/[0.025] px-6 divide-y divide-white/[0.05]">
                <SliderRow
                  label="Volume Boost Ceiling"
                  value={settings.volumeBoostCap}
                  min={100}
                  max={200}
                  suffix="%"
                  onChange={(v) => onChange({ volumeBoostCap: v })}
                />
                <SliderRow
                  label="Watched Completion Threshold"
                  value={settings.watchedThreshold}
                  min={80}
                  max={99}
                  suffix="%"
                  onChange={(v) => onChange({ watchedThreshold: v })}
                />
                <ToggleRow
                  label="Swipe to Seek"
                  desc="Allow horizontal drag gestures inside the video player."
                  checked={settings.swipeToSeek}
                  onToggle={() => onChange({ swipeToSeek: !settings.swipeToSeek })}
                />
                <ToggleRow
                  label="Auto Picture-in-Picture"
                  desc="Shrink smoothly to floating 16:9 PiP window on home gesture."
                  checked={settings.autoPip}
                  onToggle={() => onChange({ autoPip: !settings.autoPip })}
                />
                <ToggleRow
                  label="Plain Player Controls"
                  desc="Strip translucent backing behind player icons for pure transparency."
                  checked={settings.plainControls}
                  onToggle={() => onChange({ plainControls: !settings.plainControls })}
                />
                <ToggleRow
                  label="Show Estimated End Time"
                  checked={settings.showEndTime}
                  onToggle={() => onChange({ showEndTime: !settings.showEndTime })}
                />
              </div>
            </div>
          )}

          {section === 'subtitles' && (
            <div className="space-y-8 animate-fade-up">
              {/* Live Subtitle Preview Stage */}
              <div className="relative overflow-hidden rounded-3xl">
                <img src="./assets/hero_kurokaze.jpg" alt="Subtitle preview" className="h-64 w-full object-cover" />
                <div className="absolute inset-0 bg-gradient-to-t from-black/70 via-transparent to-black/25" />
                <div className="absolute inset-x-0 bottom-8 flex flex-col items-center px-6 text-center">
                  {sub.perLine ? (
                    <div className="flex flex-col items-center gap-1">
                      <span
                        className="rounded px-2.5 py-0.5 font-medium text-white"
                        style={{
                          fontSize: `${sub.sizePx}px`,
                          backgroundColor: `rgba(0,0,0,${sub.opacity})`,
                          textShadow: `0 2px ${sub.blur * 3}px rgba(0,0,0,${sub.shadow})`,
                        }}
                      >
                        Every raindrop keeps a witness,
                      </span>
                      <span
                        className="rounded px-2.5 py-0.5 font-medium text-white"
                        style={{
                          fontSize: `${sub.sizePx}px`,
                          backgroundColor: `rgba(0,0,0,${sub.opacity})`,
                          textShadow: `0 2px ${sub.blur * 3}px rgba(0,0,0,${sub.shadow})`,
                        }}
                      >
                        even after midnight ends.
                      </span>
                    </div>
                  ) : (
                    <span
                      className="rounded-lg px-4 py-1.5 font-medium text-white"
                      style={{
                        fontSize: `${sub.sizePx}px`,
                        backgroundColor: `rgba(0,0,0,${sub.opacity})`,
                        textShadow: `0 2px ${sub.blur * 3}px rgba(0,0,0,${sub.shadow})`,
                      }}
                    >
                      Every raindrop keeps a witness,
                      <br />
                      even after midnight ends.
                    </span>
                  )}
                </div>
              </div>

              <div className="rounded-2xl bg-white/[0.025] px-6 divide-y divide-white/[0.05]">
                <ToggleRow
                  label="Background Per Line"
                  desc="Wrap each line tightly instead of drawing one wide box."
                  checked={sub.perLine}
                  onToggle={() => updateSub({ perLine: !sub.perLine })}
                />
                <SliderRow label="Font Size" value={sub.sizePx} min={14} max={32} suffix="px" onChange={(v) => updateSub({ sizePx: v })} />
                <SliderRow
                  label="Background Opacity"
                  value={Math.round(sub.opacity * 100)}
                  min={0}
                  max={100}
                  suffix="%"
                  onChange={(v) => updateSub({ opacity: v / 100 })}
                />
                <SliderRow
                  label="Outline Blur"
                  value={sub.blur}
                  min={0}
                  max={6}
                  suffix="px"
                  onChange={(v) => updateSub({ blur: v })}
                />
                <SliderRow
                  label="Drop Shadow Strength"
                  value={Math.round(sub.shadow * 100)}
                  min={0}
                  max={100}
                  suffix="%"
                  onChange={(v) => updateSub({ shadow: v / 100 })}
                />
              </div>
            </div>
          )}

          {section === 'livetv' && (
            <div className="rounded-2xl bg-white/[0.025] px-6 divide-y divide-white/[0.05] animate-fade-up">
              <ToggleRow
                label="Show Live TV in Navigation"
                desc="On Android, automatically reveals the Live tab once an M3U8 or Xtream source is added."
                checked={settings.showLiveTab}
                onToggle={() => onChange({ showLiveTab: !settings.showLiveTab })}
              />
              <div className="py-5">
                <p className="text-sm font-semibold text-[#F5F3EE]">Supported Standards</p>
                <p className="mt-1 text-xs leading-relaxed text-zinc-400">
                  RFC-style <code className="text-zinc-200">#EXTM3U / #EXTINF</code> playlists, Xtream Codes servers, and streaming <code className="text-zinc-200">XMLTV (.xml / .xml.gz)</code> schedules. DRM license-bypass directives are intentionally excluded.
                </p>
              </div>
            </div>
          )}

          {section === 'privacy' && (
            <div className="space-y-6 animate-fade-up">
              <div className="rounded-2xl bg-white/[0.025] px-6 divide-y divide-white/[0.05]">
                <ToggleRow
                  label="Private Viewing Mode"
                  desc="Suppress watch history, resume checkpoints, and tracker syncs."
                  checked={settings.privateViewing}
                  onToggle={() => onChange({ privateViewing: !settings.privateViewing })}
                />
                <div className="flex items-start gap-3 py-5">
                  <Sparkles className="mt-0.5 h-4 w-4 shrink-0" style={{ color: 'var(--mythos-accent)' }} />
                  <div>
                    <p className="text-sm font-semibold text-[#F5F3EE]">Zero-Telemetry Local Architecture</p>
                    <p className="mt-1 text-xs text-zinc-400">
                      No analytics SDKs, no cloud accounts, no crash beacons. Preferences stay in DataStore; watch history & profiles stay in local Room SQLite.
                    </p>
                  </div>
                </div>
              </div>
            </div>
          )}

          {section === 'launch' && (
            <div className="space-y-6 animate-fade-up">
              <div className="rounded-2xl bg-white/[0.025] p-6">
                <div className="flex items-center justify-between">
                  <span className="text-sm font-semibold text-[#F5F3EE]">Push & Trigger GitHub Actions APK Release</span>
                  <button
                    onClick={() => {
                      navigator.clipboard?.writeText(LAUNCH_CMD);
                      setCopied(true);
                      setTimeout(() => setCopied(false), 1800);
                    }}
                    className="mythos-glass inline-flex items-center gap-1.5 rounded-full px-3.5 py-1 text-[11px] font-semibold text-[#F5F3EE]"
                  >
                    {copied ? <Check className="h-3.5 w-3.5 text-emerald-400" /> : <Copy className="h-3.5 w-3.5" />}
                    {copied ? 'Copied' : 'Copy'}
                  </button>
                </div>
                <pre className="mt-4 overflow-x-auto rounded-xl bg-black/50 p-4 font-mono text-xs leading-relaxed text-zinc-300">
                  {LAUNCH_CMD}
                </pre>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

function ToggleRow({
  label,
  desc,
  checked,
  onToggle,
}: {
  label: string;
  desc?: string;
  checked: boolean;
  onToggle: () => void;
}) {
  return (
    <button onClick={onToggle} className="flex w-full items-center justify-between gap-4 py-4 text-left">
      <div>
        <p className="text-sm font-medium text-[#F5F3EE]">{label}</p>
        {desc && <p className="mt-0.5 text-xs text-zinc-500">{desc}</p>}
      </div>
      <span
        className="relative h-6 w-11 shrink-0 rounded-full transition-colors"
        style={{ backgroundColor: checked ? 'var(--mythos-accent)' : 'rgba(255,255,255,0.13)' }}
      >
        <span
          className={`absolute top-1 h-4 w-4 rounded-full bg-[#060608] transition-transform ${
            checked ? 'translate-x-6' : 'translate-x-1'
          }`}
        />
      </span>
    </button>
  );
}

function SliderRow({
  label,
  value,
  min,
  max,
  suffix,
  onChange,
}: {
  label: string;
  value: number;
  min: number;
  max: number;
  suffix: string;
  onChange: (v: number) => void;
}) {
  return (
    <div className="py-4">
      <div className="mb-2.5 flex items-center justify-between">
        <span className="text-sm font-medium text-[#F5F3EE]">{label}</span>
        <span className="font-mono text-xs font-semibold" style={{ color: 'var(--mythos-accent)' }}>
          {value}
          {suffix}
        </span>
      </div>
      <input
        type="range"
        min={min}
        max={max}
        value={value}
        onChange={(e) => onChange(Number(e.target.value))}
        className="w-full"
      />
    </div>
  );
}

function ChoiceRow<T extends string>({
  label,
  desc,
  options,
  value,
  onSelect,
}: {
  label: string;
  desc?: string;
  options: T[];
  value: T;
  onSelect: (v: T) => void;
}) {
  return (
    <div className="flex flex-wrap items-center justify-between gap-3 py-4">
      <div>
        <p className="text-sm font-medium text-[#F5F3EE]">{label}</p>
        {desc && <p className="mt-0.5 text-xs text-zinc-500">{desc}</p>}
      </div>
      <div className="flex gap-1 rounded-full bg-white/[0.05] p-1">
        {options.map((opt) => (
          <button
            key={opt}
            onClick={() => onSelect(opt)}
            className={`rounded-full px-3.5 py-1 text-xs font-medium capitalize transition ${
              value === opt ? 'text-[#060608] font-semibold' : 'text-zinc-400 hover:text-white'
            }`}
            style={value === opt ? { backgroundColor: 'var(--mythos-accent)' } : undefined}
          >
            {opt}
          </button>
        ))}
      </div>
    </div>
  );
}
