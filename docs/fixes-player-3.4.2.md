# Player fixes — 3.4.2 (uncommitted, not pushed)

Everything from `bug-register-player.md` that can be fixed without a device in hand. Nothing has been
pushed, tagged or released; the tree is dirty on purpose.
**versionCode 300 · versionName 3.4.2.** 15 files, +258/−75.

---

## 1. What changed, per bug

| Bug | File | Change |
|---|---|---|
| **PB-01** no media session | `MythosPlayerController.kt`, `MythosMediaSessionService.kt`, `PlayerScreen.kt`, `PlayerViewModel.kt` | `startMediaSessionService()` is called from the player's `onIsPlayingChanged` the first time playback actually runs, `stopMediaSessionService()` from `onCleared()`. The service now stops itself in `onStartCommand` if it has no session, so a start can never leave a foreground service with nothing to show. |
| **PB-02** no pause on background | `PlayerScreen.kt` | New `DisposableEffect` on the lifecycle: `ON_STOP` pauses unless PiP holds the activity. |
| **PB-03** subtitle offset dead on MPV | `PlayerViewModel.kt` | `applySubtitleOffset` branches: MPV → `mpvController.setSubtitleDelayMs` (live `sub-delay`), ExoPlayer → the existing file-rewrite path. No more network round-trip per tap while libmpv owns playback. |
| **PB-06** single unverified TS sync byte | `PngTsChunkStream.kt` | `findTsSyncOffset` never returns an unverified offset: single-sync mode now requires the next packet's `0x47`, triple-sync mode is unchanged. |
| **PB-07** `EXT-X-MAP` without version 6 | `HlsParameterSetInit.kt` | New `withMinimumVersion6()` raises an existing `#EXT-X-VERSION` to 6, or inserts the tag after `#EXTM3U`. |
| **PB-08** Room write every 5 s + full history read | `PlayerScreen.kt`, `PlayerViewModel.kt`, `Daos.kt` | Save cadence 5 s → 15 s, and `saveProgress` uses the new `getEntry()` single-row query instead of `observeHistory().first()`. |
| **PB-09** volume vs amplification | `MythosMpvSurfaceView.kt` | One writer: `desiredVolumePercent` × `10^(db/20)` → clamped → `volume`. Both setters go through `pushCombinedVolume()`. |
| **PB-10** infinite scale on a zero-sized view | `MythosMpvSurfaceView.kt` | `resolveAspectScale` returns `1f to 1f` for `viewAspect <= 0` or non-finite. |
| **PB-11** "stretch" never stretched | `MythosMpvSurfaceView.kt` | `VERTICAL_STRETCH` / `HORIZONTAL_STRETCH` now scale one axis only. |
| **PB-15** `mediacodec-copy` on 4 GB phones | `MythosMpvSurfaceView.kt` | Low-RAM fallback threshold 4.5 GB → 3 GB; the platform `isLowRamDevice` flag stays authoritative. |
| **PB-16** `vo` written twice | `MythosMpvSurfaceView.kt` | Removed the duplicate `setPropertyString("vo", …)`; `setVo()` already writes it. |
| **PB-17** stale track cache | `MythosMpvSurfaceView.kt` | Cache entries carry `cachedAtMs` and expire after 2 s. |
| **PB-19** main-thread JNI in `surfaceDestroyed` | `MythosBaseMpvView.kt` | Detach is queued on the single-threaded surface executor (same queue as attach, so ordering holds); the main thread no longer takes `mpvLock`. |
| **PB-20** thread + segment fetch per HLS playlist open | `HlsParameterSetInitDataSource.kt` | Cheap text pre-check (`ENDLIST` present, no `MAP`, no `DISCONTINUITY`) before spawning the checking thread — live refreshes no longer pay for it. |
| **PB-21** close ordering | `PngTsUnwrapDataSource.kt` | Upstream is closed first, state cleared in `finally`. |
| **PB-22** position as `Int` | `ExternalPlayerLauncher.kt` | Clamped to `Int.MAX_VALUE` before the cast. |
| **PB-24** limiter per night-mode change | `AudioDspEngine.kt` | One lazy `peakLimiter`. |
| **PB-25** "0 track(s)" | `PlayerScreen.kt` | Counts `!it.isOff` instead of `size - 1`. |
| **PB-27** `bytes.size` instead of `length` | `PngTsChunkStream.kt` | `findFmp4BoxOffset` bounds each probe by `length`. |
| **PB-28** loose ADTS sniff | `PngTsChunkStream.kt` | Mask `0xF6` so a JPEG-style `0xFF 0xF?` is not read as AAC. |
| **PB-30** `"no"` reported as a selected track | `MythosMpvSurfaceView.kt` | New `selectedTrackId()` treats `"no"` as nothing selected, `"auto"` as mpv's current track. |
| **PB-12** relay URL matched the query | `StreamPlaybackPolicy.kt` | All fragments now matched against the path only. |
| **PB-05 / PB-18** skip prompt identity | `SkipModels.kt` | Manual prompt key is position-bucketed; `MANUAL_PROVIDER` constant; `skipsToPostCredits` is only true when a real post-credits interval exists. |
| **PB-23** boost shown as "BOOST" | `PlayerScreen.kt` | HUD shows the real gain: `Volume 150% (+5.0 dB)`. |

