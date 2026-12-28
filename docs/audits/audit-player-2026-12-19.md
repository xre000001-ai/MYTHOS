# MYTHOS player — deep read-only audit

**Date:** 2026-12-19
**Build audited:** `c1dd96d` (versionName `3.4.1`, versionCode `299`), clean tree
**Mode:** read-only. No source file was modified, no commit, no version bump.
**Scope:** every file in the app that participates in video playback — **28 files, 15,792 lines**.

---

## 1. Method

1. Enumerated the player surface with `grep -rl "ExoPlayer|Media3|androidx.media3|PlayerView"` → 28 files, `15,792` lines.
2. Read every file end to end. Large files (`MythosPlayerController.kt` 2,320 lines, `PlayerScreen.kt` 3,704, `PlayerComponents.kt` 1,716, `PngTsChunkStream.kt` 694) were read in slices so no line was skipped.
3. Traced the playback path in execution order, not file order (section 2), and re-checked each cross-file call site (`PlayerScreen → PlayerViewModel → controller → view`).
4. Verified the wiring of the platform-facing pieces (MediaSession, PiP, foreground service, key events) by grepping the whole repo for their entry points rather than trusting the in-file doc comments.
5. Test inventory: `core/player/src/test/...` — 7 files, **54 `@Test` methods** (section 6).

### What was actually executed, and what was not

| Item | Status |
|---|---|
| CI `testDebugUnitTest test` at `497bdda` | **Green** (run `52271309056`, job `161648783650`, `BUILD SUCCESSFUL` at 10:05:39Z) — this is the only real execution of the JVM player tests |
| Local `./gradlew :core:player:testDebugUnitTest` | **Not run.** The sandbox has 1 GB RAM and an empty Gradle dependency cache; Gradle + AGP configuration alone exceeds it. No result is claimed from it |
| On-device playback | **Not run.** Every device-impact statement below is a code-path deduction and is labelled as such |

Everything in section 3 is a *finding from reading*, not from a running build.

---

## 2. The playback path, step by step

### 2.1 Source resolution

`PlayerScreen` receives a `streamUrl` + `headers` + `subtitles` in a session object. The ranked mirror list lives in `PlayerViewModel` (`switchToNextFallbackSource`, `hasNextFallbackSource`) and is fed from the source resolver. The player itself never queries a provider; it consumes a ranked list and advances on failure.

- `PlayerViewModel._activeEngine` **defaults to `EXOPLAYER`** (`PlayerViewModel.kt`, field init) — every stream starts on ExoPlayer unless the user pinned MPV in settings.
- `tryAutoFailoverEngine(...)` fires **at most once per stream** and respects an explicit engine preference. ExoPlayer → MPV is therefore correct by default; MPV → ExoPlayer only happens if the user chose MPV explicitly and the engine still failed.

### 2.2 MediaSource construction (`PlayerMediaSourcePipeline.kt`)

| Input | Path |
|---|---|
| `.m3u8` / mpegurl MIME | `HlsMediaSource` with `allowChunklessPreparation` toggled by the error ladder, **`cache = null`** |
| `.png`/`.ts` chunk-relay ("png2webp" CDN) | `PngTsUnwrapDataSource` → `PngTsChunkStream` → progressive source |
| Everything else | progressive `DefaultMediaSourceFactory` **with** on-disk `CacheDataSource` |
| Sidecar subs | merged with `MergingMediaSource` |

`HlsParameterSetInitDataSource` wraps the HLS factory and rewrites a media playlist before Media3 parses it, injecting an `EXT-X-MAP` SPS/PPS init segment when the segments need one.

### 2.3 Decoder selection (`PlayerDecoderPipeline.kt`)

`buildCodecSelector` builds a selector list that ends with a **HEVC entry appended after the Dolby-Vision entries**, so on a device where the DV entry reports the codec as unsupported the HEVC decoder is the fallback. On decoder failure the controller forces `AUTO → SW` only for audio and AV1, and `SW → HW` once.

