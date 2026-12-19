# Clean-Room Reverse-Engineering & Architecture Synthesis Notes

## Context & Legal Guardrail
This document summarizes the **clean-room functional analysis** of two public open-source media player projects requested as architectural references:

1. **`luqmanfadlli/NuvioMobile-Enhanced`** — Unofficial fork of Nuvio Mobile (`cmp-rewrite`), built with Kotlin Multiplatform / Compose Multiplatform + ExoPlayer / libmpv. **License: GNU GPL v3.0.**
2. **`vega-org/vega-app`** — Cross-platform media player & casting app, built with React Native (`react-native-tvos`) + Expo SDK 57 + TypeScript + `react-native-video`. **License: Vega Noncommercial Share-Alike License 1.0.**

Because **GPL v3.0** and **Vega Noncommercial Share-Alike 1.0** have **mutually incompatible redistribution terms**, MYTHOS performs a **strict clean-room re-implementation**:
- Only high-level architectural concepts, UX workflows, and open standards (`EXTM3U`, `XMLTV`, `WebDAV PROPFIND`, `Jellyfin REST`, `Media3`) were studied.
- **Zero source files, assets, shaders, or proprietary scripts were copied.**
- MYTHOS ships under the permissive **MIT License**.

## Feature-by-Feature Synthesis Matrix

| Capability | Concept Observed in Nuvio Enhanced | Concept Observed in Vega App | MYTHOS Clean-Room Design (`app.mythos`) |
| --- | --- | --- | --- |
| **Core Stack** | Kotlin + Compose Multiplatform + `libass`/`MPVKit` | React Native + Expo + NativeWind + `react-native-video` | Pure Native Android **Kotlin 2.1 + Jetpack Compose + Media3 1.5.1** (smallest APK, zero JS bridge overhead) |
| **Visual Language** | Full-bleed hero, dynamic tint, experimental frosted glass | Dark streaming layout, bottom sheets, TV nav | **Zero-Box OLED `#060608`** — zero card borders, floating translucent pill dock, API 31+ `RenderEffect` blur |
| **Smart Stream Selection** | Hardware decode, HDR, RAM, data-saver & audio-lang ranking | Provider aggregation & external downloader | Pure JVM **`SmartStreamRanker`** + `DeviceCapabilityProbe` with transparent `ScoreFactor` explanations & JUnit tests |
| **Audio & Subtitles** | Volume boost >100%, Night Mode (+6/+10/+15 dB), per-line sub bg, outline blur, Sync-by-Ear | Embedded track switching on Cast | **`AudioDspEngine`** (`LoudnessEnhancer` + `DynamicsProcessing`) + **`SubtitleSyncCalculator`** |
| **Live TV & EPG** | M3U, Xtream, Stalker, XMLTV `.xml`/`.xml.gz` | General network stream playback | **`M3uParser`**, **`XtreamClient`**, streaming **`XmltvParser`** (DRM key-bypass directives intentionally omitted) |
| **Remote / Local Sources** | WebDAV, addon catalogs, cloud poster grouping | Local, WebDAV, Plex, Jellyfin, sandboxed user scripts | Unified **`MythosSourceAdapter`** + `JellyfinClient`, `WebDavClient`, HTTPS JSON-only **`AddonManifestClient`** |
| **Casting & Handoff** | External Android player chooser | Google Cast / DLNA + remuxer | **`CastManager`** interface + external player `Intent.ACTION_VIEW` chooser |
| **Profiles & Privacy** | Multi-profile, PIN/Biometric, Taste DNA, Private Viewing | Watchlist & Trakt/AniList/MAL | Room v1 schema, BiometricPrompt permission, Taste DNA chart, `privateViewing` & `shouldMarkWatched` guard |
| **Build & Release** | Gradle flavors + AltStore/GitHub releases | GitHub Actions draft builds | Automated `.github/workflows/ci.yml` + tagged `.github/workflows/release.yml` with SHA-256 checksums |

## Intentional Omissions (Safety & Compliance)
- No DRM license/key circumvention (`ClearKey`/`Widevine` key-extraction directives are ignored).
- No bundled third-party scrapers or remote executable JavaScript plugins.
- No hardcoded TMDB/Trakt API keys or copyrighted media content.
