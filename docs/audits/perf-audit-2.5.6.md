# Performance pass — what was measured, what was changed, what was deliberately left

Smoothness first: the question for every file was not "does it work" but "what does this do sixty
times a second". Compose makes two kinds of mistake easy — reading an animated value in
composition, and rendering more of the tree than changed — so those were hunted first.

## Fixed: a 22dp dot was recomposing the whole hero banner

`HomeScreen` animates `heroProgress` from 0 to 1 over 5.5s to fill the page-indicator dot under the
hero, then advances the pager. The dot's fill width was written as

```kotlin
.fillMaxWidth(if (prefs.heroAutoAdvance) heroProgress.value else 1f)
```

That reads the `Animatable` **in composition**, and it reads it into a *layout* parameter. So during
every auto-advance the hero item — backdrop image, gradient scrims, logo, title, buttons, dots —
recomposed **and re-measured** sixty times a second, for a 2.5dp-tall, 22dp-wide dot. On a mid-range
device that is the one moment the Home screen should look calm, and it was the most expensive.

The read now happens in the draw phase:

```kotlin
.fillMaxWidth()
.graphicsLayer {
    scaleX = if (prefs.heroAutoAdvance) heroProgress.value else 1f
    transformOrigin = TransformOrigin(0f, 0.5f)
}
```

`graphicsLayer`'s block runs at draw time, so the animation invalidates *drawing* only — no
recomposition, no relayout. Both hero layouts (wide billboard and portrait) had the same line.

## Checked, and already right

| Concern | Finding |
|---|---|
| Streaming recomposition | `AiChatViewModel` already coalesces deltas at 60 ms (≈16 Hz), not per token — the single most important throttle in the app, and it is there |
| Markdown re-parse while streaming | `AiMarkdown` parses inside `remember(text)`, and the animated-string build is keyed on text+colours; per push it is linear in answer length at 16 Hz, i.e. milliseconds |
| List identity | every `items()` call in the app passes a `key` — no `items()` without one |
| Poster / backdrop loading | every request sets an explicit `size()`; animated GIF/WebP deliberately use `Size.ORIGINAL` with hardware allocation off |
| Infinite animations | three in total (player "opening", Streams skeleton, shared shimmer), all scoped to the screen that shows them and none per list item |
| Layout-driven animations | the animated *layout* values are a 6dp→10dp seek-bar thickness and a panel chevron; everything else (dismiss offsets, hero dot, card scale, alpha reveals) goes through `graphicsLayer`/`alpha` |
| Position telemetry | the player's position state ticks at 500 ms, saves progress every 5 s — not per frame |
| `Regex(...)`, `SimpleDateFormat`, `DateTimeFormatter.ofPattern` inside a `@Composable` | zero |
| `Modifier.blur` | three, all opt-in |
| Shimmer brush | one `rememberInfiniteTransition` per screen, never per item |

## Left alone on purpose, with the cost written down

1. **`StreamsScreen:861` — a full-screen `Modifier.blur(24.dp)` behind the streams list**, only when
   Background Style is "Cinematic". A full-screen blur is one of the most expensive things Compose
   can be asked for on a mid-range GPU. It is cached in a layer, so scrolling does not re-blur it,
   and it is off by default and switchable — changing its radius would change the look the setting
   promises, so it stays and is documented instead.
2. **`AiChatTab` bubbles**: `Bubble` is skippable (`AiMessage` is a data class of primitives and the
   retry lambda is memoised), so a streaming push recomposes the panel chrome and the newest bubble,
   not the whole transcript. Splitting the panel's header off `AiUiState` would save one more
   recomposition per push and was judged not worth the indirection.
3. **`HomeLoadingSkeleton` shimmer** recomposes its own ten boxes per frame while loading, which is
   the entire point of a shimmer on an otherwise empty screen.
4. **The player screen** recomposes its body twice a second while playing. Above 2 Hz it would be
   worth splitting the timeline into its own composable; at 2 Hz it is not.