### 2.4 Controller (`MythosPlayerController.kt`)

Owns the `ExoPlayer` instance, three HTTP clients, all recovery state, and the error ladder. Key invariants:

- Two clients: `streamingHttp2Client` (no interceptors, no cache) and `streamingOkHttpClient` (headers/UA fallback). Different paths pick different clients.
- Timeouts: 15 s connect / 35 s read, 65 s read for loopback, `callTimeout(0)`.
- `onPlayerError` cascade, in order: png2webp → behind-live-window → UA challenge → IO recovery → shader unsupported → malformed-subtitle strip → chunkless-HLS disable → tolerant extractors → FFmpeg demuxer → manifest sniff (12 s probe on `probeExecutor`) → decoder fallback.
- IO recovery budget: `maxIoAttempts` = 2 when `AUTO`/`autoSwitch` transport, 0 on HTTP 502/503/504, else 1. `totalRecoveriesThisStream` resets only on URL change, `stopPlayback`, or `loadStream`.
- Rebuild (`FFmpeg`/decoder swap): capture tracks → `createPlayerInternal` → `prepareWithCurrentSource`; the old player is muted, then released on `mainHandler.post`; every observer guards `exoPlayer !== player`.

### 2.5 mpv path (`mpv/`)

All libmpv entry points are serialised on `Dispatchers.IO.limitedParallelism(1)`. `attachView` cancels in-flight jobs, `markClosing()`s the previous view and bumps `sessionGeneration`. `MpvStartupWatchdogPolicy` polls every 500 ms: surface 8 s, idle-after-load 8 s, stall 30 s (60 s for `.ts/.m2ts`), absolute 180 s (90 s after a slow probe). Natural end requires `duration > 5 s && position >= duration - 2 s`, guarded by `eofSeenClear`.

### 2.6 UI layer

`PlayerScreen` is one composable holding ~40 `remember`ed state values. It runs five long-lived effects: listener sync, lifecycle/brightness/orientation, telemetry + A-B loop + sleep timer + periodic save (500 ms tick), control auto-hide, and the two failover watchdogs. Gestures are three separate `pointerInput` blocks (hold-to-speed, tap/double-tap, side/drag).

### 2.7 Background, PiP, external player

- **PiP:** `MainActivity.buildPipParams()` + `setAutoEnterEnabled` on S+, `onUserLeaveHint()` on < S. Wired correctly through `MythosNavHost(onPlayerActiveChanged = ...)`.
- **Background:** *nothing* pauses playback on `ON_STOP`, and *nothing* starts a media session (finding **P0-1**).
- **External player:** `ExternalPlayerLauncher` builds an `ACTION_VIEW` intent with VLC/MX extras, falls back to a chooser, returns `false` on failure.

---

## 3. Findings

Severity: **P0** = feature absent / visibly broken · **P1** = high real-device impact · **P2** = real but situational · **P3** = polish.

### P0-1 — The media session service is never started. No notification, no lock screen, no Bluetooth controls.

`core/player/.../MythosMediaSessionService.kt` is complete and correct: it builds a `MediaSession` over `playerController.getOrCreatePlayer()`, rebinds on `playerFlow`, and releases in `onDestroy()`. Its own doc comment promises *"playback controls synced with Android lock screen, Bluetooth headsets, and system Picture-in-Picture actions."*

The manifest declares it (`AndroidManifest.xml:56-63`, exported, `foregroundServiceType="mediaPlayback"`, `MediaSessionService` intent filter).

But a repo-wide grep for `startForegroundService` / `startService` / `SessionToken` / `MediaController` returns **zero call sites**. Nothing ever starts or binds the service, and Media3 only spins a `MediaSessionService` up when a client connects or the system sends a media button to a registered receiver (none is declared).

Consequences on a real phone:

1. **No media notification** while playing — no play/pause from the shade.
2. **No lock-screen controls.**
3. **Bluetooth / headset buttons do nothing.** `MainActivity.onKeyDown` handles `KEYCODE_MEDIA_PLAY_PAUSE`, but only while the activity is focused and `isPlayerActive`; headset events never reach it without a session. `setHandleAudioBecomingNoisy(true)` still pauses on unplug, so that one *does* work.
4. **Android 14+ `mediaPlayback` FGS is declared but unused**, so background playback has no foreground service to justify it.

Also note the export: an exported `MediaSessionService` with the default `onConnect` accepts *any* installed app as a controller, including volume/seek/pause. Low severity on its own, but if this is ever wired up, `MediaSession.Callback.onConnect` should whitelist `ControllerInfo`.

### P1-2 — Nothing pauses on background. Audio keeps playing with no control surface.

`PlayerScreen` registers no `LifecycleEventObserver` / `ON_STOP` / `ON_PAUSE` handler (grep: zero hits in `ui/player/`). The only teardown hook is `DisposableEffect(activity)`'s `onDispose`, which fires when the composable leaves composition — not when the activity stops.

So with **auto-PiP disabled** (or on a device/OS where `enterPictureInPictureMode` fails), pressing Home leaves the stream playing:

- audio continues (correct for a media app), but
- there is **no notification and no headset control** (P0-1), and
- the only way to stop it is to reopen the app and hit pause, or wait for the sleep timer.

Recommended direction (not applied): either pause on `ON_STOP` when PiP did not take over, or finish P0-1 and keep playing deliberately.

### P1-3 — Subtitle offset is a no-op in MPV mode, and it re-downloads subtitles in ExoPlayer mode.

UI → `PlayerScreen.kt:3094-3148` mutates `subDelayMs`, then calls `viewModel.applySubtitleOffset(subDelayMs)`.

- `PlayerViewModel.kt:678` → `controller.applyExternalSubtitleOffset(offsetMs)` → `MythosPlayerController.kt:1877`, which **rewrites every external subtitle file** into `cache/mythos_subs` with shifted timestamps and re-prepares ExoPlayer sources. It is not engine-aware.
- The MPV setter exists and works (`MythosMpvSurfaceView.kt:414` `setSubtitleDelayMs` → `sub-delay`; `MpvPlayerController.kt:417`), and `MpvPlayerController.kt:199` re-applies `currentSubDelayMs` on attach — but **no UI call ever reaches it**, and `currentSubDelayMs` is never set from the panel. It stays `0`.

Real-device impact:

| Engine | Offset button | What happens |
|---|---|---|
| ExoPlayer | works | full subtitle files re-downloaded over the network on **every 50/100 ms tap**, written to cache, 12 h prune |
| MPV | **no visible effect at all** | `sub-delay` stays 0; the only way to get an offset is to set it, leave the player, come back (attach-time re-apply), and even then `currentSubDelayMs` was reset to 0 on the previous `stopAndRelease` |

The HUD even says `"Offset +300ms (external subs only)"`, which is accurate for ExoPlayer and misleading for MPV. Also, in MPV mode the ExoPlayer-side rewrite still runs: wasted network, wasted disk, wasted CPU.

### P1-4 — Periodic progress save writes to Room every 5 seconds and re-reads full history each time.

`PlayerScreen.kt` telemetry effect (tick counter, `tick % 10 == 0`, `delay(500)`) calls `viewModel.saveProgress(...)` every 5 s, plus once in `onDispose`.

`PlayerViewModel.saveProgress` (`:685`) bails on private viewing / live / blank id, but otherwise does a **full `observeHistory(profileId).first()`** collection to find one row, then upserts — on `persistScope`.

That is ~720 DB queries + upserts per hour of playback, each one collecting the entire watch history for the profile. On a phone with a large history this is measurable battery and jank; it is also the biggest single source of Room write amplification in the app. A direct `getProgress(profileId, mediaId)` DAO call would remove the `.first()` collection entirely.