## 2. Malformed streams — new work in this pass

### 2a. `HlsPlaylistRepair` (new file, wired into every HLS playlist fetch)

`HlsParameterSetInitDataSource` already reads each playlist whole before Media3 parses it, so that
is where a broken playlist can be fixed. The repair is **conditional**: a playlist that is already
valid is served byte-for-byte with `changed == false`. A body that is not a playlist at all (HTML,
JSON, raw TS behind an `.m3u8` URL) is returned untouched so the existing manifest-sniff step can
still rescue it.

What it fixes, all of which currently end in `ParserException` → dead stream:

| Malformation | Repair |
|---|---|
| UTF-8 BOM / NULs before `#EXTM3U` | stripped |
| no `#EXTM3U` line at all | inserted, but only when the body really is a playlist (`#EXTINF`/`#EXT-X-` present) |
| blank line between `#EXTINF` and its URI | dropped |
| `#EXTINF:,` / `#EXTINF:` / `#EXTINF:abc,` | duration replaced with the playlist's median duration, else 10 s |
| `URI=abc` without the spec-mandated quotes (`EXT-X-KEY`, `EXT-X-MAP`, `EXT-X-MEDIA`) | quoted |
| missing `#EXT-X-TARGETDURATION` | inserted from the longest segment, after `#EXT-X-VERSION` when present |
| CRLF / stray surrounding whitespace | normalised (a trailing `\r` otherwise ends up inside the segment URL) |

New tests: `HlsPlaylistRepairTest` — 9 cases, including "a good playlist is untouched" and "an
HTML body is not turned into a playlist".

### 2b. A segment that is an error page now fails fast instead of stalling

`PngTsChunkStream` recognises a segment whose head is `<!doctype`/`<html`/`<head`/`<body`/`<div`/
`{`/`[` and throws `PngUnwrapException("… text response (HTML/JSON) …")`. That message is in
`isUnrecoverableImageSegmentError`, so the controller's ladder skips the recovery attempts and moves
straight to the next mirror — before this, a WAF block page went to the TS extractor and the player
sat in buffering until the stall watchdog fired.

### 2c. Live playlists no longer pay for the SPS/PPS check

A cheap text test (`ENDLIST` present, no `MAP`, no `DISCONTINUITY`) runs before the checking thread
is spawned, so a live refresh — which can never qualify — costs nothing.

## 3. Verified and deliberately not changed

| Item | Why |
|---|---|
| **PB-04** `shouldInspectSegment` at `position != 0` | Not a bug. The unwrapper cannot map byte offsets after stripping a header, and `PngTsChunkStreamTest:190` asserts the current behaviour on purpose. HLS segments always open at 0. |
| **PB-13** two OkHttp clients / HLS without disk cache | Changing which client or cache the media pipeline uses can only be validated on a device with real streams; a wrong guess breaks playback for every HLS user. |
| **PB-14** DV-then-HEVC selector order | The current order is the safe one; the concern needs a DV handset to confirm. |
| **PB-01b** exported service accepts any controller | Needs `MediaSession.Callback.onConnect` + on-device checks that Assistant / Android Auto still connect. Flagged, not guessed. |
| **PB-26** whole-app `TrafficStats` in the stall watchdog | Android has no per-socket RX counter for this; changing the heuristic blind risks failing healthy slow streams. |
| **PB-29** tap-inside-ripple seeks | Intentional feature (tap the ripple again to keep skipping). Undiscoverable, not broken. |

