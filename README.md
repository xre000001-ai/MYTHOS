<div align="center">

<img src="docs/assets/mythos_icon_512.png" alt="MYTHOS Icon" width="96" />

# MYTHOS

**Borderless, OLED-first Android cinema & live media hub — bring your own sources.**

Clean-room synthesis of modern mobile streaming architecture in **Kotlin**, **Jetpack Compose**, and **Media3 ExoPlayer** — engineered with a **zero-box, Netflix-grade visual surface**.

[![CI](https://img.shields.io/badge/CI-GitHub%20Actions-2088FF?style=flat-square&logo=githubactions&logoColor=white)](.github/workflows/ci.yml)
[![Release](https://img.shields.io/badge/Release-APK%20%2F%20AAB-E50914?style=flat-square&logo=android&logoColor=white)](.github/workflows/release.yml)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.0-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![Media3](https://img.shields.io/badge/Media3-1.8.0-3DDC84?style=flat-square&logo=android&logoColor=white)](core/player)
[![Version](https://img.shields.io/badge/version-3.4.1-E50914?style=flat-square)](https://github.com/xre000001-ai/MYTHOS/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-F59E0B?style=flat-square)](LICENSE)

[Architecture](ARCHITECTURE.md) · [AI Design](docs/ai/design-review.md) · [Audits](docs/README.md) · [Reverse-Engineering Notes](docs/REVERSE_ENGINEERING_NOTES.md) · [Plugin Spec](docs/PLUGIN_SPEC.md) · [Contributing](CONTRIBUTING.md) · [DMCA](DMCA.md)

**[⬇ Download the latest APK](https://github.com/xre000001-ai/MYTHOS/releases/latest)** — `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`, `universal`, and `.aab`, with `SHA256SUMS.txt` and a ProGuard `mapping.txt` beside them.

</div>

---

## Philosophy: Zero Boxes. Pure Cinema.

MYTHOS strips away rigid card borders, heavy grey containers, and visual clutter:

- **True OLED Void (`#060608`)** — edge-to-edge full-bleed artwork blending seamlessly into pitch black with multi-stop directional scrims.
- **Dynamic Ambient Tinting** — hero color mood softly bleeds into the canvas as you swipe.
- **Translucent Floating Pill Dock** — soft translucent dock that floats over the artwork instead of boxing it in
- **Liquid Glass Effects** — `Off` / `Dark` / `Balanced` / `Vivid` strength for the player's floating controls (shape and layout never move, only the glass)
- **Typography-First Hierarchy** — razor-sharp weight contrast and 2dp hairline progress strips instead of boxed metadata badges.

> **Important:** MYTHOS is a **neutral, bring-your-own-source media player**. It does not host, bundle, index, or link to copyrighted media, nor does it include DRM circumvention. Users connect their own local files, self-hosted Jellyfin/WebDAV servers, open M3U/XMLTV playlists, or HTTPS addon manifests.

---

## Zero-Box Visual Showcase

<div align="center">
  <img src="docs/screenshots/home_desktop.jpg" alt="MYTHOS Home UI" width="100%" />
  <br />
  <sub>Every picture below is a capture of the running app — Home, Details, Streams and MYTHOS AI.</sub>
  <br /><br />
  <img src="docs/screenshots/home_mobile.jpg" alt="MYTHOS Home — hero billboard and rails" width="24%" />
  <img src="docs/screenshots/home_rails.jpg" alt="MYTHOS Home — catalog rails and dock" width="24%" />
  <img src="docs/screenshots/details.jpg" alt="MYTHOS Details page" width="24%" />
  <img src="docs/screenshots/streams.jpg" alt="MYTHOS Streams — resolution, HDR and audio per source" width="24%" />
  <br />
  <img src="docs/screenshots/ai_chat.jpg" alt="MYTHOS AI chat" width="24%" />
</div>

---

## Feature Highlights

### Cinema UI & Discovery
- Full-bleed **Hero Carousel** with smart horizontal framing and optional rounded-card mode
- Cleaner **Continue Watching** 16:9 tiles with toggleable titles & badges
- Instant **Discover** search with floating translucent genre chips and adaptive poster grids
- **Details View** with full-width Play/Resume CTA, borderless icon action row, 1–10 star rating, and sortable **Episode Navigator**
- **4 Accent Themes** — Obsidian Vermilion, Champagne Cinema, Arctic Titanium, Emerald Noir

### Assistant (bring your own key)
- **No account, no server of ours** — the assistant calls the provider *your* key belongs to, so nobody but you and that provider sees a message
- **Providers** — Groq, Google Gemini, OpenAI, Anthropic, OpenRouter, Mistral, Cerebras, Z.ai and any OpenAI-compatible base URL, with real provider marks and a per-provider multi-key ring that fails over on a bad key
- **Model selection** — the picker lists only providers that have a key, and only chat models the provider itself returned for that key
- **Streaming answers** with Markdown: headings, lists, tables, fenced code with copy, inline links, link cards, generated images, selectable text
- **Live web research** — a question worth looking up is grounded in the open web (plus an encyclopaedia fallback) and cited by URL; a follow-up on the same subject reuses what was already read instead of paying for it twice
- **AI search row** — a sentence becomes real catalogue titles, resolved through your own addons; nothing the addons cannot open is ever drawn as a card
- **Zero idle spend** — Stop cancels the request itself, a stopped turn is not retried, a query that failed is not re-asked by typing, and the history is trimmed to the model's own context window before the first attempt
- **Diagnostics** — a live request log (method, host, status, ms, token counts) so a failure can be read instead of guessed at

### Library, Catalogs & Hero
- **Per-catalog switches** — every catalog row keeps its own **Posters / Landscape / Off** pick, plus bulk **all on / all off**
- **Dedicated Hero page in Settings** — choose which catalogs feed the hero, how many slides, and every other hero control; not limited to a single source
- **One-line catalog headings** — the heading is the catalog name plus its type, never the addon name twice
- **Display-only changes stay display-only** — toggling a catalog never triggers a refetch of the home screen

### Media3 Playback & Audio DSP Engine
- **Gesture Controls** — left vertical swipe for Brightness, right vertical swipe for **Volume + Boost (up to 200%)**, horizontal swipe-to-seek (toggleable)
- **Audio DSP (`AudioDspEngine`)** — `LoudnessEnhancer` software boost + `DynamicsProcessing` **Night Mode** dialogue lift (`+6 dB`, `+10 dB`, `+15 dB`)
- **HLS / DASH Quality Chooser** — live adaptive track override selector
- **Subtitle Styling & Sync-by-Ear** — adjustable opacity, per-line vs. single-box background, shadow strength, outline blur, and interactive `Heard` / `Saw` millisecond offset calibration
- **Picture-in-Picture (PiP)** auto-enter on minimize + **Media3 `MediaSessionService`**
- **Hardware Keyboard Shortcuts** — `Space`, `←/→`, `↑/↓`, `Esc`
- **Ended-Early Guard** & **Private Viewing** mode (plays without touching history or trackers)
- **Skip Intro** right-edge pill + **Playback Info HUD**

### Bring-Your-Own Sources & Live TV
- **Smart Stream Ranker (`SmartStreamRanker`)** — device-aware scoring using `ActivityManager` RAM, `MediaCodecList` hardware HEVC/AV1 decoders, `Display.HdrCapabilities` (Dolby Vision/HDR10+/HDR10/HLG), cellular data-saver state, preferred audio language, and pinned sources — with full score-factor explanations
- **Live TV & EPG** — RFC-style **EXTM3U / M3U8 parser** (`tvg-id`, `tvg-logo`, `group-title`, `url-tvg`, `#EXTVLCOPT`), **Xtream Codes API** client, and streaming **XMLTV pull-parser** (`.xml` & `.xml.gz`). Live dock tab auto-appears only when configured
- **Self-Hosted Remotes** — **Jellyfin** REST client & **WebDAV** `PROPFIND` scanner
- **Sandboxed Addon Manifests** — strict declarative HTTPS JSON protocol (`docs/PLUGIN_SPEC.md`) with zero arbitrary code execution
- **Offline & Handoff** — offline download queue orchestrator, and an external-player handoff (`ACTION_VIEW` chooser) for anything this app cannot decode itself

### Profiles & Insights
- Multi-profile Room database with PIN / **BiometricPrompt** lock support
- **Taste DNA** profile activity breakdown & genre affinity bars
- Bring-your-own API key **TMDB** client & tracker sync hooks

---

## Architecture (9 Modules)

```mermaid
flowchart TB
    APP[":app (Compose UI + Navigation + Hilt)"]
    DS[":core:designsystem (Zero-Box OLED + Hero Scrim + Dock)"]
    PREF[":core:preferences (DataStore)"]
    DB[":core:database (Room v1)"]
    PLAYER[":core:player (Media3 ExoPlayer + AudioDSP + PiP)"]
    SOURCES[":core:sources (Ranker + M3U + XMLTV + Jellyfin + WebDAV + Addon)"]
    DL[":core:downloads (Queue / WorkManager)"]
    NET[":core:network (Ktor + OkHttp + TMDB)"]
    MODEL[":core:model (Pure Kotlin Domain)"]

    APP --> DS & PREF & DB & PLAYER & SOURCES & DL & NET & MODEL
    DS --> MODEL
    PREF --> MODEL
    DB --> MODEL
    PLAYER --> MODEL
    SOURCES --> NET & MODEL
    DL --> MODEL
    NET --> MODEL
```

See [ARCHITECTURE.md](ARCHITECTURE.md) for module responsibilities, threading model, and state flows.

---

## Clean-Room Engineering & License Compatibility

MYTHOS was designed as a **100% original clean-room codebase** after studying architectural concepts and user workflows across two public open-source media projects (`NuvioMobile-Enhanced`, GPLv3; and `vega-org/vega-app`, Vega Noncommercial Share-Alike 1.0). Because those two projects use mutually incompatible licenses, **zero source code was copied** from either repository. MYTHOS is cleanly licensed under the **MIT License**.

Read the full comparison matrix in [docs/REVERSE_ENGINEERING_NOTES.md](docs/REVERSE_ENGINEERING_NOTES.md).

---

## Getting Started

### Prerequisites
- **Android Studio Ladybug / Meerkat** or newer
- **JDK 21** (Temurin / OpenJDK)
- **Android SDK 36** (`compileSdk 36`, `minSdk 26`, `targetSdk 36`)
- **AGP 8.13.2**, **Kotlin 2.3.0**, **Compose BOM 2025.02.00**
- **Node.js 20+** (optional, for the interactive web preview)

### Build the Android APK Locally
```bash
git clone https://github.com/<your-username>/MYTHOS.git
cd MYTHOS

# Run unit tests (SmartStreamRanker, M3uParser)
gradle testDebugUnitTest

# Assemble debug APK
gradle :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```

### Automated GitHub Actions APK Release
Push a semantic version tag and `.github/workflows/release.yml` automatically builds, signs (when secrets are set), checksums (`SHA256SUMS.txt`), and publishes the APK & AAB to **GitHub Releases**:

```bash
git tag v1.0.0
git push origin v1.0.0
```

Configure optional repository secrets for signed release builds:
- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

### Run the Interactive Web Preview
Explore MYTHOS's zero-box UI, live Smart Stream Ranker simulator, live M3U8 parser, and interactive video/audio/subtitle player right in the browser:

```bash
cd preview-web
npm install
npm run dev
```

---

## Project Layout

```text
MYTHOS/
├── app/                     # Jetpack Compose app shell: navigation, feature screens, AI panel, launcher icons
│   └── libs/                # Vendored AARs — libass, FFmpeg/AV1/MPEG-H decoders, ExoPlayer (see app/libs/README.md)
├── core/
│   ├── model/               # Pure Kotlin domain models
│   ├── designsystem/        # Zero-Box OLED theme, hero scrim, floating nav dock, shared components
│   ├── preferences/         # DataStore user preferences
│   ├── database/            # Room v1 entities & DAOs
│   ├── network/             # Ktor / OkHttp + neutral TMDB client
│   ├── sources/             # SmartStreamRanker, M3U/XMLTV/Xtream, Jellyfin, WebDAV, Addon + JUnit tests
│   ├── player/              # Media3 ExoPlayer, AudioDspEngine, Sync-by-Ear, MediaSessionService
│   └── downloads/           # Offline queue manager
├── preview-web/             # Interactive React + Vite + Tailwind web showcase
├── docs/                    # Index in docs/README.md
│   ├── ai/                  # Assistant design notes and design drawings
│   ├── audits/              # Audit and performance logs, one per round
│   ├── nav-dock/            # Navigation dock history
│   └── assets/, screenshots/  # Images used by this README (not shipped in the APK)
└── .github/                 # CI & Release APK workflows, issue/PR templates, Dependabot
```

---

## Documentation

| Document | What is in it |
| --- | --- |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Module responsibilities, threading model, state flows |
| [docs/README.md](docs/README.md) | Index of every document in `docs/` |
| [docs/BRAND.md](docs/BRAND.md) | The brand mark: palette, icon geometry, asset map |
| [docs/audits/audit-3.4.1.md](docs/audits/audit-3.4.1.md) | Round-21 audit: a provider switch that stays switched, voice search, the hero's seam |
| [docs/audits/audit-3.4.0.md](docs/audits/audit-3.4.0.md) | Round-20 audit: the providers' own web search, and thinking that stays out of the answer |
| [docs/audits/audit-3.3.0.md](docs/audits/audit-3.3.0.md) | Round-19 audit: a real search box, a page reader, and browsing from page to page |
| [docs/audits/audit-3.2.0.md](docs/audits/audit-3.2.0.md) | Round-18 audit: the assistant's own tools, and the details page restored |
| [docs/audits/audit-3.1.0.md](docs/audits/audit-3.1.0.md) | Round-17 audit: Wikimedia's 429, query resolution, Nuvio's hero geometry and feather |
| [docs/audits/audit-3.0.0.md](docs/audits/audit-3.0.0.md) | Round-16 audit: Nuvio's three background modes, thumbnail-blur backdrop, provider cooldowns |
| [docs/audits/audit-2.9.0.md](docs/audits/audit-2.9.0.md) | Round-15 audit: Gemini's hidden tool call, live IMDb/News facts, visible Cinematic mode |
| [docs/audits/audit-2.8.0.md](docs/audits/audit-2.8.0.md) | Round-14 audit: provider-native web search, Stream badge pack latency/stability, banner removal |
| [docs/audits/audit-2.7.0.md](docs/audits/audit-2.7.0.md) | Round-13 audit: web research, Continue Watching artwork, Details background mode, real screenshots |
| [docs/audits/audit-2.6.1.md](docs/audits/audit-2.6.1.md) | Round-12 audit: hero billboard source mixing — the bug, the fix, the tests |
| [docs/audits/audit-2.6.0.md](docs/audits/audit-2.6.0.md) | Round-11 audit: helmet brand identity, art refresh, release verification |
| [docs/ai/design-review.md](docs/ai/design-review.md) | How the assistant is put together: engine, ladder, keys, storage, UI |
| [docs/audits/audit-2.5.8.md](docs/audits/audit-2.5.8.md) | Round-9 full-app audit: what was measured, what was fixed, what was left alone and why |
| [docs/audits/perf-audit-2.5.6.md](docs/audits/perf-audit-2.5.6.md) | Performance audit log for rounds 4–8 |
| [docs/research-live-subtitles-sttai.md](docs/research-live-subtitles-sttai.md) | Research memo: live subtitles / speech-to-text integration |
| [docs/PLUGIN_SPEC.md](docs/PLUGIN_SPEC.md) | Declarative addon manifest protocol |
| [docs/REVERSE_ENGINEERING_NOTES.md](docs/REVERSE_ENGINEERING_NOTES.md) | Clean-room provenance and license comparison |

---

## Version

Current: **3.4.1** (`versionCode 299`) — the model you pick is the model that answers, and it stays
picked: a catalogue refresh can no longer snap the selector back to the first id, a provider in
cooldown no longer loses its turn to another provider's default model, and the send is built from the
model captured at send time. The Discover page opens on its search bar — no heading, no layout
button — with a working voice mic in the field, and the details billboard now melts into the page
instead of stopping on a line.
Last published build: [3.4.1](https://github.com/xre000001-ai/MYTHOS/releases/tag/v3.4.1). Every release is built by `.github/workflows/release.yml` on a
`v*` tag; the APK split per ABI, the universal APK, the `.aab`, `SHA256SUMS.txt` and the ProGuard
mapping are attached to the GitHub Release.

---

## License

Licensed under the [MIT License](LICENSE) — © 2026 MYTHOS Contributors.