### P2-5 — Dolby Vision devices can fall back to the plain HEVC decoder.

`PlayerDecoderPipeline.buildCodecSelector` appends the HEVC selector *after* the DV ones. On a device whose DV decoder reports unsupported for a DV profile 5/8 stream (common on some MediaTek/Exynos parts), the selector silently lands on the HEVC decoder, which may decode 8-bit DP or fail outright instead of the intended software/DV path. Worth a device test matrix, not a blind change.

### P2-6 — Two HTTP clients with different behaviour on the same stream.

`streamingHttp2Client` (no interceptors, `cache = null`) and `streamingOkHttpClient` (UA fallback, header handling) are both used by the media pipeline. A chunk-relay or HLS URL routed through the bare client loses the UA/header-fallback behaviour that the other path relies on, and headers applied to one are invisible to the other. Same for HLS (`cache = null`) vs progressive (disk cache): **seeking backwards in an HLS VOD re-downloads segments**, while the same title as progressive MP4 seeks from cache.

### P2-7 — `looksLikeManifestRelayUrl` matches the whole lowercased URL, including the query string.

`StreamPlaybackPolicy.kt`. Any signed CDN URL whose query contains `type=m3u8`, `format=mp4`, or a provider name trips the relay check even when the path is a plain segment host. The manifest sniffer then treats a normal URL as a relay and can route it down the wrong pipeline. Cheap fix: match on `substringBefore('?')` (same fix already used correctly in `MpvStartupWatchdogPolicy.limitsFor`).

### P2-8 — HLS playlist rewriting costs a thread per playlist open, on every live refresh.

`HlsParameterSetInitDataSource.open()` reads the entire playlist into memory (4 MiB cap, correctly enforced) and then runs `HlsParameterSetInit.withParameterSetInit(...)` inside `resultWithin(3_000)` — a **new daemon thread per playlist fetch**, plus a ranged fetch of the first segment's head. For a live HLS stream this repeats on every playlist reload (every 2–6 s). It is timeout-guarded and it fails safe (`null` → playlist served unmodified), but on live streams it is steady background work that no live stream benefits from. A cheap gate (run once per host per session, or skip when `EXT-X-MAP` is already present) would remove it.

### P2-9 — `PngTsUnwrapDataSource` header rewrite can drop the original `Content-Type`, and closes in the wrong order.

`read`/`close` in `PngTsUnwrapDataSource.kt`: the wrapper drops `Content-Length` correctly (returns `LENGTH_UNSET`), but when it rewrites the response headers it replaces `Content-Type` rather than only adding the corrected value, so a valid upstream MIME can be lost for demuxer sniffing. `close()` also clears `chunkStream` **before** closing upstream — if upstream `close()` throws, the chunk stream is already gone and a retry has nothing to close.

### P2-10 — mpv: `mediacodec-copy` is forced on any device with ≤ 4.5 GB RAM.

`MythosMpvSurfaceView.isLowRamDevice` treats ≤ 4.5 GB as low-RAM and forces `mediacodec-copy` (plus `vo=gpu` instead of `gpu-next` in the hi10p fallback). Most 4 GB mid-range phones from 2022–2024 are perfectly capable of zero-copy `mediacodec`; forcing copy mode costs a full extra frame copy per frame at 1080p — visible as heat and dropped frames, not as a crash. `ActivityManager.isLowRamDevice` (the platform flag) plus a size check would be a safer gate.

### P2-11 — mpv: `vo` is set twice in the hi10p fallback.

`MythosMpvSurfaceView.kt:405-410`: `setVo(videoOutput)` *and* `instance.setPropertyString("vo", videoOutput)`. `setVo` presumably already writes the property, so this is a redundant renderer re-init on a path that is already a last-resort fallback. Harmless, but it doubles the risk window on a slow device.

### P2-12 — mpv: `surfaceDestroyed()` does JNI holding `mpvLock` on the **main thread**.