Nothing here is a guess about behaviour that was not read: each row is the result of reading the
call site. What is *not* proven is frame time on a device — that needs a systrace, and it is the one
thing this pass cannot do from here.

---

# Second pass — latency, and everything that was checked and found sound

The first pass was about frames. This one was about the other half of "slow": waiting.

## Fixed: web research opened its pages one after another

`WebResearch.look` read the top three results **sequentially**. Three fetches in series put the whole
budget behind their *sum*: three hosts at 1.4s each finished at 4.2s and produced one source, and a
single slow host could spend the entire deadline by itself and return nothing — the answer then
started with no research at all, having waited for it.

The three reads now happen at the same time, `async(Dispatchers.IO)` per hit, `awaitAll()` to keep
the result order. The cost became the slowest page instead of their sum, and the deadline came down
from 5.5s to 4.0s because it no longer has to accommodate a queue.

## Fixed: the same 60ms between stream pushes got more expensive as the answer grew

Every push re-parses the whole answer through the markdown parser. At 5KB that is cheap; at 20KB it
is four times the work at the same rate, which is exactly when the panel is under the most pressure.
The interval is now 60ms up to 8KB and 150ms beyond it — by then nobody is reading a 20KB answer one
character at a time, and the newest frame no longer costs a full re-parse of the whole reply.

## Checked, sound, with the reason

| Suspect | Verdict |
|---|---|
| Blocking network on the main thread | none — `WebResearch.look`, addon fetches, DB and file work all sit in `withContext(Dispatchers.IO)`; no `runBlocking`, no `Thread.sleep` |
| Sequential addon fetching (the classic N×latency waterfall) | `InstalledAddonRepository` already uses `Semaphore` + `Channel` + `coroutineScope`, and emits sections through `onPartial` as each addon answers — Home renders progressively, not at the end |
| Slider dragging writing to DataStore every frame | every slider in Settings and the player commits on `onValueChangeFinished` with a local draft; the dock sliders say so in a comment |
| A preference write recomposing the whole app | `prefs` is collected once at the root, but nothing on a browsing/playback path writes to it — watch progress goes to Room, player UI state to its own prefs file |
| Coil work | explicit `size()` on every request, 200MB disk cache, dedicated dispatcher; identical requests compare equal so `AsyncImage` does not reload |
| Startup | `Application.onCreate` does one network callback and Coil config; the splash has a 600ms hard deadline so a slow prefs read cannot hold it |
| Compiler warnings as a bug signal (the CI log) | 38 warnings across 137 files: 15 `Icons.Rounded.*` deprecations, the rest "unnecessary safe call". No *"condition is always true"*, no *"unreachable code"*, no *"variable is never used"* — the classes that usually mark a real logic slip |
| Player state machine | `send`/`stop`/`regenerate` clear `sending` on every exit path including cancellation, persist in `finally`, cancel the previous job before starting a new one, and generation-count the results |
| Search pipeline | debounce 220ms on typing only; a retry or a re-pick fires immediately; in-flight requests are cancelled and generation-stamped so a slow answer cannot overwrite a newer one |
| Hero trailer player | created in `remember(url)`, released in `DisposableEffect`, gated on visibility *and* lifecycle — it does not keep decoding off-screen |

## What this pass could not do

It cannot see your device. Frame times, GC pauses and GPU cost need a trace
(`adb shell gpu_profile`/Perfetto) on the phone where it stutters. Every claim above is a statement
about the code, not about a frame. If a specific screen still feels slow, the useful next step is to
name the screen and the gesture — that narrows it to one composable and one measurement.

## Round 4 — catalog parity with Nuvio (titles, hero source)

Two gaps the user named, both now real per-catalog settings rather than fixed behaviour.

**1. A row's heading can be turned off, per catalog.**
- `CatalogOrganizationConfig.hiddenTitleKeys` holds the muted catalogs; `CatalogOrganizer.titleShown(key, cfg)`
  answers `key.isBlank() || key !in hiddenTitleKeys`, so rails with no catalog behind them
  (Continue Watching, Top 10) always keep their heading — there is no catalog key to press.
