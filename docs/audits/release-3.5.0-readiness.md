# 3.5.0 release readiness

Prepared from the state of `main` at `e374e8e` (3.4.9). This is the gate document for the 3.5.0
launch: what is proven, what is known, and what must happen before the version number changes.

## What is proven, with the command that proves it

| Gate | Result | Where |
|---|---|---|
| Whole-project compile | success | CI on every push (`:app`, `:core:model`, `:core:player`, `:core:sources`, `:core:network`, `:core:designsystem`, `:core:preferences`, `:core:database`) |
| Unit tests, all modules | 379 tests, 0 failures | CI `Run unit tests across all modules` |
| JVM-pure suite | 127 tests, 0 failures | `/home/user/.verify`, JUnit 1.10.2 |
| Android Lint, all modules | clean | CI `Run Android Lint` |
| Debug APK | builds | CI artifact `mythos-debug-apk` |
| Release APK | 5 ABIs + `.aab` + mapping + checksums | release workflow on `v*.*.*` tags |

## Defects fixed on the way to 3.5.0

`PB-37`…`PB-70` in `docs/audits/bug-register-player.md`. The ones that changed user-visible behaviour:

- error UI rebuilt so retry / other engine / next source are tappable;
- skip markers cleared when the feature is turned off or the stream is left;
- rewatch counted once per episode instead of once per 15 s tick;
- socket receive window actually applied; Hi10P detection joins split hints;
- startup watchdog counts an advancing position as progress;
- `setMedia` re-applies headers and aspect scale on a retry;
- `AUTO` starts legacy containers on mpv;
- a watched episode starts from the beginning;
- the playback service claims the foreground slot immediately (field crash fixed);
- service player/session creation and the player-swap collector are guarded (crash hardening);
- `FLAG_ACTIVITY_NEW_TASK` on the external-player chooser;
- mpv `force-seekable` for servers with a malformed `Accept-Ranges`;
- mpv probe capped (2 MB / 3 s) and `cache-pause=no` so duration appears quickly;
- the HLS init-segment rewrite is off by default (fixed "the file is not on the server");
- png2webp image segments are auto-skipped instead of killing playback.

## Known open, and why each is not a launch blocker

| Item | State |
|---|---|
| `PB-66` mpv has no media notification / lock-screen controls | Design ready (`SimpleBasePlayer` over `MythosPlayerController`). ExoPlayer playback has full controls; mpv playback plays correctly but without them. |
| `PB-45` 2 Hz position updates recompose more of the player tree than needed | Perf polish, needs a measured change with the Compose inspector. |
| mpv on live streams | Several mpv options are tuned for VOD; live HLS is served by ExoPlayer by default, so this path is rarely hit. |
| TLS trust-all fallback for public images | Accepted risk, gated by `isSafePublicImageRequest` (GET, https, no auth/cookie, no sensitive query). Documented in register §P. |

## Checklist before the version number becomes 3.5.0

1. `app/build.gradle.kts` → `versionCode = 400`, `versionName = "3.5.0"`.
2. Tag `v3.5.0`, let the release workflow publish, then verify **all 8 assets** exist and
   `SHA256SUMS.txt` lists every file.
3. Install on the reference device (WALTON WALPAD_8G, Android 11) and walk the smoke list below.
4. Only then announce.

## Device smoke list (the paths that actually changed)

1. Play a VOD on ExoPlayer, seek backwards and forwards, pause from the lock screen.
2. Play a 10-bit (Hi10P) file — the software fallback must trigger and picture must be correct.
3. Play a legacy container (`.avi`, `.wmv`) — it must open on mpv without an error card first.
4. Play an HLS ladder with subtitles and audio tracks — tracks must appear and switch.
5. Play a stream with a `png2webp` segment — playback must skip it and continue.
6. Start a stream, leave the app to the home screen, return after a minute — playback and
   notification must be intact (this is the crash that 3.4.3 fixed).
7. Open a finished episode — it must start at 0:00, not at the credits.
8. Kill the network mid-playback, restore it — the error card must appear and Retry must recover.