## 4. Verification actually performed

The sandbox has no Gradle cache, so instead of guessing, the pure-Kotlin half of the player was
compiled and tested for real with a downloaded Kotlin 2.1.0 compiler and the JUnit console runner.
`androidx.media3.common.util.UriUtil` / `UnstableApi` were stubbed so `HlsParameterSetInit` could be
compiled too (the stubs live outside the repo).

```
kotlinc -cp <junit,truth,guava,kotlinx-serialization> \
  stubs + StreamPlaybackPolicy + PngTsChunkStream + HlsPlaylistRepair + HlsParameterSetInit \
  + SubtitleOffsetHelper + SubtitleSyncCalculator + their tests
junit-platform-console execute --select-package app.mythos.core.player

[ 71 tests found ] [ 71 tests successful ] [ 0 tests failed ]
```

| Suite | Result |
|---|---|
| `StreamPlaybackPolicyTest` (19) | green — the path-only relay matching keeps every existing case; +1 covering the long-tail containers added in §6 |
| `PngTsChunkStreamTest` (20) | green — 18 existing + 2 new (HTML error page, lone sync byte) |
| `HlsPlaylistRepairTest` (9) | green — new |
| `HlsParameterSetInitTest` (7) | green — new, pins the version-6 bump |
| `ManifestXmlCleanupTest` (9) | green — new in §6: BOM, NUL padding, junk banner, SmoothStreaming root, binary fragment | 
| `SubtitleOffsetHelperTest` (5), `SubtitleSyncCalculatorTest` (2) | green |
| `SkipModels` (`SkipIntervalRules`) | compiled + exercised by a scratch harness: manual key is now `manual_85_120` vs `manual_85_121`, provider constant, never auto-skipped, outro without a post-credits scene no longer claims the jump, real post-credits scene lands on `startMs`, intro still auto-skips |

### Two real bugs the verification caught (both fixed before this line was written)

1. **`HlsPlaylistRepair` did not report a blank line as a change** — it dropped the line but returned
   `changed = false`, so the caller served the original bytes and the repair never reached the
   parser. Found by `dropsBlankLineBetweenExtinfAndItsSegment` failing. The split's trailing empty
   element is now excluded before blank lines are counted.
2. **`LocalLifecycleOwner.current` was read inside the `DisposableEffect` block** — a `@Composable`
   read in a non-composable lambda, which does not compile. Moved into the composable body.

## 5. Still not compiled (Android / Media3 side)

These 12 files need the real Gradle build; they were reviewed line by line but no compiler touched
them:

`PlayerScreen.kt`, `PlayerViewModel.kt`, `MythosPlayerController.kt`, `MythosMediaSessionService.kt`,
`MythosMpvSurfaceView.kt`, `MythosBaseMpvView.kt`, `AudioDspEngine.kt`, `PngTsUnwrapDataSource.kt`,
`HlsParameterSetInitDataSource.kt`, `ManifestXmlCleanupDataSource.kt`,
`SeekPreviewThumbnailHost.kt`, `PlayerMediaSourcePipeline.kt`, `Daos.kt`, `ExternalPlayerLauncher.kt`,
`app/build.gradle.kts`.

APIs they use were checked against their call sites in the same files (`mpvController.pause()`,
`controller.startMediaSessionService()`, `TrackOption.isOff`, `WatchProgressEntity` in the DAO's own
package, `Service.START_NOT_STICKY`, `Context.startForegroundService` on minSdk 26, `SystemClock`).

Before shipping:

1. `./gradlew :core:player:testDebugUnitTest` — should now be **82 tests** (the 71 run here +
   5 `HeaderFallbackDataSource`, 4 `SubtitleSdhFilter` and 2 `AnimeShaderEffect`, which need Android /
   Media3 and were not run here).
