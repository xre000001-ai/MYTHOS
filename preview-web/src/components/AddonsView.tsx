import {
  AlertTriangle,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  ExternalLink,
  Loader2,
  Plus,
  Puzzle,
  ShieldAlert,
  Subtitles,
  Trash2,
  X,
  XCircle,
} from 'lucide-react';
import { useState } from 'react';
import { VERIFIED_STREMIO_PRESETS } from '../data/stremioVerified';
import { BUILTIN_ADDON_URL, testAndLoadAddon } from '../engine/addonRunner';
import type { AddonTestStep, InstalledAddon, MediaItem } from '../types';

interface AddonsViewProps {
  installed: InstalledAddon[];
  onInstall: (addon: InstalledAddon) => void;
  onToggle: (id: string) => void;
  onRemove: (id: string) => void;
  onSelectMedia: (item: MediaItem) => void;
  onPlayMedia: (item: MediaItem) => void;
  embedded?: boolean;
}

export function AddonsView({
  installed,
  onInstall,
  onToggle,
  onRemove,
  onSelectMedia,
  embedded = false,
}: AddonsViewProps) {
  const [section, setSection] = useState<'directory' | 'installed'>('directory');
  const [modalOpen, setModalOpen] = useState(false);
  const [urlInput, setUrlInput] = useState('https://v3-cinemeta.strem.io/manifest.json');
  const [runningUrl, setRunningUrl] = useState<string | null>(null);
  const [steps, setSteps] = useState<AddonTestStep[]>([]);
  const [expandedPayload, setExpandedPayload] = useState<number | null>(null);

  const installUrl = async (targetUrl: string, openModal = false) => {
    setUrlInput(targetUrl);
    if (openModal) setModalOpen(true);
    setRunningUrl(targetUrl);
    setSteps([]);
    setExpandedPayload(null);
    await new Promise((r) => setTimeout(r, 150));
    const result = await testAndLoadAddon(targetUrl);
    setSteps(result.steps);
    if (result.addon) {
      onInstall(result.addon);
    }
    setRunningUrl(null);
  };

  const installedUrls = new Set(installed.map((a) => a.manifestUrl));

  return (
    <div className={embedded ? '' : 'mx-auto min-h-screen max-w-[1440px] px-6 pb-28 pt-24 sm:px-12 lg:px-16'}>
      {!embedded && (
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <h1 className="text-3xl font-semibold tracking-[-0.03em] text-[#F5F3EE] sm:text-4xl">Addons</h1>
            <p className="mt-1 text-sm text-zinc-500">
              Official catalogs, legal watch links, public-domain libraries & subtitles
            </p>
          </div>
          <button
            onClick={() => {
              setSteps([]);
              setModalOpen(true);
            }}
            className="inline-flex items-center gap-2 rounded-full px-5 py-2.5 text-xs font-semibold text-[#06070A] transition hover:brightness-110"
            style={{ backgroundColor: 'var(--mythos-accent)' }}
          >
            <Plus className="h-4 w-4" />
            Add Manifest URL
          </button>
        </div>
      )}

      {/* Clean Toggle Tabs */}
      <div className="mt-7 flex items-center gap-2">
        <button
          onClick={() => setSection('directory')}
          className={`rounded-full px-4 py-2 text-xs font-medium transition ${
            section === 'directory' ? 'bg-[#F5F3EE] font-semibold text-[#06070A]' : 'bg-white/[0.05] text-zinc-400 hover:text-white'
          }`}
        >
          Directory ({VERIFIED_STREMIO_PRESETS.length})
        </button>
        <button
          onClick={() => setSection('installed')}
          className={`rounded-full px-4 py-2 text-xs font-medium transition ${
            section === 'installed' ? 'bg-[#F5F3EE] font-semibold text-[#06070A]' : 'bg-white/[0.05] text-zinc-400 hover:text-white'
          }`}
        >
          Installed ({installed.length})
        </button>
        {embedded && (
          <button
            onClick={() => {
              setSteps([]);
              setModalOpen(true);
            }}
            className="ml-auto inline-flex items-center gap-1.5 rounded-full bg-white/[0.08] px-3.5 py-2 text-xs font-medium text-white hover:bg-white/15"
          >
            <Plus className="h-3.5 w-3.5" />
            Custom URL
          </button>
        )}
      </div>

      {/* DIRECTORY TAB */}
      {section === 'directory' && (
        <div className="mt-6 grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-3">
          {VERIFIED_STREMIO_PRESETS.map((preset) => {
            const added = installedUrls.has(preset.manifestUrl);
            const busy = runningUrl === preset.manifestUrl;
            return (
              <div
                key={preset.key}
                className="flex flex-col justify-between rounded-2xl bg-white/[0.03] p-5 transition hover:bg-white/[0.055]"
              >
                <div>
                  <div className="flex items-start justify-between gap-3">
                    <div className="flex items-center gap-3">
                      <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-white/[0.06]">
                        <Puzzle className="h-5 w-5" style={{ color: 'var(--mythos-accent)' }} />
                      </div>
                      <div>
                        <h3 className="text-sm font-semibold text-[#F5F3EE]">{preset.name}</h3>
                        <p className="text-[11px] text-zinc-500">{preset.category}</p>
                      </div>
                    </div>
                    {added && <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-400" />}
                  </div>
                  <p className="mt-3 text-xs leading-relaxed text-zinc-400">{preset.summary}</p>
                </div>

                <div className="mt-5 flex items-center gap-2">
                  <button
                    onClick={() => installUrl(preset.manifestUrl, false)}
                    disabled={Boolean(runningUrl)}
                    className="inline-flex flex-1 items-center justify-center gap-2 rounded-full py-2 text-xs font-semibold transition disabled:opacity-50"
                    style={
                      added
                        ? { backgroundColor: 'rgba(255,255,255,0.08)', color: '#F5F3EE' }
                        : { backgroundColor: 'var(--mythos-accent)', color: '#06070A' }
                    }
                  >
                    {busy ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : null}
                    {busy ? 'Installing...' : added ? 'Installed' : 'Install'}
                  </button>
                  <button
                    onClick={() => installUrl(preset.manifestUrl, true)}
                    className="rounded-full bg-white/[0.06] px-3.5 py-2 text-[11px] font-medium text-zinc-300 hover:bg-white/15 hover:text-white"
                  >
                    Inspect
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* INSTALLED TAB */}
      {section === 'installed' && (
        <div className="mt-6 space-y-4">
          {installed.length === 0 ? (
            <div className="rounded-2xl bg-white/[0.02] px-6 py-14 text-center">
              <Puzzle className="mx-auto h-7 w-7 text-zinc-600" />
              <p className="mt-3 text-sm text-zinc-300">No addons installed</p>
              <button
                onClick={() => setSection('directory')}
                className="mt-3 text-xs font-medium underline"
                style={{ color: 'var(--mythos-accent)' }}
              >
                Browse Verified Directory
              </button>
            </div>
          ) : (
            installed.map((addon) => (
              <div key={addon.id} className="rounded-2xl bg-white/[0.03] p-5">
                <div className="flex flex-wrap items-center justify-between gap-4">
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <h4 className="text-sm font-semibold text-[#F5F3EE]">{addon.name}</h4>
                      <span className="font-mono text-[10px] text-zinc-500">v{addon.version}</span>
                      <span className="rounded-full bg-white/[0.06] px-2 py-0.5 text-[10px] text-zinc-400">
                        {addon.sourceMode === 'live'
                          ? 'Live'
                          : addon.sourceMode === 'snapshot'
                            ? 'Snapshot'
                            : 'Local'}
                      </span>
                    </div>
                    <p className="mt-1 truncate text-xs text-zinc-500">{addon.description}</p>
                  </div>

                  <div className="flex items-center gap-2">
                    <button
                      onClick={() => onToggle(addon.id)}
                      className="relative h-6 w-11 rounded-full transition-colors"
                      style={{ backgroundColor: addon.enabled ? 'var(--mythos-accent)' : 'rgba(255,255,255,0.14)' }}
                    >
                      <span
                        className={`block h-4 w-4 rounded-full bg-[#06070A] transition-transform ${
                          addon.enabled ? 'translate-x-6' : 'translate-x-1'
                        }`}
                      />
                    </button>
                    <button
                      onClick={() => onRemove(addon.id)}
                      className="rounded-full p-2 text-zinc-500 transition hover:bg-white/10 hover:text-rose-400"
                      title="Uninstall"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>

                {addon.enabled && addon.catalogItems.length > 0 && (
                  <div className="mt-4 flex gap-3 overflow-x-auto pb-1 no-scrollbar">
                    {addon.catalogItems.map((item) => (
                      <button
                        key={item.id}
                        onClick={() => onSelectMedia(item)}
                        className="group w-28 shrink-0 text-left"
                      >
                        <img
                          src={item.posterUrl}
                          alt={item.title}
                          onError={(e) => {
                            (e.currentTarget as HTMLImageElement).src = './assets/poster_orbit.jpg';
                          }}
                          className="aspect-[2/3] w-full rounded-lg object-cover transition group-hover:opacity-90"
                        />
                        <p className="mt-1.5 truncate text-[11px] font-medium text-zinc-300 group-hover:text-white">
                          {item.title}
                        </p>
                      </button>
                    ))}
                  </div>
                )}

                {addon.enabled && addon.externalLinks.length > 0 && (
                  <div className="mt-4 flex flex-wrap gap-2">
                    {addon.externalLinks.map((lnk) => (
                      <a
                        key={lnk.externalUrl}
                        href={lnk.externalUrl}
                        target="_blank"
                        rel="noreferrer"
                        className="inline-flex items-center gap-1.5 rounded-full bg-white/[0.06] px-3.5 py-1.5 text-xs text-zinc-200 hover:bg-white/15"
                      >
                        <ExternalLink className="h-3 w-3" style={{ color: 'var(--mythos-accent)' }} />
                        {lnk.name} · {lnk.title}
                      </a>
                    ))}
                  </div>
                )}

                {addon.enabled && addon.p2pSkipped.length > 0 && (
                  <div className="mt-4 flex items-center gap-2.5 rounded-xl bg-amber-500/10 px-3.5 py-2.5 text-xs text-amber-200">
                    <ShieldAlert className="h-4 w-4 shrink-0 text-amber-400" />
                    <span>Torrent/P2P source safely skipped — direct HTTP/HLS & local files only.</span>
                  </div>
                )}

                {addon.enabled && addon.subtitles.length > 0 && (
                  <div className="mt-4 flex flex-wrap gap-2">
                    {addon.subtitles.slice(0, 4).map((sub) => (
                      <span
                        key={sub.id}
                        className="inline-flex items-center gap-1.5 rounded-full bg-white/[0.05] px-3 py-1 font-mono text-[10px] text-zinc-300"
                      >
                        <Subtitles className="h-3 w-3" style={{ color: 'var(--mythos-accent)' }} />
                        {sub.lang.toUpperCase()} · {sub.fileName}
                      </span>
                    ))}
                  </div>
                )}
              </div>
            ))
          )}
        </div>
      )}

      {/* Clean Modal Manifest Installer & Diagnostic Inspector */}
      {modalOpen && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-md"
          onClick={() => setModalOpen(false)}
        >
          <div
            className="w-full max-w-xl overflow-hidden rounded-3xl bg-[#0D0F14] shadow-2xl ring-1 ring-white/[0.08]"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between border-b border-white/[0.06] px-6 py-4">
              <h3 className="text-base font-semibold text-[#F5F3EE]">Add Manifest URL</h3>
              <button
                onClick={() => setModalOpen(false)}
                className="rounded-full p-1.5 text-zinc-400 hover:bg-white/10 hover:text-white"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="p-6">
              <div className="flex gap-2">
                <input
                  value={urlInput}
                  onChange={(e) => setUrlInput(e.target.value)}
                  placeholder="https://example.com/manifest.json"
                  className="flex-1 rounded-full bg-white/[0.06] px-4 py-2.5 font-mono text-xs text-white outline-none placeholder-zinc-500"
                />
                <button
                  onClick={() => installUrl(urlInput, true)}
                  disabled={Boolean(runningUrl)}
                  className="rounded-full px-5 py-2.5 text-xs font-semibold text-[#06070A] disabled:opacity-50"
                  style={{ backgroundColor: 'var(--mythos-accent)' }}
                >
                  {runningUrl ? 'Testing...' : 'Verify'}
                </button>
              </div>
              <button
                onClick={() => installUrl(BUILTIN_ADDON_URL, true)}
                className="mt-3 text-[11px] text-zinc-500 underline hover:text-zinc-300"
              >
                Test Open Archive HLS fixture
              </button>

              {steps.length > 0 && (
                <div className="mt-5 max-h-72 space-y-2.5 overflow-y-auto border-t border-white/[0.06] pt-4">
                  {steps.map((s, idx) => (
                    <div key={s.label} className="rounded-xl bg-white/[0.03] p-3">
                      <div className="flex items-start justify-between gap-2">
                        <div className="flex items-start gap-2.5">
                          {s.status === 'pass' ? (
                            <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-400" />
                          ) : s.status === 'warn' ? (
                            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-400" />
                          ) : (
                            <XCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-400" />
                          )}
                          <div>
                            <p className="text-xs font-semibold text-[#F5F3EE]">{s.label}</p>
                            <p className="mt-0.5 text-[11px] text-zinc-400">{s.detail}</p>
                          </div>
                        </div>
                        {s.payload && (
                          <button
                            onClick={() => setExpandedPayload(expandedPayload === idx ? null : idx)}
                            className="inline-flex items-center gap-0.5 rounded bg-white/[0.06] px-2 py-0.5 text-[10px] text-zinc-300"
                          >
                            JSON
                            {expandedPayload === idx ? <ChevronUp className="h-3 w-3" /> : <ChevronDown className="h-3 w-3" />}
                          </button>
                        )}
                      </div>
                      {expandedPayload === idx && s.payload && (
                        <pre className="mt-2.5 max-h-40 overflow-auto rounded-lg bg-black/50 p-3 font-mono text-[10px] text-zinc-300">
                          {s.payload}
                        </pre>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