- `CatalogRail.sourceKey` was added because the previous identity on a rail, `railId`, is
  `"${addon.id}_${type}_${catalogId}"` (uniqueness only) while every settings map keys on
  `CatalogOrganizer.keyOf` = `"addonId::type::catalogId"`. Set in `InstalledAddonRepository` (rail build)
  and in `HomeViewModel` for the TMDB-upgraded preset rail and the custom rails.
- `HomeScreen.AddonCatalogRail(hideTitle = …)` skips the accent dot, the title and the subtitle and
  returns from the header `Column` early; the posters, the See All chip and the row spacing stay.
- `DiscoverScreen` applies the same predicate with `keyOf(section.addonId, section.mediaType,
  section.catalogId)`, so a catalog muted on Home is not re-titled on Discover.

**2. The hero billboard can be pointed at any catalog.**
- `CatalogOrganizationConfig.heroSourceKey`; `heroSource(cfg)` trims it, `toggleHeroSource` selects and
  re-pressing the active key clears it back to Automatic.
- `HomeViewModel.selectHeroes(rails, cfg)` narrows the pool to `rails.filter { it.sourceKey == chosen }`
  and — importantly — `ifEmpty { rails }`. A stored choice whose addon is temporarily disabled or whose
  catalog did not come back in this batch therefore falls back to the old scoring instead of emptying
  the billboard. All four call sites pass the config (`_catalogConfig.value` inside
  `scheduleTmdbCatalogExtras`, where `cfg` is not in scope).

**Settings surface.** Each catalog row in Settings → Catalogs now carries `Title on/off` and `Hero`
(`Hero ✓` when it is the source); a card above the footnotes names the current hero source in accent and
explains that pressing the chosen catalog again returns to Automatic; the Reset chip's visibility test
and its notice both cover the two new fields; `resetOrganization` clears them.

**Verified.** `kotlinc` parse gate clean on all five touched Kotlin files; capitalised-symbol scan shows
only enum entries, `java.lang.System` and same-package types — no new imports are missing.

## Round 5 — the name under the poster (root cause: a dead parameter)

The complaint was that the show name below each poster is missing and there is no switch for it.
Both halves were true, and they had one cause.

**Root cause.** `MythosPosterCard` (`core/designsystem/.../MythosComponents.kt`) declared
`hideLabel: Boolean = false` and **never read it** — the value was collected at eleven call sites and
discarded, and the composable drew no text below the artwork at all. So `posterHideLabels`
("Hide labels" in Settings → Posters) was a no-op: turning it on changed nothing, and turning it *off*
could not bring a label back because there was no label to bring back. Folders and the Continue
Watching rail had their own captions, which is why the loss was visible only on catalog rows.

**Fix.** The card now wraps its artwork in a `Column` and draws the title under it — 11.5sp, medium
weight, one line with ellipsis, `TextSecondary`, 6dp above, 2dp side inset — and that block is gated on
`!hideLabel && title.isNotBlank()`. The `Box` keeps `.fillMaxWidth().aspectRatio(...)`, so the artwork
geometry is unchanged and only the card's height grows by the label. Every rail, grid and search row
that uses the shared card gets the label at once (Home rails, Discover sections and AI rows, Search
results, Library grid, Collection folders, Details collection / More Like This rails).

**Two switches, because both questions are real.**
- Global: Settings → Posters, now labelled **"Names under posters"** — a positively-worded switch bound
  to `!posterHideLabels`, with the per-catalog pointer in its subtitle (a switch whose label says
  "Hide labels" while the user is hunting for how to *turn labels on* is a discoverability bug).
