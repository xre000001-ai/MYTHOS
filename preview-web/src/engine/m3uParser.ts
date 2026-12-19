export interface ParsedChannel {
  id: string;
  number: number;
  name: string;
  groupTitle: string;
  tvgId?: string;
  streamUrl: string;
}

export interface ParsedM3u {
  channels: ParsedChannel[];
  epgUrls: string[];
}

/**
 * Direct TypeScript port of core/sources/src/main/kotlin/.../livetv/M3uParser.kt
 */
export function parseM3uPlaylist(content: string): ParsedM3u {
  const lines = content
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter(Boolean);

  const epgUrls = new Set<string>();
  const channels: ParsedChannel[] = [];

  let pendingName: string | null = null;
  let pendingAttrs: Record<string, string> = {};
  let num = 1;

  for (const line of lines) {
    if (line.toUpperCase().startsWith('#EXTM3U')) {
      const m = /(?:url-tvg|x-tvg-url)="([^"]+)"/gi;
      let hit: RegExpExecArray | null;
      while ((hit = m.exec(line)) !== null) {
        hit[1].split(',').map((s) => s.trim()).filter(Boolean).forEach((u) => epgUrls.add(u));
      }
    } else if (line.toUpperCase().startsWith('#EXTINF:')) {
      const commaIdx = line.lastIndexOf(',');
      const meta = commaIdx >= 0 ? line.slice(0, commaIdx) : line;
      pendingName = commaIdx >= 0 ? line.slice(commaIdx + 1).trim() : '';
      pendingAttrs = {};
      const attrRegex = /([\w-]+)="([^"]*)"/g;
      let match: RegExpExecArray | null;
      while ((match = attrRegex.exec(meta)) !== null) {
        pendingAttrs[match[1].toLowerCase()] = match[2].trim();
      }
    } else if (line.startsWith('#')) {
      continue;
    } else if (pendingName !== null || /^https?:\/\//i.test(line)) {
      const name = pendingName || pendingAttrs['tvg-name'] || `Channel ${num}`;
      channels.push({
        id: `ch-${num}-${pendingAttrs['tvg-id'] || name}`,
        number: num++,
        name,
        groupTitle: pendingAttrs['group-title'] || 'General',
        tvgId: pendingAttrs['tvg-id'] || undefined,
        streamUrl: line,
      });
      pendingName = null;
      pendingAttrs = {};
    }
  }

  return { channels, epgUrls: Array.from(epgUrls) };
}