2. Build + install, then: media notification appears and survives pause/resume, lock screen shows
   controls, Bluetooth pause works.
3. Home with auto-PiP off → playback pauses. In PiP → keeps playing.
4. MPV engine: subtitle offset moves subtitles; volume gesture and amplification no longer fight;
   VERTICAL/HORIZONTAL stretch visibly distorts.
5. A stream that used to need the SPS/PPS fix: `logcat -s HlsParameterSetInit` should still show
   "Added an SPS/PPS init segment".
6. A playlist the parser used to reject: `logcat -s HlsParameterSetInit` shows "Repaired a malformed
   HLS playlist".

## 6. Not HLS-only — the other containers now get the same treatment

The playback path was never HLS-only: `m3u8`, `mpd`, `ism`/`isml`, `ts`, `mkv`, `webm`, `mp4`/`mov`,
`flv` and `rtsp` all had a route, and DASH / SmoothStreaming / RTSP are real Media3 dependencies that
`DefaultMediaSourceFactory` picks by reflection. What was HLS-only was the **repair work**: every quirk
fix lived in the HLS branch, so the same CDN serving the same rubbish over DASH failed. Changed:

1. **`ManifestXmlCleanup` (new, pure, 9 tests).** Strips a UTF-8 BOM, NUL padding, leading whitespace,
   or an HTML/JSON banner in front of a DASH `MPD` or a SmoothStreaming `SmoothStreamingMedia` root.
   Returns `null` unless a real document root is in front of it, because a binary fragment is also
   full of NULs and stripping those would corrupt the segment.
2. **`ManifestXmlCleanupDataSource` (new).** Applies that to manifest URLs only
   (`.mpd`, `.ism`, `.isml`, `QualityLevels(...)`, or a `dash+xml`/`ms-sstr` response type), and only
   when the body round-trips through UTF-8. Everything else passes through byte for byte; a body over
   4 MiB is served as read and then streamed, never rewritten.
3. **`PlayerMediaSourcePipeline.buildDataSourceFactory`** gained a `wrapNetwork` hook, applied *under*
   the disk cache so the cache only ever stores repaired bytes. The non-HLS branch (progressive,
   DASH, SmoothStreaming) now runs `ManifestXmlCleanupDataSource(PngTsUnwrapDataSource(base))` — the
   same two layers the HLS branch has had since 3.4.2.
4. **`StreamPlaybackPolicy.mimeFromToken`** learned the containers the table never had: `.m4s` (every
   CMAF/DASH segment), `.3gp`/`.3g2`, `.m4a`, `.aac`, `.mp3`, `.ogg`/`.oga`, `.opus`, `.flac`, `.wav`,
   `.avi`. They were falling through to extractor sniffing, and `isCacheableVodUrl` treated them as
   uncacheable.
5. **`SeekPreviewThumbnailBubble`** stopped asking `MediaMetadataRetriever` for frames on manifests it
   cannot read — it now uses the same manifest detection as the player, so relay/extensionless
   manifests no longer stall one network request per scrub tick.

Known limits, deliberately not papered over:

- `.avi`, `.wmv`, `.mpg`, `.ogv`, `.rmvb` have **no Media3 extractor**. A guessed MIME does not make
  them play; they need the libmpv engine, and today they only reach it through the AUTO failover after
  an ExoPlayer parse failure. Pre-selecting the engine for those extensions is the next fix, and it
  needs a device run.
- An extensionless manifest URL still resolves to `null` MIME and recovers only via the
  parse-error → probe → re-prepare path (one guaranteed failed prepare per open). Widening
  `looksLikeManifestRelayUrl` beyond its host allow-list is the fix; it is a behaviour change on real
  servers, so it was left out of this pass.

## 7. The error screen (round 27)

The card a user gets when nothing plays was rebuilt around one idea: say what happened in words,
put the recovery that can actually work first, and never make the card itself the bug.

- **`PlayerErrorPresenter`** (new, pure, 11 tests) turns the controller's technical text into a
  title, one actionable sentence, a `kind`, and a `retryWorthwhile` flag. HTTP 403/404/429/5xx,
  network, decoder, parser, live-window, png2webp and MPV-startup failures all have their own
  wording; anything unknown still gets a usable headline.
