# Round-16 audit — Background Mode the way Nuvio defines it, and a router that remembers

Reported: *"Cinematic and Normal still do the same thing — take the meaning from Nuvio"*, *"look at
how other projects route the API"*, *"revise the whole APK, no single bug left, keep it smooth"*.

## 1. What Nuvio actually means by Background Mode

Nuvio's own settings guide defines three detail-page modes, and its source (NuvioMobile,
`MetaScreenSettingsRepository.kt`, `MetaDetailsScreen.kt`, `core/ui/ArtworkBackdrop.kt`) shows what
each one is:

| Mode | Nuvio's definition | What this build now does |
|---|---|---|
| **Normal** | standard backdrop | artwork stays where it belongs: sharp, at the top of the page, on the plain surface |
| **Cinematic** | blurred, immersive backdrops | the same artwork, fetched at thumbnail size, blurred, and stretched behind the **whole page** |
| **Dominant Color** | primary colour from the poster tints the background | the page painted with the artwork's own colour, pulled 42 % out of the surface colour |

The previous round made Cinematic a slow push-in on the hero. That was a guess, not Nuvio, and it is
gone. The difference between the modes is now structural: three modes, three backgrounds, one of
them invisible only when it is meant to be (Normal).

The three modes are the Nuvio order and the Nuvio names. The stream list offers the two that make
sense for a dense list of links (Normal, Cinematic) — the same pair Nuvio's stream screen has.

### How the blurred page is made

Nuvio fetches the artwork at **128 px**, box-blurs it on a background thread, caches the result and
lets the GPU stretch the 64 KB bitmap over the screen. This build does the same, because the
alternative — a full-resolution image blurred while drawing — is a per-frame GPU cost:

- **Before:** the Streams screen loaded a 640×360 backdrop and applied `Modifier.blur(24.dp)` to a
  full-screen `AsyncImage` — blurred on every frame, on a 120 Hz list.
- **Now:** one `ImageRequest` at 128 px, three box-blur passes (horizontal + vertical, sliding
  window) on `Dispatchers.IO`, cached per title in an 8-entry access-ordered cache, and stretched
  over the page. Changing titles crossfades in 320 ms instead of cutting.

### The hero stops decoding software bitmaps

The hero carried an ambient-colour sampler that turned off hardware acceleration and decoded a
2048×1152 bitmap **on the software path** to average 16×9 pixels — on Home, one per hero page. The
tint now comes from the same 128 px backdrop copy, and `MythosHeroArtwork` no longer has the
parameter at all: every hero decode is hardware accelerated again.

## 2. API routing, as the projects that route for a living do it

The patterns are consistent across LiteLLM's router, one-api's channel pool and OpenRouter's
upstreams: order by health, cool a failing upstream down, honour `Retry-After`, and clear the
penalty immediately on success. This build now has that layer (`AiProviderHealth`):

| Failure | Cooldown |
|---|---|
| `QUOTA` (429) | the provider's own `Retry-After` when it sends a sane one, else 2 minutes |
| `AUTH` (bad key) | 15 minutes |
| `SERVER` (5xx) | 60 seconds |
| `NETWORK` | 30 seconds |
| `MODEL`, `CONFIG`, `UNKNOWN` | **none** — the host is fine, the model id is what was rejected |

- Repeated failures on one provider double its wait (2m → 4m → 8m → 15m cap).
- A cooling provider is **moved to the back of the ladder, never removed**: a device with one key
  must still get an answer.
- Any success clears the provider's history.
- `Network check` clears every cooldown first — a human asking for a fresh look is not a verdict.
- Diagnostics now prints `providers · cooling down: groq for 118s (QUOTA)`.

Nothing is persisted: a cooldown is a fact about this session, and a restart is exactly when it
should be forgotten.

## 3. One real bug in the metadata mapper

`TmdbClient` built every poster as:

```kotlin
val poster = imageUrl(o.str("poster_path"), IMAGE_W780)
    ?: if (allowBackdropFallback) backdrop else null
    ?: return@mapNotNull null
```

`?:` binds tighter than it reads: the second elvis attached to the **else** branch, so with the
fallback enabled a title with no poster and no backdrop was kept with a `null` poster instead of
being skipped — a blank card in every rail built from that mapper. Found by the compiler's own
"Elvis operator is useless if the left operand is null" warning, at both call sites, and fixed by
parenthesising the fallback.

## 4. Revision pass

- Removed dead code created by the change above (the hero's software-bitmap sampler, the
  `AllowHardware(false)` request path, two now-unused imports on the Streams screen, one on Details).
- The Streams screen's `graphicsLayer { }` no-op is gone with the old draw path.
- Every list key in the touched screens was re-checked; the details, streams and cast rows all carry
  stable keys (no positional keys except where the row *is* positional).
- Settings says what each of the three modes does, in the same place the mode is chosen.

### Compiler warnings

The build's own warnings were treated as a to-do list, and every one that was this app's own code is
now gone:

| Warning | Fix |
|---|---|
| Elvis operator useless on the left operand (×2) | the poster bug above |
| Unnecessary safe call on a non-null `Activity` (×3) | one `setScreenBrightness` helper on a nullable receiver |
| Unnecessary safe call on non-null `String`/`AddonSource` (×3) | direct access |
| Unnecessary safe call in the cause-chain walk | direct access |
| `@ApplicationContext` applied to the parameter only (future error) | explicit `@param:` target |
| `Icons.Rounded.ArrowBack/Send/OpenInNew/List` deprecated (×10 uses, 8 files) | `Icons.AutoMirrored.Rounded.*`, plus one stale duplicate import removed |
| `Display.HdrCapabilities.supportedHdrTypes` deprecated | read `Display.Mode` on Android 14+ and fall back below it |

What is left is only Media3's own deprecation advice (`setAudioCapabilities`,
`experimentalParseSubtitlesDuringExtraction`): the replacements change audio downmix and HLS
extraction behaviour, so those are a deliberate playback decision, not a code defect, and are not
being changed in a round about settings and routing.

## Verification

- New `ProviderHealthTest` — 7 cases: quota honours `Retry-After`, a bad key benches longer than a
  5xx, a rejected **model** benches nothing, repeated failures grow but cap, success clears, expiry
  is automatic, reset clears everything.
- CI green before tagging (unit tests debug + release, Android Lint, `assembleDebug`, web preview).
