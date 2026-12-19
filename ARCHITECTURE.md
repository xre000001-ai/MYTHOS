# MYTHOS Architecture Guide

## Design Principles
1. **Clean Modular Boundaries** — Pure domain models live in `:core:model` with zero Android dependencies, keeping business logic (e.g. `SmartStreamRanker`, `M3uParser`, `SubtitleSyncCalculator`) fast to unit-test on the JVM.
2. **Unidirectional Data Flow** — `MythosPreferencesRepository` and Room DAOs expose cold `Flow` streams; Compose screens render immutable state cleanly.
3. **Zero-Box Visual Discipline** — `:core:designsystem` enforces `#060608` OLED void backgrounds, transparent `outline` tokens, tonal scrims (`HeroAtmosphericScrim`), hairline progress strips, and opt-in `GlassSurface` blur (`RenderEffect` on API 31+).
4. **Neutrality by Construction** — No bundled media, no hardcoded API keys, no DRM bypass, and no arbitrary remote code evaluation in addon manifests.

## Module Responsibilities

| Module | Plugin | Key Classes | Purpose |
| --- | --- | --- | --- |
| `:core:model` | `kotlin-jvm` | `MediaItem`, `StreamCandidate`, `LiveChannel`, `EpgProgram`, `SubtitleStyleConfig` | Shared immutable domain contracts & kotlinx serialization |
| `:core:designsystem` | `android-library` | `MythosTheme`, `GlassSurface`, `HeroAtmosphericScrim`, `FloatingNavDock`, `HairlineProgressBar` | OLED zero-box tokens & reusable Compose primitives |
| `:core:preferences` | `android-library` | `MythosPreferencesRepository` | DataStore-backed UI, playback, subtitle & privacy settings |
| `:core:database` | `android-library` | `MythosDatabase`, `ProfileDao`, `WatchProgressDao`, `LibraryDao`, `SourceDao`, `LiveChannelDao` | Offline-first Room v1 persistence with exported schemas |
| `:core:network` | `android-library` | `NetworkModule`, `TmdbClient` | OkHttp/Ktor DI providers and user-keyed metadata enrichment |
| `:core:sources` | `android-library` | `SmartStreamRanker`, `DeviceCapabilityProbe`, `M3uParser`, `XmltvParser`, `XtreamClient`, `JellyfinClient`, `WebDavClient`, `AddonManifestClient` | BYO source adapters, Live TV/EPG parsing & device-aware stream scoring |
| `:core:player` | `android-library` | `MythosPlayerController`, `AudioDspEngine`, `SubtitleSyncCalculator`, `MythosMediaSessionService` | Media3 ExoPlayer wrapper, Night Mode DSP, volume boost & PiP session |
| `:core:casting` | `android-library` | `CastManager` | Cast/DLNA interface & Android external player chooser |
| `:core:downloads` | `android-library` | `MythosDownloadManager` | Queue management for offline transfers |
| `:app` | `android-application` | `MainActivity`, `MythosNavHost`, feature screens | Navigation, edge-to-edge host, PiP & keyboard command dispatch |

## Playback Lifecycle & Guards
1. `MainActivity` registers `onUserLeaveHint()` and `PictureInPictureParams` (16:9, auto-enter on API 31+) whenever `isPlayerActive` is true.
2. `MythosPlayerController` attaches `AudioDspEngine` when `onAudioSessionIdChanged` fires:
   - Volume > 100% engages `LoudnessEnhancer` (up to +1000 mB / 200%).
   - Night Mode engages API 28+ `DynamicsProcessing` pre-EQ vocal lift + limiter.
3. `shouldMarkWatched()` prevents aborted streams from falsely marking content watched (respects user threshold 80–99% and `privateViewing` flag).
4. Hardware key events (`Space`, `DPAD_LEFT/RIGHT`, `DPAD_UP/DOWN`, `Esc`) emit through `MainActivity.keyCommands` without mutating UI state directly.

## Security & Privacy Boundaries
- Cleartext HTTP is disabled globally via `network_security_config.xml`, except explicit local LAN hosts (`localhost`, `10.0.2.2`, `192.168.0.1`) for self-hosted servers.
- Addon manifests require `https://` and only return JSON metadata/stream descriptors.
- `mythos_secrets.xml` is excluded from Android cloud backup and device transfer rules.