- **`PlayerErrorCard`** (new composable) is height-capped and scrollable, so no button can be
  clipped off a landscape screen; the raw error moved behind *Details* with *Copy details*; every
  button is disabled for 1.4 s after a tap so a double tap cannot start two recoveries; promoted
  actions are ordered first.
- **`PlayerScreen`**: the inline card (95 lines of duplicated button wiring) is now a call to the
  composable, and the controls overlay is suppressed while an error is up. That last part is the
  actual reported bug: the overlay is composed after the card, so it painted over it and ate the
  taps.

Verified: 82 JVM tests green (`/home/user/.verify`). The card and the wiring are Compose/Media3 code
and remain **uncompiled here** — see `docs/audits/audit-player-errors-2026-12-19.md` §5 for the
five-step device check.

## 8. Second sweep — engine choice, gestures, and three policy lies

Eight more defects, all fixed (register §I):

- **Engine choice.** A temporary *Try EXO / Try MPV* tap from the error card no longer rewrites the
  saved engine preference (which used to disable automatic engine failover for the rest of the
  session), and changing source now keeps the engine that is actually working instead of falling
  back to ExoPlayer — the engine that had just failed.
- **Seek bar.** An interrupted drag (bar leaving composition mid-gesture) used to leave the player
  permanently "touching the timeline": invisible seek bar, controls that never auto-hide.
- **Runtime readout.** A VOD with an unknown duration no longer claims to be `● LIVE`
  (`00:05 / --:--` instead).
- **Manifest sniffing.** The body now beats the `Content-Type` header, so a DASH manifest served as
  `application/vnd.apple.mpegurl` is parsed as DASH.
- **Dolby Vision.** The MIME `video/dolby-vision` is no longer labelled HDR10.
- **Decoder ladder.** Escalating out of `AUTO` marks the hardware rung as spent, so the player stops
  rebuilding into the decoder that has just failed.
- **External player.** The *External* button says "No external player found" instead of doing
  nothing when no player is installed.

Verified: **83 tests, 83 passed, 0 failed** in `/home/user/.verify` (three of the eight are pinned by
new assertions). Everything UI-side remains uncompiled here and needs the device checklist in
`docs/audits/audit-player-errors-2026-12-19.md` §5.

## 9. Third sweep — state that survived too long

Five more, all fixed (register §J):

- **Skip segments** are cleared when the feature is disabled or the stream is left. They used to
  survive both, so the prompt appeared at positions from the previous video.
- **Rewatch counting** happens once per episode instead of once per 15-second progress tick (it
  could previously count a single rewatch twenty times).
- **The 8 MB receive window is actually applied.** It was only set on the no-argument
  `createSocket()`, which nothing calls — every real connection got a plain socket.
- **Hi10P detection** joins the hints before looking for markers, because "10-bit" lives in the
  title and "x264" in the file name; the old per-hint check never saw both.
- **The startup stall watchdog** now treats an advancing play position as progress, so it stops
  switching away from a stream that is playing (audio-only, or already fully buffered).

Verified: **86 tests, 86 passed, 0 failed** in `/home/user/.verify` (the Hi10P fix is pinned by 3
new tests).

## 10. Fourth sweep — a retry that reloaded into the same bad state

- **Retrying a source that failed on headers now actually retries cleanly.** `setMedia()` returned
  early whenever the incoming request matched the one already queued — which is precisely what a
  retry is. The early return sat above the header push, so mpv kept the header fields and aspect
  scale left behind by the failed attempt. The early return now re-applies the headers, refreshes
  the aspect scale and marks the track list stale; it still does not force a reload and does not
  re-select tracks, so a manual audio/subtitle choice is preserved.

### Also in this pass

- The pure rules underneath the player were pinned with tests rather than inspected by eye:
  skip-prompt lifetime and clamping, post-credits trimming, manual-fallback keys, per-type
  auto-skip, next-episode thresholds, airtime/premiere windows, still-vs-poster de-duplication,
  YouTube ID extraction, season/episode parsing, clock and remaining-time formatting, mime sniffing,
  loopback hosts, decoder naming and backoff.
