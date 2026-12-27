# MYTHOS Brand Mark

The MYTHOS mark is the **helmet**: a glossy cream-and-ink bust on a flat coral ground.
It is the only brand artwork in the repository — no gradients behind it, no glow, no neon,
no circuitry, no face, no letterforms. If a screen, asset or store listing needs a logo,
it uses this mark and nothing else.

## Palette

| Role | Hex | Used for |
|---|---|---|
| Coral ground | `#EC554B` | Launcher background layer, banner plate under the mark |
| Cream shell | `#EFE9DC` | Helmet plating highlights |
| Chrome ink | `#0B0B0C` | Helmet body, visor |
| Void | `#060608` | App background, dark UI chrome |

The coral ground is `#EC554B` — the value sampled from the delivered tile, deliberately a
touch warmer than the `#E8573F` UI accent so the icon reads as its own object on a shelf of
launcher icons.

## Geometry

- Legacy / store icon: rounded square, corner radius `0.22 × size`, artwork edge to edge.
- Round icon: full-bleed circle, artwork edge to edge.
- Adaptive icon: `108dp` canvas, `<background>` = `@color/mythos_icon_coral`,
  `<foreground>` = the isolated helmet at `56%` of the canvas height, centred inside the
  `72dp` safe zone, `<monochrome>` = the same helmet silhouette with the large dark masses
  knocked out so Android's themed icons tint correctly.
- Splash: `windowSplashScreenAnimatedIcon` points at the foreground, so the splash shows the
  helmet itself rather than a coral square.

## Asset map

| File | Purpose |
|---|---|
| `app/src/main/res/mipmap-*/ic_launcher.png` | Legacy launcher icon (48→192 dp) |
| `app/src/main/res/mipmap-*/ic_launcher_round.png` | Round launcher icon |
| `app/src/main/res/mipmap-*/ic_launcher_foreground.png` | Adaptive foreground (108→432 px) |
| `app/src/main/res/mipmap-*/ic_launcher_monochrome.png` | Themed-icon layer |
| `docs/assets/mythos_icon_512.png` | Store / README mark, 512² |
| `docs/assets/mythos_banner.jpg` | README hero banner, 1280×500 |
| `preview-web/public/assets/mythos_icon.jpg` | Web showcase favicon / logo |

Regenerating: keep the delivered tile as the master, crop the outer border, and scale — do not
re-draw the helmet by hand and do not re-colour it.
