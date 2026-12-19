import { CheckCircle2 } from 'lucide-react';
import { useState } from 'react';
import { ACCENT_THEMES } from '../data/catalog';
import type { AppSettings, GlassMode, HeroStyle } from '../types';

interface SettingsViewProps {
  settings: AppSettings;
  onChange: (patch: Partial<AppSettings>) => void;
}

export function SettingsView({ settings, onChange }: SettingsViewProps) {
  const [manifestUrl, setManifestUrl] = useState('https://example.org/open-archive/manifest.json');
  const [manifestStatus, setManifestStatus] = useState<string | null>(null);

  const validateManifest = () => {
    if (!manifestUrl.startsWith('https://')) {
      setManifestStatus('Rejected: MYTHOS Addon Spec v1.0 requires HTTPS.');
      return;
    }
    if (!manifestUrl.endsWith('.json')) {
      setManifestStatus('Rejected: Endpoint must return a JSON manifest descriptor.');
      return;
    }
    setManifestStatus('Valid HTTPS declarative manifest endpoint (sandboxed — zero code execution).');
  };

  return (
    <div className="min-h-screen max-w-3xl px-6 pb-32 pt-24 sm:px-12 lg:px-16">
      <h1 className="text-3xl font-black tracking-[-0.03em] text-white sm:text-4xl">Settings</h1>
      <p className="mt-1 text-sm text-zinc-500">Every toggle live-updates MYTHOS across this preview.</p>

      {/* Appearance */}
      <Section title="Appearance & Zero-Box Surface">
        <div className="py-3">
          <p className="mb-3 text-sm font-semibold text-white">Accent Theme</p>
          <div className="flex flex-wrap gap-2.5">
            {ACCENT_THEMES.map((t) => (
              <button
                key={t.id}
                onClick={() => onChange({ accentId: t.id })}
                className={`flex items-center gap-2 rounded-full px-3.5 py-1.5 text-xs font-medium transition ${
                  settings.accentId === t.id ? 'bg-white/15 text-white' : 'bg-white/[0.04] text-zinc-400'
                }`}
              >
                <span className="h-2.5 w-2.5 rounded-full" style={{ backgroundColor: t.primary }} />
                {t.label}
              </button>
            ))}
          </div>
        </div>

        <ChoiceRow
          label="Glass UI Intensity"
          options={['off', 'dark', 'balanced', 'vivid'] as GlassMode[]}
          value={settings.glassMode}
          onSelect={(v) => onChange({ glassMode: v })}
        />
        <ChoiceRow
          label="Hero Style"
          options={['full', 'rounded'] as HeroStyle[]}
          value={settings.heroStyle}
          onSelect={(v) => onChange({ heroStyle: v })}
        />
        <ToggleRow
          label="Dynamic Hero Ambient Color"
          desc="Bleed active hero artwork color softly into the OLED void."
          checked={settings.dynamicBg}
          onToggle={() => onChange({ dynamicBg: !settings.dynamicBg })}
        />
        <ToggleRow
          label="Catalog Accent Underline"
          desc="Show subtle accent hairline beneath rail headings."
          checked={settings.catalogUnderline}
          onToggle={() => onChange({ catalogUnderline: !settings.catalogUnderline })}
        />
        <ToggleRow
          label="Hero Trailer Motion"
          desc="Smooth ambient Ken Burns preview loop on hero artwork."
          checked={settings.trailerMotion}
          onToggle={() => onChange({ trailerMotion: !settings.trailerMotion })}
        />
        <ToggleRow
          label="Continue Watching Titles"
          checked={settings.cwShowTitle}
          onToggle={() => onChange({ cwShowTitle: !settings.cwShowTitle })}
        />
        <ToggleRow
          label="Continue Watching Status Badges"
          checked={settings.cwShowBadge}
          onToggle={() => onChange({ cwShowBadge: !settings.cwShowBadge })}
        />
      </Section>

      {/* Playback */}
      <Section title="Playback & Privacy">
        <div className="py-3">
          <div className="flex justify-between text-sm">
            <span className="font-semibold text-white">Watched Threshold</span>
            <span className="font-bold" style={{ color: 'var(--mythos-accent)' }}>
              {settings.watchedThreshold}%
            </span>
          </div>
          <input
            type="range"
            min={80}
            max={99}
            value={settings.watchedThreshold}
            onChange={(e) => onChange({ watchedThreshold: Number(e.target.value) })}
            className="mt-2 w-full"
          />
        </div>
        <ToggleRow
          label="Show Live TV Tab in Dock"
          desc="Auto-hidden when no M3U/Xtream source is configured."
          checked={settings.showLiveTab}
          onToggle={() => onChange({ showLiveTab: !settings.showLiveTab })}
        />
        <ToggleRow
          label="Plain Player Controls"
          desc="Hide translucent glass backdrops behind player icons."
          checked={settings.plainControls}
          onToggle={() => onChange({ plainControls: !settings.plainControls })}
        />
        <ToggleRow
          label="Show End Time on Scrubber"
          checked={settings.showEndTime}
          onToggle={() => onChange({ showEndTime: !settings.showEndTime })}
        />
        <ToggleRow
          label="Private Viewing"
          desc="Suppress watch progress updates & tracker sync."
          checked={settings.privateViewing}
          onToggle={() => onChange({ privateViewing: !settings.privateViewing })}
        />
      </Section>

      {/* BYO Sources */}
      <Section title="BYO Addon Manifest Validator">
        <div className="py-3">
          <p className="mb-2 text-xs text-zinc-400">
            Test MYTHOS v1.0 declarative HTTPS JSON manifest rules (`docs/PLUGIN_SPEC.md`).
          </p>
          <div className="flex flex-col gap-2 sm:flex-row">
            <input
              value={manifestUrl}
              onChange={(e) => setManifestUrl(e.target.value)}
              className="flex-1 rounded-full bg-white/[0.06] px-4 py-2 text-xs text-white outline-none"
            />
            <button
              onClick={validateManifest}
              className="rounded-full bg-white px-5 py-2 text-xs font-bold text-black hover:bg-zinc-200"
            >
              Validate
            </button>
          </div>
          {manifestStatus && (
            <p className="mt-2 flex items-center gap-1.5 text-xs text-emerald-400">
              <CheckCircle2 className="h-3.5 w-3.5 shrink-0" />
              {manifestStatus}
            </p>
          )}
        </div>
      </Section>
    </div>
  );
}