`MythosBaseMpvView.kt:203-217` — `surfaceDestroyed` runs on the UI thread and synchronously `synchronized(mpvLock)` → `instance.setPropertyString("vo","null")`, `detachSurface()`. The usual teardown path is safe because `stopAndRelease()` calls `markClosing()` first, so `surfaceDestroyed` returns immediately. The exposure is the *other* case: the surface goes away while playback continues (app backgrounded, PiP resize, screen off), and the UI thread now blocks on a lock held by `surfaceExecutor` or inside a libmpv call. This is the one place in the mpv layer where an ANR is theoretically reachable.

### P2-13 — Single tap can seek instead of toggling controls, for 850 ms after a double-tap.

`PlayerScreen.kt:1003-1032`: `onTap` first checks `seekRippleSide != null` and, if the tap lands on the same third of the screen, performs a skip and returns. `seekRippleSide` is cleared 850 ms after the last double-tap (`PlayerScreen.kt:449-453`). The behaviour is intentional ("tap the ripple again to keep skipping") and there is no double-seek for one double-tap, because Compose distinguishes the two callbacks. It is just undiscoverable: during that window a tap that should reveal the controls skips 10 s instead.

### P3-14 — `ExternalPlayerLauncher` passes position as `Int`.

`putExtra("position", positionMs.toInt())`. Fine under 24.8 days; it will wrap silently rather than fail. VLC-only extras (`subs`, `subtitles_location`) are also sent to every chooser target, where non-VLC players ignore them — acceptable, but the "subtitle forwarding" toggle only truly works for VLC.

### P3-15 — Audio boost semantics are misleading in the UI.

`AudioDspEngine.applyVolumeBoost` maps `percent → (percent - 100) * 10` mB, capped at 1000 mB. So **100 % = 0 dB, 200 % = +10 dB ≈ 3.16× amplitude**, not "2×". The limiter only exists on the night-mode path, so at high boost with night mode off, clipping is possible on some devices (`LoudnessEnhancer` target gain is pre-limiter). The slider label invites users to expect a doubling.

### P3-16 — `applyNightMode` allocates a `Limiter` per call.

Cheap, but it runs on every night-mode change and every session re-attach; hoisting the constant is trivial.

### P3-17 — Track-count text can read "0 track(s)".

`PlayerScreen.kt:2851` — `subtitleTracks.size - 1` clamped with `coerceAtLeast(0)`; when a stream exposes dupe/"no" entries this shows a count that does not match the visible list.

### P3-18 — Startup watchdog counts whole-app traffic as progress.

The startup stall watchdog uses `TrafficStats.getUidRxBytes(myUid)` — all app sockets, including artwork/Coil loads happening on the same screen. A stream that is completely stalled but whose screen is still fetching posters will never be declared stalled until the 180 s hard cap.

---

## 4. What is *right* (worth not breaking)

- **Failover ladder ordering** is sensible: engine swap before mirror swap, and the mirror swap is bounded by `fallbackMaxSources` (1–10).
- **Progress-aware startup watchdog** compares buffer *growth* and RX delta instead of a fixed timer — this is the correct fix for slow 2–3 Mbps links and is genuinely better than a plain timeout.
- **`maxIoAttempts = 0` on 502/503/504** is correct: hammering a dead CDN edge makes it worse.
- **mpv serialisation** on a single-threaded dispatcher plus `sessionGeneration` guards is the right pattern for libmpv; the `markClosing()`-before-release ordering is why P2-12 is bounded.
- **`eofSeenClear`** correctly resolves the "EOF then seek" race that usually produces a bogus `ended` state.
- **`PngTsUnwrapDataSource` returning `LENGTH_UNSET`** is the only correct answer for a length-changing wrapper, and it is done right.
- **`resultWithin` failing safe to `null`** (serve the original playlist) means the SPS/PPS machinery can never break a stream that would otherwise play.
- **`AspectRatioFrameLayout` modes**, insets handling, and the "rotating never pauses video" lifecycle split (screen-level effect vs orientation-only effect) are correctly separated.

