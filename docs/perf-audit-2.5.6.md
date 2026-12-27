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
