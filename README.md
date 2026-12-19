<div align="center">

<img src="docs/assets/mythos_banner.jpg" alt="MYTHOS Cinema Banner" width="100%" />

<br />

<img src="docs/assets/mythos_icon_512.png" alt="MYTHOS Icon" width="96" />

# MYTHOS

**Borderless, OLED-first Android cinema & live media hub — bring your own sources.**

Clean-room synthesis of modern mobile streaming architecture in **Kotlin**, **Jetpack Compose**, and **Media3 ExoPlayer** — engineered with a **zero-box, Netflix-grade visual surface**.

[![CI](https://img.shields.io/badge/CI-GitHub%20Actions-2088FF?style=flat-square&logo=githubactions&logoColor=white)](.github/workflows/ci.yml)
[![Release](https://img.shields.io/badge/Release-APK%20%2F%20AAB-E50914?style=flat-square&logo=android&logoColor=white)](.github/workflows/release.yml)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.0-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![Media3](https://img.shields.io/badge/Media3-1.5.1-3DDC84?style=flat-square&logo=android&logoColor=white)](core/player)
[![License: MIT](https://img.shields.io/badge/License-MIT-F59E0B?style=flat-square)](LICENSE)

[Architecture](ARCHITECTURE.md) · [Reverse-Engineering Notes](docs/REVERSE_ENGINEERING_NOTES.md) · [Plugin Spec](docs/PLUGIN_SPEC.md) · [Contributing](CONTRIBUTING.md) · [DMCA](DMCA.md)

</div>

---

## Philosophy: Zero Boxes. Pure Cinema.

MYTHOS strips away rigid card borders, heavy grey containers, and visual clutter:

- **True OLED Void (`#060608`)** — edge-to-edge full-bleed artwork blending seamlessly into pitch black with multi-stop directional scrims.
- **Dynamic Ambient Tinting** — hero color mood softly bleeds into the canvas as you swipe.
- **Translucent Floating Pill Dock** — optional **Glass UI** (`Off` / `Dark` / `Balanced` / `Vivid`) backed by Android 12+ `RenderEffect` blur.
- **Typography-First Hierarchy** — razor-sharp weight contrast and 2dp hairline progress strips instead of boxed metadata badges.

> **Important:** MYTHOS is a **neutral, bring-your-own-source media player**. It does not host, bundle, index, or link to copyrighted media, nor does it include DRM circumvention. Users connect their own local files, self-hosted Jellyfin/WebDAV servers, open M3U/XMLTV playlists, or HTTPS addon manifests.

---

## Zero-Box Visual Showcase

<div align="center">
  <img src="docs/screenshots/home_desktop.jpg" alt="MYTHOS Home Theater UI" width="49%" />
  <img src="docs/screenshots/home_mobile.jpg" alt="MYTHOS Mobile Android Preview" width="49%" />
  <br />
  <img src="docs/screenshots/smart_streams.jpg" alt="MYTHOS Smart Stream Ranker" width="32%" />
  <img src="docs/screenshots/player_dsp.jpg" alt="MYTHOS Player Audio DSP & Subtitles" width="32%" />
  <img src="docs/screenshots/livetv_epg.jpg" alt="MYTHOS Live TV & EPG" width="32%" />
</div>

---

## Feature Highlights

### Cinema UI & Discovery
- Full-bleed **Hero Carousel** with smart horizontal framing and optional rounded-card mode
- Cleaner **Continue Watching** 16:9 tiles with toggleable titles & badges
- Instant **Discover** search with floating translucent genre chips and adaptive poster grids
- **Details View** with full-width Play/Resume CTA, borderless icon action row, 1–10 star rating, and sortable **Episode Navigator**
- **5 Accent Themes** — Mythos Crimson, Electric Ice, Solar Amber, Emerald Void, Ultraviolet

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
- **Casting & Offline** — Google Cast / DLNA abstraction, external player intent handoff, and offline download queue orchestrator

### Profiles & Insights
- Multi-profile Room database with PIN / **BiometricPrompt** lock support
- **Taste DNA** profile activity breakdown & genre affinity bars
- Bring-your-own API key **TMDB** client & tracker sync hooks

---

## Architecture (10 Modules)

```mermaid
flowchart TB
    APP[":app (Compose UI + Navigation + Hilt)"]
    DS[":core:designsystem (Zero-Box OLED + GlassSurface)"]
    PREF[":core:preferences (DataStore)"]
    DB[":core:database (Room v1)"]
    PLAYER[":core:player (Media3 ExoPlayer + AudioDSP + PiP)"]
    SOURCES[":core:sources (Ranker + M3U + XMLTV + Jellyfin + WebDAV + Addon)"]
    CAST[":core:casting (Cast/DLNA + External Intent)"]
    DL[":core:downloads (Queue / WorkManager)"]
    NET[":core:network (Ktor + OkHttp + TMDB)"]
    MODEL[":core:model (Pure Kotlin Domain)"]

    APP --> DS & PREF & DB & PLAYER & SOURCES & CAST & DL & NET & MODEL
    DS --> MODEL
    PREF --> MODEL
    DB --> MODEL
    PLAYER --> MODEL
    SOURCES --> NET & MODEL
    CAST --> MODEL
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
- **Android SDK 35** (minSdk 26)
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
├── app/                     # Jetpack Compose app shell, Navigation, 7 feature screens, launcher icons
├── core/
│   ├── model/               # Pure Kotlin domain models
│   ├── designsystem/        # Zero-Box OLED theme, GlassSurface, HeroScrim, FloatingNavDock
│   ├── preferences/         # DataStore user preferences
│   ├── database/            # Room v1 entities & DAOs
│   ├── network/             # Ktor / OkHttp + neutral TMDB client
│   ├── sources/             # SmartStreamRanker, M3U/XMLTV/Xtream, Jellyfin, WebDAV, Addon + JUnit tests
│   ├── player/              # Media3 ExoPlayer, AudioDspEngine, Sync-by-Ear, MediaSessionService
│   ├── casting/             # Cast/DLNA abstraction & external player intent handoff
│   └── downloads/           # Offline queue manager
├── preview-web/             # Interactive React + Vite + Tailwind web showcase
├── docs/                    # Architecture notes, Plugin Spec, original cinema assets
└── .github/                 # CI & Release APK workflows, issue/PR templates, Dependabot
```

---

## License

Licensed under the [MIT License](LICENSE) — © 2026 MYTHOS Contributors.
