import type { DeviceCaps, RankedStream, ScoreFactor, StreamCandidate, StreamSortMode } from '../types';

/**
 * Direct TypeScript port of core/sources/src/main/kotlin/.../SmartStreamRanker.kt
 */
export function filterAndRankStreams(
  candidates: StreamCandidate[],
  caps: DeviceCaps,
  opts: {
    query: string;
    hideLowQuality: boolean;
    instantOnly: boolean;
    pinnedProviderIds: Set<string>;
    sortMode: StreamSortMode;
  }
): RankedStream[] {
  const tokens = opts.query.toLowerCase().split(/\s+/).filter(Boolean);

  const filtered = candidates.filter((s) => {
    if (opts.hideLowQuality && s.releaseType === 'CAM') return false;
    if (opts.instantOnly && !s.instantPlay) return false;
    if (tokens.length > 0) {
      const hay = `${s.title} ${s.filename} ${s.providerName} ${s.resolution} ${s.hdr} ${s.codec} ${s.releaseType} ${s.audioLayout} ${s.audioLanguages.join(' ')}`.toLowerCase();
      if (tokens.some((t) => !hay.includes(t))) return false;
    }
    return true;
  });

  const scored = filtered.map((s) => scoreStream(s, caps, opts.pinnedProviderIds.has(s.providerId)));

  return scored.sort((a, b) => {
    if (a.isPinned !== b.isPinned) return a.isPinned ? -1 : 1;
    switch (opts.sortMode) {
      case 'best':
        return b.totalScore - a.totalScore;
      case 'quality':
        return b.candidate.heightPx - a.candidate.heightPx || b.candidate.sizeGb - a.candidate.sizeGb;
      case 'smallest':
        return a.candidate.sizeGb - b.candidate.sizeGb;
      case 'largest':
        return b.candidate.sizeGb - a.candidate.sizeGb;
      case 'provider':
        return a.candidate.providerName.localeCompare(b.candidate.providerName);
    }
  });
}

export function scoreStream(stream: StreamCandidate, caps: DeviceCaps, isPinned: boolean): RankedStream {
  const factors: ScoreFactor[] = [];

  const resDelta = stream.resolution === '4K' ? 38 : stream.resolution === '1080p' ? 32 : stream.resolution === '720p' ? 20 : 8;
  factors.push({ label: 'Resolution', delta: resDelta, reason: `${stream.resolution} output` });

  let codecDelta = 12;
  let codecReason = 'Universal H.264 decode';
  if (stream.codec === 'AV1') {
    codecDelta = caps.supportsAv1 ? 22 : -18;
    codecReason = caps.supportsAv1 ? 'Hardware AV1 ready' : 'Software AV1 fallback';
  } else if (stream.codec === 'HEVC') {
    codecDelta = caps.supportsHevc ? 18 : -10;
    codecReason = caps.supportsHevc ? 'Hardware HEVC Main10' : 'Software HEVC fallback';
  }
  factors.push({ label: 'Decoder', delta: codecDelta, reason: codecReason });

  if (stream.hdr === 'SDR') {
    factors.push({ label: 'HDR', delta: 4, reason: 'Standard dynamic range' });
  } else if (caps.supportedHdr.includes(stream.hdr)) {
    factors.push({ label: 'HDR', delta: stream.hdr === 'DV' ? 20 : 14, reason: `${stream.hdr} native panel` });
  } else {
    factors.push({ label: 'HDR', delta: stream.hdr === 'DV' ? -12 : -6, reason: `${stream.hdr} tone-map needed` });
  }

  if (stream.resolution === '4K' && caps.totalRamMb < 4096) {
    factors.push({ label: 'Memory', delta: -16, reason: 'Low RAM (<4 GB) for 4K' });
  } else if (stream.releaseType === 'Remux' && caps.totalRamMb < 5600 && stream.sizeGb > 20) {
    factors.push({ label: 'Memory', delta: -14, reason: 'Heavy Remux held back' });
  } else {
    factors.push({ label: 'Memory', delta: 6, reason: `${(caps.totalRamMb / 1024).toFixed(0)} GB headroom OK` });
  }

  if (caps.network === 'cellular' && caps.saveDataOnCellular) {
    const cellDelta = stream.sizeGb > 12 ? -28 : stream.sizeGb > 4 ? -12 : stream.sizeGb <= 2.5 ? 14 : 4;
    factors.push({ label: 'Cellular', delta: cellDelta, reason: `Data saver (${stream.sizeGb.toFixed(1)} GB)` });
  }

  const relMap = { Local: 18, Remux: 16, 'Blu-ray': 14, HLS: 14, 'WEB-DL': 12, CAM: -45 };
  factors.push({ label: 'Release', delta: relMap[stream.releaseType], reason: stream.releaseType });

  if (stream.instantPlay) factors.push({ label: 'Instant', delta: 12, reason: 'Immediate start' });
  if (stream.lastUsed) factors.push({ label: 'Last Used', delta: 8, reason: 'Last played source' });

  const lang = caps.preferredAudio.toLowerCase();
  if (stream.audioLanguages.includes(lang)) {
    factors.push({ label: 'Audio', delta: 15, reason: `${lang.toUpperCase()} match` });
  } else if (stream.audioLanguages.length >= 2) {
    factors.push({ label: 'Audio', delta: 5, reason: 'Multi-audio' });
  } else {
    factors.push({ label: 'Audio', delta: -8, reason: stream.audioLanguages.join('/').toUpperCase() });
  }

  if (isPinned) factors.push({ label: 'Pinned', delta: 100, reason: `Pinned ${stream.providerName}` });

  return {
    candidate: stream,
    totalScore: factors.reduce((acc, f) => acc + f.delta, 0),
    isPinned,
    factors,
  };
}
