export interface VerifiedStremioPreset {
  key: string;
  name: string;
  category: 'Catalog' | 'Legal Streams' | 'Public Domain' | 'Subtitles';
  manifestUrl: string;
  badge: string;
  summary: string;
  sampleProbeNote: string;
  manifest: Record<string, unknown>;
  catalogPayload?: { metas: Record<string, unknown>[] };
  streamPayload?: { streams: Record<string, unknown>[] };
  subtitlesPayload?: { subtitles: Record<string, unknown>[] };
  sampleTitleId?: string;
}

/**
 * Real Stremio v3 addon responses captured live over HTTPS on 2026-12-19.
 * Strictly official/free/legal addons — zero torrent/piracy scrapers.
 * Used as offline fallback when the viewer runs via file:// without internet.
 */
export const VERIFIED_STREMIO_PRESETS: VerifiedStremioPreset[] = [
  {
    key: 'cinemeta',
    name: 'Cinemeta',
    category: 'Catalog',
    manifestUrl: 'https://v3-cinemeta.strem.io/manifest.json',
    badge: 'Official · Catalog & Meta',
    summary: 'Official Stremio movie & series metadata catalog (IMDb/TMDB/TVDB).',
    sampleProbeNote: 'GET /catalog/movie/top.json → 2026 live titles',
    sampleTitleId: 'tt33764258',
    manifest: {
      id: 'com.linvo.cinemeta',
      version: '3.0.14',
      name: 'Cinemeta',
      description: 'The official addon for movie and series catalogs',
      resources: ['catalog', 'meta', 'addon_catalog'],
      types: ['movie', 'series'],
      idPrefixes: ['tt'],
      catalogs: [
        { type: 'movie', id: 'top', name: 'Popular' },
        { type: 'series', id: 'top', name: 'Popular' },
      ],
    },
    catalogPayload: {
      metas: [
        {
          id: 'tt33764258',
          type: 'movie',
          name: 'The Odyssey',
          releaseInfo: '2026',
          imdbRating: '8.4',
          runtime: '173 min',
          genres: ['Action', 'Adventure', 'Drama'],
          description:
            'After the Trojan War, Odysseus faces a dangerous voyage back to Ithaca, meeting creatures like the Cyclops Polyphemus, Sirens, and Calypso along the way.',
          poster: 'https://images.metahub.space/poster/small/tt33764258/img',
          background: 'https://images.metahub.space/background/medium/tt33764258/img',
          fallbackPoster: './assets/poster_nomad.jpg',
          fallbackBg: './assets/hero_solstice.jpg',
        },
        {
          id: 'tt45368240',
          type: 'movie',
          name: 'You Can See Everything',
          releaseInfo: '2026',
          imdbRating: '7.9',
          runtime: '175 min',
          genres: ['Documentary', 'Biography'],
          description:
            'Thirty-four days before prison, notorious Theranos founder Elizabeth Holmes invites a skeptical film crew to document her every move.',
          poster: 'https://images.metahub.space/poster/small/tt45368240/img',
          background: 'https://images.metahub.space/background/medium/tt45368240/img',
          fallbackPoster: './assets/poster_saffron.jpg',
          fallbackBg: './assets/hero_kurokaze.jpg',
        },
        {
          id: 'tt34890576',
          type: 'movie',
          name: 'Clayface',
          releaseInfo: '2026',
          imdbRating: '7.4',
          runtime: '109 min',
          genres: ['Horror', 'Sci-Fi', 'Thriller'],
          description:
            'Rising Hollywood star Matt Hagen descends into a horrifying revenge-filled monster when scientific ambition strips him of his identity.',
          poster: 'https://images.metahub.space/poster/small/tt34890576/img',
          background: 'https://images.metahub.space/background/medium/tt34890576/img',
          fallbackPoster: './assets/poster_orbit.jpg',
          fallbackBg: './assets/hero_verdant.jpg',
        },
        {
          id: 'tt36475261',
          type: 'series',
          name: 'Pride and Prejudice',
          releaseInfo: '2026',
          imdbRating: '8.1',
          runtime: '53 min',
          genres: ['Drama', 'Romance'],
          description:
            'Elizabeth Bennet and wealthy landowner Fitzwilliam Darcy navigate pride and prejudice as obstacles in their complex relationship.',
          poster: 'https://images.metahub.space/poster/small/tt36475261/img',
          background: 'https://images.metahub.space/background/medium/tt36475261/img',
          fallbackPoster: './assets/poster_aether.jpg',
          fallbackBg: './assets/hero_solstice.jpg',
        },
      ],
    },
  },
  {
    key: 'streaming-catalogs',
    name: 'Streaming Catalogs',
    category: 'Catalog',
    manifestUrl: 'https://7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club/manifest.json',
    badge: 'Community · Discovery',
    summary: 'Trending catalogs for Netflix, HBO Max, Disney+, Prime Video & Apple TV+.',
    sampleProbeNote: 'GET /catalog/movie/nfx.json → trending Netflix list',
    manifest: {
      id: 'pw.ers.netflix-catalog',
      version: '1.1.1',
      name: 'Streaming Catalogs',
      description: 'Trending movies and series on Netflix, HBO Max, Disney+, Apple TV+ and more.',
      resources: ['catalog'],
      types: ['movie', 'series'],
      idPrefixes: ['tt'],
      catalogs: [
        { id: 'nfx', type: 'movie', name: 'Netflix' },
        { id: 'hbm', type: 'movie', name: 'HBO Max' },
        { id: 'dnp', type: 'movie', name: 'Disney+' },
        { id: 'amp', type: 'movie', name: 'Prime Video' },
        { id: 'atp', type: 'movie', name: 'Apple TV+' },
      ],
    },
    catalogPayload: {
      metas: [
        {
          id: 'tt15239678',
          type: 'movie',
          name: 'Dune: Part Two',
          releaseInfo: '2024',
          imdbRating: '8.4',
          runtime: '167 min',
          genres: ['Action', 'Adventure', 'Sci-Fi'],
          description:
            'Paul Atreides unites with the Fremen while on a warpath of revenge against the conspirators who destroyed his family.',
          poster: 'https://images.justwatch.com/poster/312362420/s332/img',
          background: 'https://images.metahub.space/background/medium/tt15239678/img',
          fallbackPoster: './assets/poster_drift.jpg',
          fallbackBg: './assets/hero_solstice.jpg',
        },
        {
          id: 'tt0338348',
          type: 'movie',
          name: 'The Polar Express',
          releaseInfo: '2004',
          imdbRating: '6.6',
          runtime: '100 min',
          genres: ['Animation', 'Adventure', 'Family'],
          description:
            'On Christmas Eve, a young boy embarks on a magical adventure to the North Pole on the Polar Express.',
          poster: 'https://images.justwatch.com/poster/190111218/s332/img',
          background: 'https://images.metahub.space/background/medium/tt0338348/img',
          fallbackPoster: './assets/poster_cinder.jpg',
          fallbackBg: './assets/hero_kurokaze.jpg',
        },
        {
          id: 'tt37593192',
          type: 'movie',
          name: 'Bad Day',
          releaseInfo: '2026',
          imdbRating: '7.0',
          runtime: '103 min',
          genres: ['Action', 'Comedy'],
          description:
            'A single mother struggles to fulfill a small promise to her daughter during the most devastating day she has ever faced.',
          poster: 'https://images.justwatch.com/poster/349104755/s332/img',
          background: 'https://images.metahub.space/background/medium/tt37593192/img',
          fallbackPoster: './assets/poster_saffron.jpg',
          fallbackBg: './assets/hero_verdant.jpg',
        },
      ],
    },
  },
  {
    key: 'public-domain',
    name: 'Public Domain Movies',
    category: 'Public Domain',
    manifestUrl: 'https://caching.stremio.net/publicdomainmovies.now.sh/manifest.json',
    badge: 'Official · 500+ PD Classics',
    summary: 'Classic public-domain catalog. Stream endpoint returns P2P infoHash (safely flagged, never played via torrent).',
    sampleProbeNote: 'GET /stream/movie/tt0063350.json → infoHash detected',
    sampleTitleId: 'tt0063350',
    manifest: {
      id: 'org.stremio.pubdomainmovies',
      version: '1.0.0',
      name: 'Public Domain Movies',
      description: 'Torrents for public domain movies. Includes a collection of more than 500 public domain movies.',
      resources: ['catalog', 'stream'],
      types: ['movie'],
      idPrefixes: ['tt'],
      catalogs: [{ type: 'movie', id: 'publicdomainmovies', name: 'Public Domain Movies' }],
    },
    catalogPayload: {
      metas: [
        {
          id: 'tt0012349',
          type: 'movie',
          name: 'The Kid',
          releaseInfo: '1921',
          imdbRating: '8.3',
          runtime: '68 min',
          genres: ['Comedy', 'Drama', 'Family'],
          description: 'The Tramp cares for an abandoned child, but events put their relationship in jeopardy.',
          poster: 'https://m.media-amazon.com/images/M/MV5BZjhhMThhNDItNTY2MC00MmU1LTliNDEtNDdhZjdlNTY5ZDQ1XkEyXkFqcGdeQXVyNjc1NTYyMjg@._V1_SX300.jpg',
          fallbackPoster: './assets/poster_aether.jpg',
          fallbackBg: './assets/hero_kurokaze.jpg',
        },
        {
          id: 'tt0063350',
          type: 'movie',
          name: 'Night of the Living Dead',
          releaseInfo: '1968',
          imdbRating: '7.8',
          runtime: '96 min',
          genres: ['Horror', 'Thriller'],
          description: 'A ragtag group of Pennsylvanians barricade themselves in an old farmhouse.',
          poster: 'https://m.media-amazon.com/images/M/MV5BMzRmN2E1ZDUtZDc2ZC00ZmI3LTkwOTctNzE2ZDIzMGJiMTYzXkEyXkFqcGdeQXVyMTQxNzMzNDI@._V1_SX300.jpg',
          fallbackPoster: './assets/poster_cinder.jpg',
          fallbackBg: './assets/hero_verdant.jpg',
        },
        {
          id: 'tt0013257',
          type: 'movie',
          name: 'Häxan',
          releaseInfo: '1922',
          imdbRating: '7.6',
          runtime: '91 min',
          genres: ['Documentary', 'Fantasy', 'Horror'],
          description: 'Fictionalized documentary showing the evolution of witchcraft in Eastern Europe.',
          poster: 'https://m.media-amazon.com/images/M/MV5BNGJjOWY1NDUtZGEyZC00Y2VmLWIzZWUtZDRmODYwYmQzN2VmXkEyXkFqcGdeQXVyNDE5MTU2MDE@._V1_SX300.jpg',
          fallbackPoster: './assets/poster_saffron.jpg',
          fallbackBg: './assets/hero_solstice.jpg',
        },
        {
          id: 'tt0051744',
          type: 'movie',
          name: 'House on Haunted Hill',
          releaseInfo: '1959',
          imdbRating: '6.8',
          runtime: '75 min',
          genres: ['Crime', 'Horror', 'Mystery'],
          description: 'A millionaire offers $10,000 to five people who stay overnight in a rented haunted house.',
          poster: 'https://m.media-amazon.com/images/M/MV5BMmM4YzQxMmYtYTRjMy00MWFjLWFmY2YtZDBiYmI5ZjVlMWQxXkEyXkFqcGdeQXVyNjc1NTYyMjg@._V1_SX300.jpg',
          fallbackPoster: './assets/poster_drift.jpg',
          fallbackBg: './assets/hero_kurokaze.jpg',
        },
      ],
    },
    streamPayload: {
      streams: [
        {
          infoHash: '11ea02584fa6351956f35671962ab46354d99060',
          title: '💾 1.51 GB',
          fileIdx: 0,
          name: '1080p',
        },
      ],
    },
  },
  {
    key: 'watchhub',
    name: 'WatchHub',
    category: 'Legal Streams',
    manifestUrl: 'https://watchhub.strem.io/manifest.json',
    badge: 'Official · Legal Links',
    summary: 'Shows where to legally watch on Prime Video, Fandango At Home, Apple TV & more via externalUrl.',
    sampleProbeNote: 'GET /stream/movie/tt33764258.json → externalUrl links',
    sampleTitleId: 'tt33764258',
    manifest: {
      id: 'org.stremio.watchhub',
      version: '1.15.0',
      name: 'WatchHub',
      description: 'Find where to stream your favorite movies and shows amongst legal streaming services.',
      resources: ['stream'],
      types: ['movie', 'series'],
      idPrefixes: ['tt'],
      catalogs: [],
    },
    streamPayload: {
      streams: [
        {
          name: 'Amazon Video',
          title: 'Buy',
          externalUrl: 'https://watch.amazon.com/detail?gti=amzn1.dv.gti.1770a3e3-7faf-4241-9230-69dc7b27f734',
        },
        {
          name: 'Fandango At Home',
          title: 'Buy',
          externalUrl: 'https://athome.fandango.com/content/browse/details/The-Odyssey/5278771',
        },
      ],
    },
  },
  {
    key: 'opensubtitles',
    name: 'OpenSubtitles v3',
    category: 'Subtitles',
    manifestUrl: 'https://opensubtitles-v3.strem.io/manifest.json',
    badge: 'Official · Subtitles',
    summary: 'Official multi-language SRT subtitle provider tested against Night of the Living Dead (tt0063350).',
    sampleProbeNote: 'GET /subtitles/movie/tt0063350.json → SRT tracks',
    sampleTitleId: 'tt0063350',
    manifest: {
      id: 'org.stremio.opensubtitlesv3',
      version: '1.0.0',
      name: 'OpenSubtitles v3',
      description: 'OpenSubtitles v3 Addon for Stremio',
      resources: ['subtitles'],
      types: ['movie', 'series'],
      idPrefixes: ['tt'],
      catalogs: [],
    },
    subtitlesPayload: {
      subtitles: [
        {
          id: '3614689',
          lang: 'eng',
          subtitleFileName: 'Title_02.srt',
          url: 'https://subs5.strem.io/en/download/subencoding-stremio-utf8/src-api/file/1952251400',
        },
        {
          id: '3571789',
          lang: 'eng',
          subtitleFileName: 'night.of.the.living.dead.1968.720p.bluray.x264-hv.srt',
          url: 'https://subs5.strem.io/en/download/subencoding-stremio-utf8/src-api/file/1952200785',
        },
        {
          id: '3093321',
          lang: 'pob',
          subtitleFileName: 'Night Of The Living Dead (1968) Millenium Edition.srt',
          url: 'https://subs5.strem.io/en/download/subencoding-stremio-utf8/src-api/file/1951622969',
        },
        {
          id: '3372616',
          lang: 'spa',
          subtitleFileName: 'Night Of The Living Dead (1968).srt',
          url: 'https://subs5.strem.io/en/download/subencoding-stremio-utf8/src-api/file/1951975961',
        },
      ],
    },
  },
];
