# Player, end to end — error path and decoder/formatter sweep (2026-12-19)

Scope: everything between "user taps a source" and "user sees an error card", plus the decoder,
renderer and format layers behind it. Written against head `c1dd96d` with the round-24/25/26 working
tree applied. Nothing here is committed or pushed.

Verification legend, used everywhere below:

- **RUN** — compiled and executed in `/home/user/.verify` (Kotlin 2.1.0, JUnit console 1.10.2).
- **READ** — reviewed line by line, no compiler touched it (Android / Media3 dependency).
- **OPEN** — found, not fixed in this pass.

---

## 1. The error screen — what was wrong

Six defects, all in the path a user is *most* likely to see on a bad night.

| # | Defect | Why it hurts | Fix |
|---|---|---|---|
| PB-37 | The controls overlay is composed **after** the error card, so when a playback failed mid-stream (not on first load) its scrims painted over the card and its full-size tap layer swallowed the card's button presses. | The recovery buttons appeared to do nothing. This is the "error UI is broken" report, literally. | `errorMsg == null` added to the controls overlay's visibility, plus a `LaunchedEffect(errorMsg)` that clears `controlsVisible` and closes any sheet. |
| PB-38 | The card was a plain `Column` in a `Box` with padding: 6 error lines + up to 6 buttons on a landscape phone (≈360 dp tall) overflowed the screen with no scroll. | Buttons clipped off the bottom = no way out except Back. | New `PlayerErrorCard`: width-capped at 460 dp, height-filled to 94 % of the player area and `verticalScroll`-able, so nothing can ever be out of reach. |
| PB-39 | Every button called its action directly. A double tap fired two recoveries. | Two `prepare()` calls racing on one player is exactly how a player ends up buffering forever. | Buttons are disabled for 1.4 s after a tap (`busy`, reset by `LaunchedEffect`), and the guard resets when the error text changes. |
| PB-40 | The headline **was** the technical string (`ERROR_CODE_IO_BAD_HTTP_STATUS · InvalidResponseCodeException: HTTP 403`). No advice, no copy, nothing actionable. | Users cannot tell a dead source from a bad network, so they retry the unplayable one. | New `PlayerErrorPresenter` (`core/player`, pure) maps the failure to `title` + `hint` + `kind` + `retryWorthwhile`; the raw text moved behind a "Details" disclosure with a "Copy details" button. |
| PB-41 | The error card always listed the same six buttons in the same order, whatever failed. | "Retry" was the most prominent button on a source that can never work. | Actions carry a `promoted` flag derived from `Advice.kind`; promoted ones are sorted first (stable). Network failure → *Switch HTTP*; decode failure → *Try SW+* / *Try MPV*; broken source → *Next Source*. |
| PB-42 | MPV reports its own failures as plain sentences ("MPV stayed idle after loading stream", "MPV surface timed out"), which the presenter would have classed as "unknown". | The one case where the other engine is the answer looked like a generic failure. | Dedicated rule → "The MPV engine could not start · …switch back to ExoPlayer", kind `DECODER`, which promotes *Try EXO*. |

### The mapping, verified

`PlayerErrorPresenter.summarize()` — 10 unit tests, **RUN**, green:

| Input | Title | Retry worthwhile |
|---|---|---|
| `…replaced by a 72 B image (png2webp)` | This source is broken | no |
| `…InvalidResponseCodeException: HTTP 403` | Access denied (HTTP 403) | yes |
| `HTTP 404` / `HTTP 410` | Not found (HTTP 404) | no |
| `HTTP 429` | Rate limited (HTTP 429) | yes |
| `HTTP 503` | Server error (HTTP 503) | yes |
| `SocketTimeoutException` / `UnknownHostException` / `ConnectException` / `SSLHandshakeException` | Network problem | yes |
| `DecoderInitializationException … OMX.qcom…` | This device cannot decode it | yes |
| `UnrecognizedInputFormatException` | Unsupported or damaged stream | yes |
| `MPV stayed idle …` | The MPV engine could not start | yes |
| empty / `ERROR_CODE_UNSPECIFIED` | Playback failed | yes |

Guard rails that were tested rather than assumed: a URL that merely contains `/403/` is **not** read
as an HTTP status, and no branch can return a blank title or hint.

---

## 2. The layers behind the error — what was checked