- Per catalog: `CatalogOrganizationConfig.hiddenLabelKeys` + `labelShown` / `toggleLabel`, surfaced as
  **Names on / Names off** on each catalog row in Settings → Catalogs, next to Row title on/off and Hero.
  Wired as `hideLabel = prefs.extended.posterHideLabels || !labelShown(rail.sourceKey, …)` on Home rails
  and, with `keyOf(section…)`, on Discover section cards. `resetOrganization` clears it; the Reset chip's
  visibility test and its notice both include it.

**Tests.** `toggleLabel` round-trip, its independence from the heading switch, `labelShown` for a blank
key, and `resetOrganization` clearing `hiddenLabelKeys`.

## Round 6 — full pre-release audit

A repo-wide hunt for the bug class round 5 exposed: **a parameter is declared, a value is passed in at
every call site, and the function never reads it.** Three scanners were built for it (a settings-field
usage map over the `*Settings` model classes, and two variants of a brace-matching parameter-usage
walk), because name-based grep cannot tell a read from a declaration.

**Settings layer — clean.** Every `NuvioExtendedSettings` field except `exportedFromVersion` (backup
metadata, written on export) has a consumer outside the settings screens. Nothing else was dead.

**UI components — eight real dead parameters, two of them missing features.**

| Where | Dead parameter | Consequence | Fix |
|---|---|---|---|
| `NuvioStreamCard` | `isBest` | the ranked best stream looked identical to the rest | `BEST` chip on the best row |
| `NuvioSidebarItem` | `accent` | tablet settings sidebar ignored the chosen accent while every other selected state honoured it | accent-tinted selected pill + accent icon |
| `NuvioProfileCard` | `accent` | no accent anywhere on the profile card | accent ring on the avatar |
| `NuvioNavigationRow` (45 call sites) | `accent` | none — API lie | parameter removed |
| `NuvioPageHeader` | `surfaceColor` | none — API lie | parameter removed |
| `NuvioPanelTabBar` (3 sites) | `accent` | none — the selected pill is intentionally solid white | parameter removed |
| `NuvioSettingsFooter` (3 sites) | `accent` | none — the footer is deliberately muted | parameter removed |
| `TabletStreamsLayout` | `episodeThumbUrl` | none — the tablet left pane deliberately shows the title logo instead of an episode still | parameter removed |

`TabletStreamsLayout` is worth a note: the unused parameter was not a bug but a decision, and a
parameter that documents a behaviour the layout does not have is a trap for the next reader, so it was
deleted rather than commented.

**Other classes checked, nothing found:** `collectAsState()` without a lifecycle (0 uses in `ui/`), empty
`onClick`/`onValueChange` handlers in settings (the single hit is the player panel's tap-swallowing
`clickable`, which is intentional), `TODO(`/`FIXME`/`NotImplementedError` in shipped code (0), and
`strip`-added formatting damage (verified: declarations and the 45 call sites keep their one-argument-
per-line layout).

**Verified before tagging:** `kotlinc` parse gate clean on all seven touched files.

## Round 7 — the Hero tab, one-line catalog headings, and catalog rows that carry their state

**Why the hero felt unfinished.** Three limits stacked: the pool could only ever hold *one* catalog
(`heroSourceKey: String`), the count was a hard-coded `.take(6)` inside `selectHeroes`, and the pace was a
literal `5_500` ms in the billboard's `LaunchedEffect`. None of the three was reachable from Settings, and
the hero rows were buried in Home Layout next to card options.

**Model.** `CatalogOrganizationConfig` now holds `heroSourceKeys: Set<String>`, `heroItemLimit` and
`heroAdvanceSeconds`; `heroSources`, `heroItemLimit`, `heroAdvanceSeconds` normalise and clamp them
(1–12 titles, 3–20 s), `toggleHeroSource` adds and removes instead of replacing, `clearHeroSources`
returns to automatic, and `decode` clamps both numbers so a hand-edited backup cannot wedge the billboard.

**Wiring.** `HomeViewModel.selectHeroes` filters the pool to `it.sourceKey in chosen` (still `.ifEmpty { rails }`)
and takes `heroItemLimit(config)`; `HomeScreen` runs the pager on `heroAdvanceSeconds * 1_000`.

