# 2.5.1 — debug pass

Audited by reading, not by guessing: every claim below is a line that was checked.

## Fixed

| Bug | Where | What was wrong |
|---|---|---|
| A large orb was drawn past the bottom of the dock | `MythosPillDock.kt` — `contentHeight` | The ball's box is `orbSize + 2*ring`, but the height only allowed for `orbSize`. At orb 96 the ball's lower edge landed 11dp below the dock, over the gesture bar, and was cut wherever an ancestor clips. Defaults are untouched: `max(17+64, 17−17+64+11) = 81`, the same 81dp the shipped bar was. |
| "Quick Size" claimed Standard on a hand-tuned bar | `NavDockSettings.kt` — `DockPreset.matching` | It fell back to `STANDARD` when no preset matched, so the only lit chip was one that had never been chosen. It now returns null, and `NuvioChipGroup` takes `selected: T?` so nothing is lit when nothing matches. |
| The preview showed a Live TV tab that the bar did not have | `NavDockSettings.kt` — `DockPreview` | The sample was hard-coded to five tabs. It is now built from `showLiveTvInDock`, the same flag the nav host reads, so the preview is the bar that will be drawn. |

## Checked and found sound

- **Duplicate-compromise keys** (the crash that reads `Key "…" was already used`): every `items(..., key = …)` was read. The risky ones all de-duplicate first — sources `distinctBy { it.url }` (`PlayerScreen.kt:3452`), ratings `distinctRatings`, seasons `distinctSeasons`, external players `distinctBy { it.second }`, dock kinds `take(5)`.
- **`coerceIn` on a possibly-empty range** (throws `IllegalArgumentException`): `AiKeyStore.activeSlot` returns early at `count == 0`; hero pager is inside `heroItems.isNotEmpty()`; folder tabs use `coerceAtLeast(0)` on the bound.
- **`first()` / `last()` / `!!`**: every hit is either guarded or in a test.
- **Settings that go nowhere**: all 180 `NuvioExtendedSettings` fields were traced to a reader outside the settings UI. The five that looked dead (poster shape, backup include-keys, update channel) are consumed via `effectivePosterShape`, `exportBackupJson` and the update check.
- **Persistence**: the codec is kotlinx.serialization with `encodeDefaults = true` and defaults on every field, so a new key costs no migration and an old backup loads.
- **Coroutine cancellation**: `WebResearch` is called through `runCatching`, which also swallows `CancellationException`; the call after it is a suspend call on a cancelled job and throws immediately, so a stopped turn cannot keep talking to a provider.
- Empty `onClick = {}` in the app: one, in `PlayerComponents.kt:790`, which is the panel swallowing taps it does not own.

## Not verifiable from here

Anything that needs a running device — rendering, gestures, a real provider answering. The build is the compile gate; reading is the logic gate.
