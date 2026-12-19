export type RouteTab = 'home' | 'discover' | 'addons' | 'livetv' | 'library' | 'settings';
export type GlassMode = 'off' | 'dark' | 'balanced' | 'vivid';
export type HeroStyle = 'full' | 'rounded';
export type NightModeLevel = 'off' | 'light' | 'medium' | 'strong';
export type StreamSortMode = 'best' | 'quality' | 'smallest' | 'largest' | 'provider';
export type TypographyStyle = 'editorial' | 'minimal';

export interface AccentTheme {
  id: string;
  label: string;
  subtitle: string;
  primary: string;
  deep: string;
  swatchBg: string;
}

export interface CastMember {
  name: string;
  role: string;
  initials: string;
  tint: string;
}

export interface Episode {
  id: string;
  number: number;
  title: string;
  overview: string;
  runtimeMin: number;
  airDate: string;
  rating: number;
  progress: number;
  stillUrl: string;
  introStartSec: number;
  introEndSec: number;
}

export interface MediaItem {
  id: string;
  title: string;
  tagline: string;
  overview: string;
  kind: 'Movie' | 'Series' | 'Anime' | 'Documentary';
  year: number;
  runtimeMin: number;
  rating: number;
  ageRating: string;
  genres: string[];
  backdropUrl: string;
  posterUrl: string;
  dominantHex: string;
  hdrTags: string[];
  audioTags: string[];
  resumeProgress: number;
  nextUpLabel?: string;
  director?: string;
  studio?: string;
  country?: string;
  language?: string;
  cast?: CastMember[];
  sourceBadge?: string;
  addonId?: string;
  episodes?: Episode[];
}

export interface DownloadItem {
  mediaId: string;
  title: string;
  posterUrl: string;
  quality: string;
  sizeGb: number;
  progress: number; // 0..100
  status: 'queued' | 'downloading' | 'paused' | 'completed';
}

export interface UserProfile {
  id: string;
  name: string;
  initials: string;
  role: string;
  color: string;
  locked: boolean;
}

export interface StreamCandidate {
  id: string;
  title: string;
  filename: string;
  providerId: string;
  providerName: string;
  resolution: '4K' | '1080p' | '720p' | '480p';
  heightPx: number;
  hdr: 'DV' | 'HDR10+' | 'HDR10' | 'SDR';
  codec: 'AV1' | 'HEVC' | 'H.264';
  audioLayout: string;
  audioLanguages: string[];
  releaseType: 'Remux' | 'Blu-ray' | 'WEB-DL' | 'HLS' | 'Local' | 'CAM';
  sizeGb: number;
  bitrateMbps: number;
  instantPlay: boolean;
  lastUsed?: boolean;
}

export interface AddonExternalLink {
  name: string;
  title: string;
  externalUrl: string;
}

export interface AddonP2pDescriptor {
  name: string;
  title: string;
  infoHash: string;
  fileIdx?: number;
}

export interface AddonSubtitleTrack {
  id: string;
  lang: string;
  fileName: string;
  url: string;
}

export interface DeviceCaps {
  totalRamMb: number;
  supportsHevc: boolean;
  supportsAv1: boolean;
  supportedHdr: ('DV' | 'HDR10+' | 'HDR10')[];
  network: 'wifi' | 'cellular';
  saveDataOnCellular: boolean;
  preferredAudio: string;
}

export interface ScoreFactor {
  label: string;
  delta: number;
  reason: string;
}

export interface RankedStream {
  candidate: StreamCandidate;
  totalScore: number;
  isPinned: boolean;
  factors: ScoreFactor[];
}

export interface InstalledAddon {
  id: string;
  manifestUrl: string;
  name: string;
  version: string;
  description: string;
  resources: string[];
  types: string[];
  enabled: boolean;
  sourceMode: 'live' | 'snapshot' | 'fixture';
  category?: 'Catalog' | 'Legal Streams' | 'Public Domain' | 'Subtitles';
  isBuiltinDemo?: boolean;
  catalogItems: MediaItem[];
  streams: StreamCandidate[];
  externalLinks: AddonExternalLink[];
  p2pSkipped: AddonP2pDescriptor[];
  subtitles: AddonSubtitleTrack[];
  installedAt: string;
}

export interface AddonTestStep {
  label: string;
  status: 'pass' | 'fail' | 'warn';
  ms: number;
  detail: string;
  payload?: string;
}

export interface SubtitlePrefs {
  sizePx: number;
  opacity: number;
  perLine: boolean;
  shadow: number;
  blur: number;
}

export interface AppSettings {
  accentId: string;
  glassMode: GlassMode;
  heroStyle: HeroStyle;
  typographyStyle: TypographyStyle;
  filmGrain: boolean;
  dynamicBg: boolean;
  catalogUnderline: boolean;
  trailerMotion: boolean;
  cwShowTitle: boolean;
  cwShowBadge: boolean;
  showLiveTab: boolean;
  watchedThreshold: number;
  privateViewing: boolean;
  swipeToSeek: boolean;
  autoPip: boolean;
  volumeBoostCap: number;
  nightMode: NightModeLevel;
  plainControls: boolean;
  showEndTime: boolean;
  phonePreview: boolean;
  subtitles: SubtitlePrefs;
}