- Every user-selectable bound was cross-checked against its clamp in code (watched threshold,
  next-episode percentage and minutes). All three survive: no option in the UI is silently rewritten.

Verified: **124 tests, 124 passed, 0 failed** in `/home/user/.verify` (JVM-pure Kotlin only; the
Android files — `PlayerScreen`, `PlayerViewModel`, `MythosPlayerController`, `MythosMpvSurfaceView`
— cannot be compiled here and their changes remain code-path deduction).

## 11. Fifth sweep — AUTO stopped trusting ExoPlayer with legacy containers

- **`.avi`, `.wmv`, `.flv`, `.mpg`, `.mpeg`, `.ogv`, `.rm`, `.rmvb`, `.divx`, `.vob` now start on
  mpv.** `AUTO` used to mean "ExoPlayer, always". Those containers are exactly what Media3's
  extractors struggle with, so the first load failed, an error appeared, and only the failover to
  mpv rescued playback — and with auto-failover switched off it never recovered. The new
  `StreamPlaybackPolicy.autoEnginePrefersMpv(url)` looks at the URL path only (query strings hold
  tokens, not containers), and the saved preference is left at `AUTO`. Everything else — MP4, MKV,
  WebM, TS, HLS, DASH — still starts on ExoPlayer, and an mpv failure still falls back.

Verified: **125 tests, 125 passed, 0 failed** in `/home/user/.verify` (the new engine rule is pinned
by one test that also proves a query string containing `type=avi` does not trigger it).

## 12. Sixth sweep — Play on a finished episode started at the credits

- **A watched episode now starts from the beginning.** The details screen looked up the stored
  per-episode position *before* checking whether the episode was already watched, and a completed
  item keeps its near-end progress row rather than being reset. Tapping Play on an episode the user
  had finished therefore opened the player at ~99 %, in the credits, with the Next Episode card
  already up. The Streams screen had always had the right order, so the same episode behaved
  differently depending on which button was used.
- The rule now lives in one place — `NuvioBehaviorPolicies.resolveResumePositionMs(isWatched,
  episodePositionMs, lastSessionPositionMs, isLastEpisode)` — and is covered by tests: watched wins
  over every stored position, a per-episode position wins over the last session's, the last session's
  position only applies to the episode that was actually being watched and only above 15 s, and a
  stored `0` never masks a usable last-session position.

Verified: **127 tests, 127 passed, 0 failed** in `/home/user/.verify`.

## 13. 3.4.3 — the playback service's foreground deadline

Reported crash: `RemoteServiceException: Context.startForegroundService() did not then call
Service.startForeground()` on a WALTON WALPAD_8G running Android 11, twice in two minutes.

- **The service now claims the foreground slot immediately.** `MythosMediaSessionService` used to
  leave that to Media3, which only posts a notification once it sees playback events on the session's
  player, and built the player and session on the main thread first — on a slow tablet that is enough
  to miss the five-second deadline, and a session bound to a non-playing player never gets a
  notification at all. `onCreate` now starts a low-importance placeholder notification (dedicated
  channel, media-playback foreground type) before doing anything else; Media3 replaces it with the
  real now-playing notification as soon as it has one. A ten-second grace check stops the service if
  nothing was ever loaded.
- **A refused foreground-service start no longer latches.** On API 31+ the start can be rejected
  when it comes from the background; the request flag is now cleared so the next playback tries again
  instead of silently running without a media notification for the rest of the process.

Known gap, unchanged: mpv playback still has no media notification or lock-screen controls — Media3
needs a `Player` and the mpv path is not one.

## 14. 3.4.4 — crash hardening around the playback service

- **A failure to build the player or the media session no longer crashes the app.** Both are created on
  the service's main thread, where an exception is uncaught; the service now gives up quietly instead.
- **The player-swap collector cannot take the process down.** Its scope has no exception handler, and
  swapping a player into a live session is exactly what throws when an engine is torn down mid-swap.
- **"Open in external player" works from an application context.** `Intent.createChooser` returns a new
  intent and drops the flags set on the inner one, so the chooser threw instead of opening anything.

Verified: **127 tests, 127 passed, 0 failed** in `/home/user/.verify`; CI green on the commit.

