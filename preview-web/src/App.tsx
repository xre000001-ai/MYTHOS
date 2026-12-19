import { Monitor, Smartphone } from 'lucide-react';
import { useEffect, useState } from 'react';
import { ACCENT_THEMES, ALL_MEDIA, HERO_ITEMS } from './data/catalog';
import { ArchitectureView } from './components/ArchitectureView';
import { DetailsOverlay } from './components/DetailsOverlay';
import { DiscoverView } from './components/DiscoverView';
import { FloatingDock } from './components/FloatingDock';
import { HeroCarousel } from './components/HeroCarousel';
import { LibraryView } from './components/LibraryView';
import { LiveTvView } from './components/LiveTvView';
import { MediaRail } from './components/MediaRail';
import { PlayerOverlay } from './components/PlayerOverlay';
import { SettingsView } from './components/SettingsView';
import type { AppSettings, MediaItem, RouteTab } from './types';

export default function App() {
  const [tab, setTab] = useState<RouteTab>('home');
  const [selectedItem, setSelectedItem] = useState<MediaItem | null>(null);
  const [playingItem, setPlayingItem] = useState<{ item: MediaItem; label?: string } | null>(null);
  const [savedIds, setSavedIds] = useState<Set<string>>(new Set(['solstice', 'kurokaze', 'drift']));
  const [settings, setSettings] = useState<AppSettings>({
    accentId: 'crimson',
    glassMode: 'balanced',
    heroStyle: 'full',
    dynamicBg: true,
    catalogUnderline: false,
    trailerMotion: true,
    cwShowTitle: true,
    cwShowBadge: true,
    showLiveTab: true,
    watchedThreshold: 90,
    privateViewing: false,
    swipeToSeek: true,
    nightMode: 'off',
    plainControls: false,
    showEndTime: true,
    phonePreview: false,
  });

  // Apply live CSS tokens for Accent Theme & Glass UI intensity
  useEffect(() => {
    const theme = ACCENT_THEMES.find((t) => t.id === settings.accentId) ?? ACCENT_THEMES[0];
    const root = document.documentElement;
    root.style.setProperty('--mythos-accent', theme.primary);
    root.style.setProperty('--mythos-accent-deep', theme.deep);
    const glassMap = {
      off: ['rgba(10,11,16,0.95)', '0px'],
      dark: ['rgba(10,11,16,0.78)', '16px'],
      balanced: ['rgba(14,16,22,0.56)', '24px'],
      vivid: ['rgba(26,28,38,0.36)', '34px'],
    } as const;
    root.style.setProperty('--mythos-glass-bg', glassMap[settings.glassMode][0]);
    root.style.setProperty('--mythos-glass-blur', glassMap[settings.glassMode][1]);
  }, [settings.accentId, settings.glassMode]);

  const toggleSave = (id: string) => {
    setSavedIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  };

  const continueWatching = ALL_MEDIA.filter((m) => m.resumeProgress > 0);
  // Deduplicate poster URLs within horizontal rails so every poster feels bespoke
  const uniquePosters = (list: MediaItem[]) => {
    const seen = new Set<string>();
    return list.filter((m) => {
      if (seen.has(m.posterUrl)) return false;
      seen.add(m.posterUrl);
      return true;
    });
  };
  const topRanked = uniquePosters(ALL_MEDIA.slice(3).concat(ALL_MEDIA.slice(0, 3))).slice(0, 6);
  const sciFiNoir = uniquePosters(ALL_MEDIA.filter((m) => m.genres.some((g) => g === 'Sci-Fi' || g === 'Noir' || g === 'Mystery')));

  const appSurface = (
    <div className="relative min-h-screen w-full bg-[#060608] text-[#F5F7FA]">
      {/* Minimal frameless top bar */}
      <header
        className={`pointer-events-none fixed inset-x-0 top-0 z-30 flex items-center justify-between py-4 ${
          settings.phonePreview ? 'px-5' : 'px-6 sm:px-12 lg:px-16'
        }`}
      >
        <button
          onClick={() => setTab('home')}
          className="pointer-events-auto flex items-center gap-2.5"
        >
          <img
            src="./assets/mythos_icon.jpg"
            alt="MYTHOS"
            className="h-7 w-7 rounded-md object-cover"
          />
          <span className="text-[15px] font-black tracking-[0.28em] text-white">MYTHOS</span>
        </button>

        <div className="pointer-events-auto flex items-center gap-2">
          <button
            onClick={() => setSettings((s) => ({ ...s, phonePreview: !s.phonePreview }))}
            className="mythos-glass hidden items-center gap-1.5 rounded-full px-3.5 py-1.5 text-[11px] font-semibold text-zinc-200 transition hover:text-white md:flex"
            title="Toggle Android phone preview frame"
          >
            {settings.phonePreview ? <Monitor className="h-3.5 w-3.5" /> : <Smartphone className="h-3.5 w-3.5" />}
            {settings.phonePreview ? 'Theater' : 'Mobile'}
          </button>
        </div>
      </header>

      {/* Active Route */}
      <main>
        {tab === 'home' && (
          <div className="pb-32">
            <HeroCarousel
              items={HERO_ITEMS}
              settings={settings}
              isPhone={settings.phonePreview}
              onPlay={(item) => setPlayingItem({ item })}
              onDetails={(item) => setSelectedItem(item)}
            />

            <div className="-mt-4 space-y-12">
              <MediaRail
                title="Continue Watching"
                items={continueWatching}
                variant="continue"
                accentUnderline={settings.catalogUnderline}
                showCwTitle={settings.cwShowTitle}
                showCwBadge={settings.cwShowBadge}
                onSelect={(item) => setSelectedItem(item)}
                onPlay={(item) => setPlayingItem({ item })}
              />

              <MediaRail
                title="Top Ranked This Week"
                items={topRanked}
                variant="ranked"
                accentUnderline={settings.catalogUnderline}
                showCwTitle={settings.cwShowTitle}
                showCwBadge={settings.cwShowBadge}
                onSelect={(item) => setSelectedItem(item)}
                onPlay={(item) => setPlayingItem({ item })}
              />

              <MediaRail
                title="Sci-Fi & Nocturnal Noir"
                items={sciFiNoir}
                variant="poster"
                accentUnderline={settings.catalogUnderline}
                showCwTitle={settings.cwShowTitle}
                showCwBadge={settings.cwShowBadge}
                onSelect={(item) => setSelectedItem(item)}
                onPlay={(item) => setPlayingItem({ item })}
              />

              <MediaRail
                title="Visual Archive"
                items={uniquePosters([...ALL_MEDIA].reverse())}
                variant="poster"
                accentUnderline={settings.catalogUnderline}
                showCwTitle={settings.cwShowTitle}
                showCwBadge={settings.cwShowBadge}
                onSelect={(item) => setSelectedItem(item)}
                onPlay={(item) => setPlayingItem({ item })}
              />
            </div>
          </div>
        )}

        {tab === 'discover' && <DiscoverView onSelect={(item) => setSelectedItem(item)} />}
        {tab === 'livetv' && (
          <LiveTvView onPlayChannel={(item, label) => setPlayingItem({ item, label })} />
        )}
        {tab === 'library' && (
          <LibraryView savedIds={savedIds} onSelect={(item) => setSelectedItem(item)} />
        )}
        {tab === 'architecture' && <ArchitectureView />}
        {tab === 'settings' && (
          <SettingsView
            settings={settings}
            onChange={(patch) => setSettings((s) => ({ ...s, ...patch }))}
          />
        )}
      </main>

      {/* Floating Borderless Glass Pill Dock */}
      {!selectedItem && !playingItem && (
        <FloatingDock active={tab} showLiveTab={settings.showLiveTab} onSelect={setTab} />
      )}

      {/* Details & Smart Stream Ranker Overlay */}
      {selectedItem && (
        <DetailsOverlay
          item={selectedItem}
          isSaved={savedIds.has(selectedItem.id)}
          onToggleSave={() => toggleSave(selectedItem.id)}
          onClose={() => setSelectedItem(null)}
          onPlay={(label) => {
            setPlayingItem({ item: selectedItem, label });
            setSelectedItem(null);
          }}
        />
      )}

      {/* Live Video / Audio DSP / Subtitle Styler Player */}
      {playingItem && (
        <PlayerOverlay
          item={playingItem.item}
          streamLabel={playingItem.label}
          settings={settings}
          onUpdateNightMode={(nightMode) => setSettings((s) => ({ ...s, nightMode }))}
          onTogglePrivate={() => setSettings((s) => ({ ...s, privateViewing: !s.privateViewing }))}
          onClose={() => setPlayingItem(null)}
        />
      )}
    </div>
  );

  if (settings.phonePreview) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-[#020203] p-6">
        <div className="relative h-[844px] w-[390px] overflow-hidden rounded-[44px] bg-[#060608] shadow-[0_30px_120px_rgba(229,9,20,0.14)] ring-1 ring-white/10 [transform:translateZ(0)]">
          <div className="h-full w-full overflow-y-auto overflow-x-hidden no-scrollbar">
            {appSurface}
          </div>
        </div>
      </div>
    );
  }

  return appSurface;
}
