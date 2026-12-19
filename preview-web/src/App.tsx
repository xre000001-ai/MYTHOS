import { Monitor, Play, Search, Smartphone } from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import { AddonsView } from './components/AddonsView';
import { DetailsOverlay } from './components/DetailsOverlay';
import { DiscoverView } from './components/DiscoverView';
import { FloatingDock } from './components/FloatingDock';
import { HeroCarousel } from './components/HeroCarousel';
import { LibraryView } from './components/LibraryView';
import { LiveTvView } from './components/LiveTvView';
import { MediaRail } from './components/MediaRail';
import { PlayerOverlay } from './components/PlayerOverlay';
import { SearchOverlay } from './components/SearchOverlay';
import { SettingsView } from './components/SettingsView';
import { ACCENT_THEMES, ALL_MEDIA, HERO_ITEMS, INITIAL_DOWNLOADS } from './data/catalog';
import { VERIFIED_STREMIO_PRESETS } from './data/stremioVerified';
import { BUILTIN_ADDON_URL, testAndLoadAddon } from './engine/addonRunner';
import type { AppSettings, DownloadItem, InstalledAddon, MediaItem, RouteTab } from './types';

const HOME_FILTERS = ['All', 'Movie', 'Series', 'Anime', 'Documentary'] as const;

