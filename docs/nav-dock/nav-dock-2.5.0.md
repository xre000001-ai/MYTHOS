# The navigation bar, made adjustable (2.5.0)

Settings → Layout → **Navigation Bar** → *Bar Size & Colour*.

The bar ships exactly as it was. Every value below defaults to the number the dock was drawn
at before this screen existed, so an install that never opens the screen draws the same bar —
which is also why the first control is a **Reset**.

## Quick Size, first

| Preset | Bar | Orb | Gap | Width |
|---|---|---|---|---|
| Minimal | 48 dp | 44 dp | 40 dp | 82 % |
| **Compact** | 52 dp | 52 dp | 44 dp | 90 % |
| Standard | 64 dp | 64 dp | 52 dp | 100 % |
| Large | 74 dp | 78 dp | 58 dp | 100 % |

Standard is the dock as it shipped. Compact is the answer to "portrait e bar ta onek boro" —
one tap instead of seven sliders.

## What can be changed

| Control | Range | Default | What it moves |
|---|---|---|---|
| Orb Colour | 8 tones + swatches | Azure | one base colour; the highlight and the depth are mixed from it, so the orb stays a lit sphere. Azure is the exception: it keeps the shipped six-stop ramp verbatim, so index 0 draws the same blue it always did |
| Orb Size | 40–96 dp (presets 48/56/64/76/88) | 64 dp | the ball, and the ring around it |
| Orb Lift | −12–30 dp | 17 dp | how far the ball's top edge rises above the pills; negative sinks it into the bar |
| Bar Height | 48–84 dp (presets 52/58/64/72/80) | 64 dp | the pills |
| Bar Width | 70–100 % (presets 78/86/92/100) | 100 % | how much of the screen the bar occupies, centred. **This is the portrait complaint** |
| Gap Around Orb | 30–80 dp | 52 dp | the space the ball sits in between the two pills |
| Corner Radius | 0–28 dp | 15 dp | the pills' inner corners |
| Captions Under Icons | on/off | on | the 9sp labels; off gives a bar of icons only |

Everything writes into `NuvioExtendedSettings` and is read back by the dock on the next
recomposition — including the preview on the same screen, which is the real `MythosPillDock`
with nothing to navigate to, not a drawing.

## Where it lives

| Piece | File |
|---|---|
| The bar, its tones and its geometry | `core/designsystem/.../components/MythosPillDock.kt` |
| The controls and the live preview | `app/.../ui/settings/NavDockSettings.kt` |
| The page they sit on | `app/.../ui/settings/SettingsScreen.kt` (`SettingsCategory.LAYOUT_NAV`) |
| The stored values | `core/model/.../NuvioSettingsModels.kt` (`NuvioExtendedSettings`) |
| Reading them back | `app/.../ui/navigation/MythosNavHost.kt` |

Stored as JSON in DataStore with defaults, so the new keys cost no migration: an older backup
without them loads with the defaults, and a newer one keeps them.

## Geometry, stated plainly

The pills are pushed down by `lift` to make room for an orb that pokes out, and the ball is
placed from its own top edge, so:

```
ballTop    = lift - lift          = 0            (in the content box)
padTop     = max(0, lift)                        pills start here
height     = max(padTop + barHeight, padTop - lift + orbSize)
```

`requiredSize` is used for the ball rather than `size`, because an orb larger than the bar must
overflow it instead of being squashed into it.

The ball is wider than the gap at most settings, so it sits over the pills' inner edges — by
`(orbSize − gap) / 2` on each side, 10dp with the Large preset. The tabs are inset by exactly that
much, so a caption can never end up under the orb.

There is a live preview of the whole thing, with the same geometry, at
`docs/nav-dock/preview-nav-dock-2.5.0.html`.