---

## 5. Cross-engine parity matrix

| Feature | ExoPlayer | MPV | Verdict |
|---|---|---|---|
| Audio delay | `AudioDelayMediaSource` (`audioDelayUs`, live) | `audio-delay` property | both work |
| Subtitle offset | full file rewrite + re-prepare | setter exists, never called | **broken on MPV** (P1-3) |
| SDH strip | `SubtitleSdhFilter` | `sub-filter-sdh` (silently absent if the filter is missing from the build) | near-parity |
| Temp subtitle show-on-rewind | track selector override | `sub-visibility` | parity |
| Track list | Media3 `Tracks` | `track-list` snapshot, 4 s refresh | parity, different latency |
| Decoder fallback | AUTO→SW (audio/AV1), SW→HW once | `hwdec` mode + hi10p fallback | parity |
| Background control | none | none | **absent for both** (P0-1) |

---

## 6. Test coverage

| File | Tests | Covers |
|---|---|---|
| `StreamPlaybackPolicyTest.kt` | 18 | URL classification, permanent vs transient HTTP, seek clamping |
| `PngTsChunkStreamTest.kt` | 18 | chunk framing, PNG/TS unwrap edge cases |
| `HeaderFallbackDataSourceTest.kt` | 5 | primary→alternate on HTTP error, non-HTTP failure, pre-open URI/headers |
| `SubtitleOffsetHelperTest.kt` | 5 | offset application / external-only detection |
| `SubtitleSdhFilterTest.kt` | 4 | SDH cue stripping |
| `AnimeShaderEffectTest.kt` | 2 | no-op / enabled decisions |
| `SubtitleSyncCalculatorTest.kt` | 2 | sync-by-ear arithmetic |

**Total 54; all green in CI at `497bdda`.**

Untested and untestable-as-written (pure logic currently welded to Android types):

| Area | Why it matters | Suggested seam |
|---|---|---|
| `MpvStartupWatchdogPolicy` | it *is* pure logic, just not covered — the 90 s/180 s branches have no test | add tests, no refactor needed |
| `HlsParameterSetInit` (325 lines) | playlist rewriting is string logic with a real failure mode; only reachable via a live network source today | extract the rewrite to a pure function taking `(playlist, baseUri, headFetcher)` |
| `AudioDspEngine` boost mapping | the 100→0 dB / 200→+10 dB confusion would have been caught by a 3-line test | extract `percentToMillibels(pct)` |
| `looksLikeManifestRelayUrl` false positive (P2-7) | a URL-splitting regression test | already in `StreamPlaybackPolicy`, just add the case |
| `MythosPlayerController` error ladder | the single most complex logic in the app, entirely uncovered | extract the "which recovery next" decision into a pure policy object (same pattern already used for `StreamPlaybackPolicy`) |

---

## 7. If anything is fixed, this order

1. **P0-1** start the session service from the player screen (and add `onConnect` filtering). One-line change, unlocks notification + lock screen + headset.
2. **P1-2** decide the background policy (pause on `ON_STOP` without PiP, or keep playing now that #1 exists).
3. **P1-3** make the offset path engine-aware: route to `mpvController.setSubtitleDelayMs` when MPV is active, and stop re-downloading subtitle files on every tap in ExoPlayer.
4. **P1-4** direct DAO read in `saveProgress`; drop the 5 s write to 15 s.
5. **P2-7 / P2-10 / P2-11** small, contained, low risk.
6. **P2-5 / P2-6** need device evidence before touching — do not change blind.

---

## 8. Note on provenance

Several mpv files state in their headers that they are a *direct port of NuvioTV's implementation (GPL-3.0)*. If MYTHOS is distributed under a different licence, that derivation needs to be reconciled before a public release — unchanged from the note in `audit-3.4.1.md`.

---

*Read-only audit. No files in the repo were modified; `git status` is clean at `c1dd96d`.*