export default function App() {
  const [tab, setTab] = useState<RouteTab>('home');
  const [homeFilter, setHomeFilter] = useState<(typeof HOME_FILTERS)[number]>('All');
  const [selectedItem, setSelectedItem] = useState<MediaItem | null>(null);
  const [playingItem, setPlayingItem] = useState<{ item: MediaItem; label?: string } | null>(null);
  const [searchOpen, setSearchOpen] = useState(false);
  const [savedIds, setSavedIds] = useState<Set<string>>(new Set(['solstice', 'kurokaze', 'drift', 'orbit']));
  const [watchedIds, setWatchedIds] = useState<Set<string>>(new Set(['cinder']));
  const [hiddenCwIds, setHiddenCwIds] = useState<Set<string>>(new Set());
  const [downloads, setDownloads] = useState<DownloadItem[]>(INITIAL_DOWNLOADS);
  const [addons, setAddons] = useState<InstalledAddon[]>([]);
  const [scrolled, setScrolled] = useState(false);
  const [toast, setToast] = useState<string | null>(null);

  const [settings, setSettings] = useState<AppSettings>({
    accentId: 'champagne',
    glassMode: 'balanced',
    heroStyle: 'full',
    typographyStyle: 'editorial',
    filmGrain: true,
    dynamicBg: true,
    catalogUnderline: false,
    trailerMotion: true,
    cwShowTitle: true,
    cwShowBadge: true,
    showLiveTab: true,
    watchedThreshold: 90,
    privateViewing: false,
    swipeToSeek: true,
    autoPip: true,
    volumeBoostCap: 200,
    nightMode: 'off',
    plainControls: false,
    showEndTime: true,
    phonePreview: false,
    subtitles: {
      sizePx: 20,
      opacity: 0.45,
      perLine: true,
      shadow: 0.72,
      blur: 2,
    },
  });

  const showToast = (msg: string) => {
    setToast(msg);
  };

  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => setToast(null), 2600);
    return () => clearTimeout(t);
  }, [toast]);

  // Simulate live offline download progress tick
  useEffect(() => {
    const id = setInterval(() => {
      setDownloads((prev) =>
        prev.map((d) => {
          if (d.status !== 'downloading') return d;
          const next = Math.min(100, d.progress + 3.5);
          return { ...d, progress: next, status: next >= 100 ? 'completed' : 'downloading' };
        })
      );
    }, 1400);
    return () => clearInterval(id);
  }, []);

  // Scroll detection for smooth frosted header transition
  useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > 40);
    window.addEventListener('scroll', onScroll, { passive: true });
    onScroll();
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  // Cmd/Ctrl+K global instant search shortcut
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setSearchOpen((v) => !v);
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, []);

  // Auto-load Cinemeta catalog + Open Archive HLS addon silently on boot
  useEffect(() => {
    let active = true;
    const cinemetaUrl = VERIFIED_STREMIO_PRESETS[0].manifestUrl;
    Promise.all([testAndLoadAddon(cinemetaUrl), testAndLoadAddon(BUILTIN_ADDON_URL)]).then(
      ([cinRes, openRes]) => {
        if (!active) return;
        setAddons([cinRes.addon, openRes.addon].filter(Boolean) as InstalledAddon[]);
      }
    );
    return () => {
      active = false;
    };
  }, []);

  // Live CSS tokens
  useEffect(() => {
    const theme = ACCENT_THEMES.find((t) => t.id === settings.accentId) ?? ACCENT_THEMES[0];
    const root = document.documentElement;
    root.style.setProperty('--mythos-accent', theme.primary);
    root.style.setProperty('--mythos-accent-deep', theme.deep);
    const glassMap = {
      off: ['rgba(10,11,16,0.96)', '0px'],
      dark: ['rgba(10,11,16,0.78)', '16px'],
      balanced: ['rgba(16,18,24,0.56)', '24px'],
      vivid: ['rgba(30,32,44,0.34)', '36px'],
    } as const;
    root.style.setProperty('--mythos-glass-bg', glassMap[settings.glassMode][0]);
    root.style.setProperty('--mythos-glass-blur', glassMap[settings.glassMode][1]);
  }, [settings.accentId, settings.glassMode]);

  const activeAddons = useMemo(() => addons.filter((a) => a.enabled), [addons]);
  const addonCatalogItems = useMemo(
    () => activeAddons.flatMap((a) => a.catalogItems),
    [activeAddons]
  );
  const addonStreams = useMemo(() => activeAddons.flatMap((a) => a.streams), [activeAddons]);
  const addonExternalLinks = useMemo(
    () => activeAddons.flatMap((a) => a.externalLinks),
    [activeAddons]
  );

  const installOrUpdateAddon = (next: InstalledAddon) => {
    setAddons((prev) => {
      const idx = prev.findIndex((a) => a.id === next.id);
      if (idx >= 0) {
        const copy = [...prev];
        copy[idx] = next;
        return copy;
      }
      return [next, ...prev];
    });
  };

  const toggleSave = (id: string) => {
    setSavedIds((prev) => {
      const next = new Set(prev);
      const exists = next.has(id);
      if (exists) next.delete(id);
      else next.add(id);
      showToast(exists ? 'Removed from Watchlist' : 'Saved to Watchlist');
      return next;
    });
  };

  const toggleWatched = (id: string) => {
    setWatchedIds((prev) => {
      const next = new Set(prev);
      const exists = next.has(id);
      if (exists) next.delete(id);
      else next.add(id);
      showToast(exists ? 'Marked as unwatched' : 'Marked as watched');
      return next;
    });
  };

  const queueDownload = (item: MediaItem) => {
    setDownloads((prev) => {
      if (prev.some((d) => d.mediaId === item.id)) {
        showToast(`“${item.title}” is already in Downloads`);
        return prev;
      }
      showToast(`Downloading “${item.title}” for offline playback`);
      return [
        {
          mediaId: item.id,
          title: item.title,
          posterUrl: item.posterUrl,
          quality: item.hdrTags.includes('DV') ? '2160p DV · Atmos' : '1080p HDR10',
          sizeGb: item.kind === 'Series' ? 2.4 : 5.8,
          progress: 8,
          status: 'downloading',
        },
        ...prev,
      ];
    });
  };

  const uniquePosters = (list: MediaItem[]) => {
    const seen = new Set<string>();
    return list.filter((m) => {
      if (seen.has(m.posterUrl)) return false;
      seen.add(m.posterUrl);
      return true;
    });
  };

  const filteredMedia = useMemo(
    () => (homeFilter === 'All' ? ALL_MEDIA : ALL_MEDIA.filter((m) => m.kind === homeFilter)),
    [homeFilter]
  );

  const continueWatching = filteredMedia.filter((m) => m.resumeProgress > 0 && !hiddenCwIds.has(m.id));
  const topRanked = uniquePosters(filteredMedia.slice(3).concat(filteredMedia.slice(0, 3))).slice(0, 6);
  const sciFiNoir = uniquePosters(
    filteredMedia.filter((m) => m.genres.some((g) => g === 'Sci-Fi' || g === 'Noir' || g === 'Mystery'))
  );
  const filteredAddonItems = useMemo(
    () =>
      homeFilter === 'All'
        ? addonCatalogItems
        : addonCatalogItems.filter((m) => m.kind === homeFilter),
    [addonCatalogItems, homeFilter]
  );

  const navItems: { id: RouteTab; label: string }[] = [
    { id: 'home', label: 'Home' },
    { id: 'discover', label: 'Discover' },
    { id: 'addons', label: 'Addons' },
    ...(settings.showLiveTab ? [{ id: 'livetv' as RouteTab, label: 'Live' }] : []),
    { id: 'library', label: 'Library' },
    { id: 'settings', label: 'Settings' },
  ];

  const appSurface = (
    <div className="relative min-h-screen w-full bg-[#06070A] text-[#F5F3EE]">
      {settings.filmGrain && <div className="mythos-grain pointer-events-none fixed inset-0 z-[5]" />}

      {/* Clean Brand-Free Navigation Header */}
      <header
        className={`fixed inset-x-0 top-0 z-30 flex items-center justify-between transition-all duration-300 ${
          settings.phonePreview ? 'px-5 py-4' : 'px-6 py-4 sm:px-12 lg:px-16'
        } ${
          tab !== 'home' || scrolled
            ? 'bg-[#06070A]/88 backdrop-blur-xl shadow-[0_1px_0_rgba(255,255,255,0.06)]'
            : 'bg-gradient-to-b from-[#06070A]/75 via-[#06070A]/20 to-transparent'
        }`}
      >
        {!settings.phonePreview ? (
          <nav className="hidden items-center gap-8 md:flex" aria-label="Main navigation">
            {navItems.map((n) => {
              const active = tab === n.id;
              return (
                <button
                  key={n.id}
                  onClick={() => setTab(n.id)}
                  className={`relative py-1 text-[13px] font-medium tracking-[0.02em] transition ${
                    active ? 'text-[#F5F3EE]' : 'text-zinc-400 hover:text-zinc-100'
                  }`}
                >
                  {n.label}
                  <span
                    className="absolute inset-x-0 -bottom-0.5 mx-auto h-[1.5px] rounded-full transition-all duration-300"
                    style={{
                      width: active ? '100%' : '0%',
                      backgroundColor: 'var(--mythos-accent)',
                    }}
                  />
                </button>
              );
            })}
          </nav>
        ) : (
          <div />
        )}

        <div className="ml-auto flex items-center gap-2.5">
          <button
            onClick={() => setSearchOpen(true)}
            className="mythos-glass flex h-9 items-center gap-2 rounded-full px-3 text-xs text-zinc-300 transition hover:bg-white/15 hover:text-white"
            title="Search (Cmd+K)"
          >
            <Search className="h-3.5 w-3.5" />
            {!settings.phonePreview && <span className="hidden sm:inline">Search</span>}
            {!settings.phonePreview && (
              <kbd className="hidden rounded bg-white/10 px-1.5 py-0.5 font-mono text-[9.5px] text-zinc-400 lg:inline">
                ⌘K
              </kbd>
            )}
          </button>

          <button
            onClick={() => setSettings((s) => ({ ...s, phonePreview: !s.phonePreview }))}
            className="mythos-glass hidden items-center gap-1.5 rounded-full px-3.5 py-2 text-[11px] font-medium text-zinc-200 transition hover:text-white md:flex"
            title="Toggle phone frame"
          >
            {settings.phonePreview ? <Monitor className="h-3.5 w-3.5" /> : <Smartphone className="h-3.5 w-3.5" />}
            {settings.phonePreview ? 'Theater' : 'Mobile'}
          </button>

          {!settings.phonePreview && (
            <button
              onClick={() => setTab('library')}
              className="flex h-8 w-8 items-center justify-center rounded-full text-[11px] font-semibold text-[#06070A] transition hover:brightness-110"
              style={{ backgroundColor: 'var(--mythos-accent)' }}
              title="Profile & Library"
            >
              A
            </button>
          )}
        </div>
      </header>

      {/* Main Content */}
      <main className="relative z-10">
        {tab === 'home' && (
          <div className={settings.phonePreview ? 'pb-28' : 'pb-24'}>
            <HeroCarousel
              items={HERO_ITEMS}
              settings={settings}
              savedIds={savedIds}
              isPhone={settings.phonePreview}
              onToggleSave={toggleSave}
              onPlay={(item) => setPlayingItem({ item })}
              onDetails={(item) => setSelectedItem(item)}
            />

            {/* Clean Category / Mood Filter Chips */}
            <div className="no-scrollbar mx-auto mt-4 flex max-w-[1440px] gap-2 overflow-x-auto px-6 pb-2 sm:px-12 lg:px-16">
              {HOME_FILTERS.map((f) => (
                <button
                  key={f}
                  onClick={() => setHomeFilter(f)}
                  className={`shrink-0 rounded-full px-4 py-1.5 text-xs font-medium transition ${
                    homeFilter === f
                      ? 'bg-[#F5F3EE] font-semibold text-[#06070A]'
                      : 'bg-white/[0.05] text-zinc-400 hover:text-white'
                  }`}
                >
                  {f === 'All' ? 'All' : f === 'Movie' ? 'Movies' : f === 'Documentary' ? 'Docs' : f}
                </button>
              ))}
            </div>

            <div className="mt-8 space-y-12">
              <MediaRail
                title="Continue Watching"
                items={continueWatching}
                variant="continue"
                showCwTitle={settings.cwShowTitle}
                showCwBadge={settings.cwShowBadge}
                onSelect={(item) => setSelectedItem(item)}
                onPlay={(item) => setPlayingItem({ item })}
                onRemoveCw={(id) => {
                  setHiddenCwIds((prev) => new Set(prev).add(id));
                  showToast('Removed from Continue Watching');
                }}
              />

              <MediaRail
                title="Trending & New Releases"
                items={filteredAddonItems}
                variant="poster"
                showCwTitle={settings.cwShowTitle}
                showCwBadge={settings.cwShowBadge}
                onSelect={(item) => setSelectedItem(item)}
                onPlay={(item) => setPlayingItem({ item })}
              />

              <MediaRail
                eyebrow="This Week"
                title="Top Ranked"
                items={topRanked}
                variant="ranked"
                showCwTitle={settings.cwShowTitle}
                showCwBadge={settings.cwShowBadge}
                onSelect={(item) => setSelectedItem(item)}
                onPlay={(item) => setPlayingItem({ item })}
              />

              {!settings.phonePreview && (
                <section className="mx-auto max-w-[1440px] px-6 sm:px-12 lg:px-16">
                  <button
                    onClick={() => setSelectedItem(HERO_ITEMS[1])}
                    className="group relative block h-[290px] w-full overflow-hidden rounded-3xl text-left sm:h-[340px]"
                  >
                    <img
                      src="./assets/hero_kurokaze.jpg"
                      alt="Kurokaze Nocturne"
                      className="h-full w-full object-cover transition-transform duration-[1200ms] group-hover:scale-105"
                    />
                    <div className="absolute inset-0 bg-gradient-to-r from-[#06070A]/92 via-[#06070A]/50 to-transparent" />
                    <div className="absolute inset-0 flex flex-col justify-center px-10 sm:px-14">
                      <span
                        className="text-[10px] font-semibold tracking-[0.26em] uppercase"
                        style={{ color: 'var(--mythos-accent)' }}
                      >
                        Featured Series · Season 1
                      </span>
                      <h3 className="mt-2 font-serif text-3xl italic text-[#F5F3EE] sm:text-5xl">
                        Kurokaze Nocturne
                      </h3>
                      <p className="mt-2.5 max-w-md text-sm text-zinc-300">
                        Four nocturnal episodes in 4K HDR10 with Atmos & customizable subtitles.
                      </p>
                      <span className="mt-6 inline-flex w-fit items-center gap-2 rounded-full bg-[#F5F3EE] px-6 py-2.5 text-xs font-semibold text-[#06070A]">
                        <Play className="h-3.5 w-3.5 fill-current" />
                        View Episodes
                      </span>
                    </div>
                  </button>
                </section>
              )}

              <MediaRail
                title="Sci-Fi & Noir"
                items={sciFiNoir}
                variant="poster"
                showCwTitle={settings.cwShowTitle}
                showCwBadge={settings.cwShowBadge}
                onSelect={(item) => setSelectedItem(item)}
                onPlay={(item) => setPlayingItem({ item })}
              />

              <MediaRail
                title="Curated Collection"
                items={uniquePosters([...filteredMedia].reverse())}
                variant="poster"
                showCwTitle={settings.cwShowTitle}
                showCwBadge={settings.cwShowBadge}
                onSelect={(item) => setSelectedItem(item)}
                onPlay={(item) => setPlayingItem({ item })}
              />
            </div>
          </div>
        )}

        {tab === 'discover' && (
          <DiscoverView addonItems={addonCatalogItems} onSelect={(item) => setSelectedItem(item)} />
        )}

        {tab === 'addons' && (
          <AddonsView
            installed={addons}
            onInstall={installOrUpdateAddon}
            onToggle={(id) => setAddons((prev) => prev.map((a) => (a.id === id ? { ...a, enabled: !a.enabled } : a)))}
            onRemove={(id) => setAddons((prev) => prev.filter((a) => a.id !== id))}
            onSelectMedia={(item) => setSelectedItem(item)}
            onPlayMedia={(item) => setPlayingItem({ item })}
          />
        )}

        {tab === 'livetv' && (
          <LiveTvView onPlayChannel={(item, label) => setPlayingItem({ item, label })} />
        )}

        {tab === 'library' && (
          <LibraryView
            savedIds={savedIds}
            watchedIds={watchedIds}
            downloads={downloads}
            onToggleDownloadPause={(mediaId) =>
              setDownloads((prev) =>
                prev.map((d) =>
                  d.mediaId === mediaId
                    ? { ...d, status: d.status === 'paused' ? 'downloading' : 'paused' }
                    : d
                )
              )
            }
            onRemoveDownload={(mediaId) => {
              setDownloads((prev) => prev.filter((d) => d.mediaId !== mediaId));
              showToast('Download deleted');
            }}
            onSelect={(item) => setSelectedItem(item)}
            onPlay={(item) => setPlayingItem({ item })}
          />
        )}

        {tab === 'settings' && (
          <SettingsView
            settings={settings}
            installedAddons={addons}
            onChange={(patch) => setSettings((s) => ({ ...s, ...patch }))}
            onInstallAddon={installOrUpdateAddon}
            onToggleAddon={(id) => setAddons((prev) => prev.map((a) => (a.id === id ? { ...a, enabled: !a.enabled } : a)))}
            onRemoveAddon={(id) => setAddons((prev) => prev.filter((a) => a.id !== id))}
            onSelectMedia={(item) => setSelectedItem(item)}
            onPlayMedia={(item) => setPlayingItem({ item })}
          />
        )}
      </main>

      {/* Bottom Floating Dock on Mobile */}
      {!selectedItem && !playingItem && !searchOpen && (
        <div className={settings.phonePreview ? 'block' : 'md:hidden'}>
          <FloatingDock active={tab} showLiveTab={settings.showLiveTab} onSelect={setTab} />
        </div>
      )}

      {/* Global Search Overlay (Cmd+K) */}
      {searchOpen && (
        <SearchOverlay
          addonItems={addonCatalogItems}
          onSelect={(item) => setSelectedItem(item)}
          onClose={() => setSearchOpen(false)}
        />
      )}

      {/* Pure Cinema Details Sheet (NO streams dumped below synopsis — optional slide-over Sources Drawer!) */}
      {selectedItem && (
        <DetailsOverlay
          item={selectedItem}
          extraStreams={addonStreams}
          externalLinks={addonExternalLinks}
          isSaved={savedIds.has(selectedItem.id)}
          isWatched={watchedIds.has(selectedItem.id)}
          isDownloaded={downloads.some((d) => d.mediaId === selectedItem.id && d.status === 'completed')}
          onToggleSave={() => toggleSave(selectedItem.id)}
          onToggleWatched={() => toggleWatched(selectedItem.id)}
          onQueueDownload={queueDownload}
          onSelectRelated={(m) => setSelectedItem(m)}
          onClose={() => setSelectedItem(null)}
          onPlay={(label) => {
            setPlayingItem({ item: selectedItem, label });
            setSelectedItem(null);
          }}
          onToast={showToast}
        />
      )}

      {/* Player Overlay */}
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

      {/* Toast Feedback */}
      {toast && (
        <div className="mythos-glass fixed bottom-20 left-1/2 z-[60] -translate-x-1/2 rounded-full px-5 py-2.5 text-xs font-medium text-[#F5F3EE] shadow-2xl md:bottom-8">
          {toast}
        </div>
      )}
    </div>
  );

  if (settings.phonePreview) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-[#020203] p-6">
        <div className="relative h-[844px] w-[390px] overflow-hidden rounded-[44px] bg-[#06070A] shadow-[0_40px_140px_rgba(216,180,108,0.12)] ring-1 ring-white/10 [transform:translateZ(0)]">
          <div className="no-scrollbar h-full w-full overflow-y-auto overflow-x-hidden">
            {appSurface}
          </div>
        </div>
      </div>
    );
  }

  return appSurface;
}
