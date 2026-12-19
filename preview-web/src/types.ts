export type RouteTab = 'home' | 'discover' | 'livetv' | 'library' | 'architecture' | 'settings';
export type GlassMode = 'off' | 'dark' | 'balanced' | 'vivid';
export type HeroStyle = 'full' | 'rounded';
export type NightModeLevel = 'off' | 'light' | 'medium' | 'strong';
export type StreamSortMode = 'best' | 'quality' | 'smallest' | 'largest' | 'provider';

export interface AccentTheme {
  id: string;
  label: string;
  primary: string;
  deep: string;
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
  episodes?: Episode[];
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

export interface AppSettings {
  accentId: string;
  glassMode: GlassMode;
  heroStyle: HeroStyle;
  dynamicBg: boolean;
  catalogUnderline: boolean;
  trailerMotion: boolean;
  cwShowTitle: boolean;
  cwShowBadge: boolean;
  showLiveTab: boolean;
  watchedThreshold: number;
  privateViewing: boolean;
  swipeToSeek: boolean;
  nightMode: NightModeLevel;
  plainControls: boolean;
  showEndTime: boolean;
  phonePreview: boolean;
}