function Section({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <div className="mt-10">
      <h2
        className="mb-2 text-[11px] font-bold tracking-[0.22em] uppercase"
        style={{ color: 'var(--mythos-accent)' }}
      >
        {title}
      </h2>
      <div className="divide-y divide-white/[0.05]">{children}</div>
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
    <button onClick={onToggle} className="flex w-full items-center justify-between gap-4 py-3.5 text-left">
      <div>
        <p className="text-sm font-semibold text-white">{label}</p>
        {desc && <p className="text-xs text-zinc-500">{desc}</p>}
      </div>
      <span
        className="relative h-6 w-11 shrink-0 rounded-full transition-colors"
        style={{ backgroundColor: checked ? 'var(--mythos-accent)' : 'rgba(255,255,255,0.12)' }}
      >
        <span
          className={`absolute top-1 h-4 w-4 rounded-full bg-white transition-transform ${
            checked ? 'translate-x-6' : 'translate-x-1'
          }`}
        />
      </span>
    </button>
  );
}

function ChoiceRow<T extends string>({
  label,
  options,
  value,
  onSelect,
}: {
  label: string;
  options: T[];
  value: T;
  onSelect: (v: T) => void;
}) {
  return (
    <div className="flex flex-wrap items-center justify-between gap-3 py-3.5">
      <span className="text-sm font-semibold text-white">{label}</span>
      <div className="flex gap-1.5">
        {options.map((opt) => (
          <button
            key={opt}
            onClick={() => onSelect(opt)}
            className={`rounded-full px-3 py-1 text-xs capitalize transition ${
              value === opt ? 'text-white font-semibold' : 'bg-white/[0.06] text-zinc-400'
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