| Layer | What was checked | Verdict |
|---|---|---|
| `MythosPlayerController.onPlayerError` | Ordering of the recovery ladder: decoder-mode switch → FFmpeg demuxer → manifest sniff → chunkless-HLS retry → tolerant extractors → terminal error. Buffering is cleared **before** the error text is published (line 1495), so no spinner is left spinning behind the card. Every branch bumps `totalRecoveriesThisStream` and posts through `mainHandler` with a generation/identity re-check. | **READ**, clean |
| `MpvPlayerController` error paths | Every failure sets `_isBuffering = false` together with `_errorMessage` (167-278, 497). Startup has a surface watchdog and an idle watchdog. | **READ**, clean |
| Engine failover policy (`shouldAutoFailoverExoToMpv`) | Excludes the failures where the other engine cannot help (png2webp, HTTP 4xx/5xx, DNS, connection). Keeps decode/parse failures. | **READ**, clean |
| `PlayerDecoderPipeline` | DV Profile 7 → HEVC base-layer candidate merge (keeps the device's own decoders first); audio sink built with `AudioCapabilities` only when passthrough is on *and* downmix is off; downmix matrices registered for 1/4/6/8 → 2 and 8 → 6; two-stage fallback if an OEM sink throws; `setEnableDecoderFallback(true)`; SDH text filter wrapped around the real `TextOutput`. | **READ**, clean |
| `PlayerMediaSourcePipeline` | Format dispatch (see §3), extractor flags (TS/PSI tolerant, MP4/MKV/ADTS/MP3), cache layering, subtitle configuration stripping on the HLS path. | **READ**, clean |
| `PlaybackInfoSnapshot` badge | `classifyEngineBadge` + `buildQualityChips` are pure and covered by existing tests. | **RUN**, green |
| Player ticker (`LaunchedEffect(exoPlayer, isMpvActive)`, 500 ms) | A-B loop, sleep timer, media-session watchdog, progress save. State reads inside the loop go through snapshot state delegates, so they are live — no stale capture. Loop cannot outlive the screen (cancelled with the effect). | **READ**, clean |
| Error-state interactions | Loading overlay, pause overlay, rebuffer ring, skip buttons and the next-episode card all suppress themselves while `errorMsg != null`; the controls overlay now does too. | **READ**, verified by inspection |

---

## 3. Encoders / decoders / formats — where the coverage actually stands

- **Renderers:** MediaCodec (hardware), FFmpeg audio extensions, libgav1, libiamf, MPEG-H, libass
  subtitles, all discovered through `EXTENSION_RENDERER_MODE_ON/PREFER`. Nothing is missing from the
  factory; what is missing is *pre-selection* for containers ExoPlayer has no extractor for (§4).
- **Formats:** `m3u8`, `mpd`, `ism`/`isml` (SmoothStreaming), `ts`/`m2ts`, `mkv`, `webm`,
  `mp4`/`m4v`/`mov`, `m4s`, `3gp`, `flv`, `rtsp`, plus audio-only `m4a`/`aac`/`mp3`/`ogg`/`opus`/
  `flac`/`wav` now resolve to a MIME instead of `null` (round 26). `.avi` maps to
  `video/x-msvideo` for caching/selection, but Media3 has no AVI extractor — see §4.
- **Manifests:** HLS has `HlsPlaylistRepair`; DASH/SmoothStreaming now have `ManifestXmlCleanup`
  (BOM, NUL padding, junk before the root). Both are byte-identical passthrough when nothing is
  wrong.

---

## 4. Still open, in priority order

| # | Item | Why it is not fixed here |
|---|---|---|
| PB-43 | `.avi`/`.wmv`/`.mpg`/`.mpeg`/`.ogv`/`.rmvb` should *start* on libmpv instead of failing on ExoPlayer first (several seconds of black screen per open). | Changing engine pre-selection without a device run risks breaking the common case. |
| PB-44 | PiP shows no error state at all — an error in PiP leaves the last frame with nothing to act on. | PiP UI work is a product decision, not a bug fix. |
| PB-45 | The 500 ms position ticker updates state read by the entire 3.7 k-line screen, so the whole tree recomposes twice a second. Real, measurable jank on low-end devices; the fix is scoping the tick or `derivedStateOf` around the seek bar. | Needs `Layout Inspector`/profiling on a device to confirm and to prove the fix — refactoring blind here is how players break. |
| PB-46 | Extensionless manifest URLs still cost one failed prepare before the sniff retry (round-26 PB-35). | Behaviour change against real servers; needs a sample of the affected hosts. |

---

## 5. Test evidence

```
kotlinc -nowarn -cp <junit,truth,guava,kotlinx-serialization> -d out \
  <stubs> PlayerErrorPresenter StreamPlaybackPolicy PngTsChunkStream HlsPlaylistRepair \
  HlsParameterSetInit ManifestXmlCleanup SubtitleOffsetHelper SubtitleSyncCalculator <tests>

junit-platform-console execute --select-package app.mythos.core.player

[ 82 tests found ] [ 82 tests successful ] [ 0 tests failed ]
```

New in this pass: `PlayerErrorPresenterTest` (11). Round 26 added `ManifestXmlCleanupTest` (9) and
one `StreamPlaybackPolicyTest` case. Full list of suites and counts is in `docs/fixes-player-3.4.2.md`
§4/§6.

Under Gradle this should be **93 tests** (`82` here + `5` `HeaderFallbackDataSource` + `4`
`SubtitleSdhFilter` + `2` `AnimeShaderEffect`).

The error card itself, the wiring into `PlayerScreen` and the controls-overlay suppression are
**READ only** — they need a real Compose build and a device. What to look at on the first run:

1. Force an error mid-playback (kill the network while a stream plays): the card must appear *on
   top*, controls must not draw over it, and its buttons must respond on the first tap.
2. Rotate to landscape with the error up: every button must still be reachable by scrolling.
3. Tap *Retry* twice quickly: exactly one recovery attempt must run (watch logcat for one
   `prepare()`).
4. Open *Details*, tap *Copy details*, paste somewhere: title, hint, decoder/transport line and the
   raw error must all be there.
5. With MPV selected and a source MPV cannot open: the title must say the MPV engine could not start
   and *Try EXO* must be the first button.
