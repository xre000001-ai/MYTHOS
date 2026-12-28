# Documentation index

Everything that explains how MYTHOS is built, why it is built that way, and what was measured while
it was built. Every document here is in English.

## Start here

| Document | Read it for |
| --- | --- |
| [../README.md](../README.md) | What the app is, features, build, release, downloads |
| [../ARCHITECTURE.md](../ARCHITECTURE.md) | Module responsibilities, threading, state flows |
| [PLUGIN_SPEC.md](PLUGIN_SPEC.md) | The declarative addon manifest protocol |
| [design-preview.html](design-preview.html) | A browser walk through the whole UI, no APK needed |
| [BRAND.md](BRAND.md) | The brand mark: palette, icon geometry, asset map |

## The assistant

| Document | Read it for |
| --- | --- |
| [ai/design-review.md](ai/design-review.md) | Engine, provider ladder, keys, storage, UI, and the rules it follows |
| [ai/web-research-2.5.1.md](ai/web-research-2.5.1.md) | How live web research works and what it may claim |
| [ai/design/](ai/design/) | Design drawings, as self-contained HTML pages: `ai-tab-designs`, `chat-table`, `chat-media-2.4.6`, `search-model-picker-2.4.9`, `title-page-ai-2.4.9`, `unified-search-ai-2.4.9`, `ask-ai-2.4.9`, `ai-keys` |

## Audits and performance

Newest first. Each one records what was measured, what was changed, and what was deliberately left
alone.

| Document | Covers |
| --- | --- |
| [audits/audit-3.4.1.md](audits/audit-3.4.1.md) | Round 21: provider/model switching that sticks, voice search in the Discover bar, the hero-to-page seam, house style |
| [audits/audit-3.4.0.md](audits/audit-3.4.0.md) | Round 20: provider-native web search (Groq's browser tool), reasoning kept out of the answer |
| [audits/audit-3.3.0.md](audits/audit-3.3.0.md) | Round 19: real search box, page reader, browsing — and why Google's web results need a key |
| [audits/audit-3.2.0.md](audits/audit-3.2.0.md) | Round 18: the assistant's tool loop, catalog metadata, the details page restored |
| [audits/audit-3.1.0.md](audits/audit-3.1.0.md) | Round 17: Wikimedia's 429, query resolution, Nuvio's hero geometry and feather |
| [audits/audit-3.0.0.md](audits/audit-3.0.0.md) | Round 16: Nuvio's three background modes, thumbnail-blur backdrop, provider cooldowns |
| [audits/audit-2.9.0.md](audits/audit-2.9.0.md) | Round 15: Gemini's hidden tool call, live IMDb/News facts, visible Cinematic mode |
| [audits/audit-2.8.0.md](audits/audit-2.8.0.md) | Round 14: provider-native web search, badge pack latency/stability, banner removal |
| [audits/audit-2.7.0.md](audits/audit-2.7.0.md) | Round 13: web research path, Continue Watching artwork, Details background mode, screenshots |
| [audits/audit-2.6.1.md](audits/audit-2.6.1.md) | Round 12: hero billboard mixes every chosen catalog instead of one |
| [audits/audit-2.6.0.md](audits/audit-2.6.0.md) | Round 11: helmet brand identity, launcher icon set, art refresh, release verification |
| [audits/audit-2.5.8.md](audits/audit-2.5.8.md) | Round 9: full-app audit, assistant token spend, streaming smoothness |
| [audits/perf-audit-2.5.6.md](audits/perf-audit-2.5.6.md) | Rounds 4–8: catalogs, hero, transitions, playback |
| [audits/audit-2.5.6.md](audits/audit-2.5.6.md) | 2.5.6 bug hunt |
| [audits/audit-2.5.5.md](audits/audit-2.5.5.md) | 2.5.5 bug hunt |
| [audits/debug-pass-2.5.1.md](audits/debug-pass-2.5.1.md) | 2.5.1 debug pass |
| [audits/revision-2.4.9.md](audits/revision-2.4.9.md) | 2.4.9 revision notes |

## Navigation and settings

| Document | Read it for |
| --- | --- |
| [nav-dock/nav-dock-2.5.0.md](nav-dock/nav-dock-2.5.0.md) | Floating pill dock, first version (with a browser preview) |
| [nav-dock/nav-dock-2.5.2.md](nav-dock/nav-dock-2.5.2.md) | Dock refinements |
| [nav-dock/nav-dock-2.5.3.md](nav-dock/nav-dock-2.5.3.md) | Dock, current behaviour |

## Research

| Document | Read it for |
| --- | --- |
| [research-live-subtitles-sttai.md](research-live-subtitles-sttai.md) | Live subtitles / speech-to-text: STT.ai API, Media3 audio tap, feasibility |

## Provenance

| Document | Read it for |
| --- | --- |
| [REVERSE_ENGINEERING_NOTES.md](REVERSE_ENGINEERING_NOTES.md) | Clean-room provenance and licence comparison |

## Assets

`assets/` holds the banner and the launcher icon used by the README; `screenshots/` holds captures of
the running app — Home, Details, Streams and MYTHOS AI — and nothing else: no renders, no mock-ups and
no invented artwork. Neither folder is part of the APK.