**A settings page of its own.** New root category `SettingsCategory.HERO` ("Hero Billboard", Look group):
show/hide the section, hero style, **Titles in Rotation** 3–12, auto-advance, **Advance Every** 3–15 s
(only shown when auto-advance is on), widescreen-backdrops-only, the trailer trio, dynamic tint, and a
**Hero Source** picker — Automatic plus every installed catalog, multi-select, with a filter field, the
addon name under each catalog, and "Back to Automatic". The hero rows left Home Layout, so they are no
longer duplicated in two places.

**Catalog headings are one line again.** The rail heading used to be the catalog name with the addon's
name and the type appended as a second line ("Trending" / "Experience · SERIES"). `CatalogOrganizer.catalogHeading`
builds `"<catalog name> <Type>"` — "Trending Series" — and both the repository's `CatalogRail.title` and
Discover's section header use it, so the addon name is no longer part of any row heading (it still labels
the catalog in Settings, where it belongs). `CatalogRail.subtitle` is no longer set for addon catalogs.
The old "Show Catalog Type" switch only ever affected collection folders, so it is now labelled that way.

**Catalog rows.** Each row carries three pill switches that read as switches — **Row title**, **Names**,
**Hero** — filled in the accent when on; then a compact order line (Up, Down, Top, Bottom, Rename); then a
one-line summary ("Shown on Home · Row title on · Names off · In hero pool"). The type in the subtitle now
uses the same label mapping as the headings.

**Responsiveness fix found on the way.** `setCatalogConfig` called a full `refresh()` for *any* config
change, so flipping a heading or moving the billboard refetched every catalog. Configs that differ only in
display-only fields (`hiddenTitleKeys`, `hiddenLabelKeys`, the hero fields) now recompute the heroes from
the rails already in memory and skip the network entirely.

**Tests.** Multi-select add/remove, blank-key clears, `heroItemLimit`/`heroAdvanceSeconds` clamping plus
their survive-decode behaviour, `catalogHeading` for series/movies/anime/blank-name, and
`resetOrganization` restoring the defaults.

## Round 8 — bulk switches, easing, and the hero key that had to survive an upgrade

**Bulk on/off.** Every per-catalog switch now has its all-at-once counterpart in Settings → Catalogs, on
one line with its name: *Catalogs on Home*, *Row titles*, *Names under posters*, *Hero pool*, each with
**All on / All off** (the pill that matches the current state is filled). Backed by
`CatalogOrganizer.setAllTitles` / `setAllLabels` / `setAllHeroSources`, which scope to the catalogs
currently visible in the filter — so "all" means "all the rows you are looking at", not a hidden
global. `All off` on the hero pool returns to automatic selection.

**Upgrade safety found on the way.** The hero source changed from a single `heroSourceKey` to a
`heroSourceKeys` set. `decode` now reads the legacy single key out of the JSON before Kotlin's
`ignoreUnknownKeys` throws it away and folds it into the set — without this, anyone who had pointed the
billboard at a catalog in the 2.5.6 build would silently be back on automatic after updating.

**Design + smoothness.**
- `CatalogPillToggle` eases its fill, border and text colour over 160 ms instead of snapping, and
  `HeroSourceRow` does the same with its row tint and check mark.
- Catalog cards animate their placement (`Modifier.animateItem()`), so reordering with Up/Down/Top/Bottom
  and filtering glide instead of jumping.
- The bulk switches are a two-column table (label | All on | All off) rather than chips of varying width,
  which is what made that block read as unordered.
- Rotation and speed tracks now always include the stored value, so a value clamped from an old config
  can never leave a segmented track with nothing selected.

**Tests.** `setAllTitles` / `setAllLabels` / `setAllHeroSources` (including "other settings untouched",
blank keys excluded, and off→on round trip), plus `decode` folding the legacy hero key forward and
preferring the new set when both are present.
