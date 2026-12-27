# Round-11 audit — brand identity refresh, 2.6.0

Scope: replace the placeholder brand artwork with the delivered helmet mark, then re-verify the
whole app and ship it. No screen layout, navigation, playback or AI behaviour was touched.

Build proof: CI run [`52142793725`](https://github.com/xre000001-ai/MYTHOS/actions/runs/52142793725)
on `63a958a` — unit tests across all modules, Android Lint, `assembleDebug` and the web
preview type-check/build all green.

## What changed

| Area | Before | After |
|---|---|---|
| Launcher icon | Old "M" monogram, five densities | Helmet mark: rounded-square legacy icon, round icon, adaptive foreground, themed monochrome |
| Adaptive icon | `<background>` = void black, foreground = monogram, `<monochrome>` aliased the colour foreground | `<background>` = `#EC554B` coral, foreground = isolated helmet inside the safe zone, real monochrome layer |
| Splash | Monogram on black | Helmet on the theme background |
| Store / README mark | Old 512² monogram | Helmet 512², transparent-free coral ground |
| README banner | Old monogram composited into the hero art | Helmet mark on the hero art, mark scaled and shadowed to sit in the scene |
| Web preview logo | Old monogram JPEG | Helmet JPEG |
| README showcase | Two stale halves + three old shots at 32 % | Current home screenshot full width, with the remaining captures below |
| Version | `versionCode 288` / `2.5.9` | `versionCode 289` / `2.6.0` |

## Icon construction

The delivered tile is the master asset; nothing was re-drawn or re-coloured.

1. Sampled the ground (`#EC554B`), cropped the ~18 px frame (the delivered PNG has a white edge
   and a 10 px white sliver in two corners — both would have shown as a seam edge-to-edge).
2. Legacy and round icons: the whole tile, edge to edge, radius `0.22`, at 48/72/96/144/192 dp.
3. Adaptive foreground: the helmet isolated from the ground by hue + connected-component
   analysis, keeping the soft contact shadow, scaled to 56 % of the 108 dp canvas so the mark
   stays inside the 72 dp safe zone under both circle and squircle masks.
4. Monochrome: helmet silhouette with the large dark masses (visor, shell) knocked out, so
   Android's themed-icon tint reads as a helmet glyph rather than a blob. First attempt used a
   "cream pixels only" threshold and produced an unrecognisable smudge — the silhouette recipe
   replaced it.
5. QA: rendered the adaptive icon at 192/96/48 px under circle and squircle masks, the legacy
   round icon, and the monochrome layer on white; all legible, nothing clipped, no visible seam.

## Checks run in this round

- Every `mipmap`, `colors.xml` and `themes.xml` file referenced by the icon change parses, and
  every `@mipmap/ic_launcher_monochrome` referenced by the adaptive XMLs exists in all five
  densities.
- `git grep` over the tree for launcher/icon references: the manifest, the splash theme and the
  asset paths above are the only consumers — no stale pointer to the old artwork remains.
- No `TODO`/`FIXME` and no chatty debug logging in shipped code.
- CI green (above); the release workflow then builds, signs and publishes the tag.

## Left alone on purpose

`docs/screenshots/home_mobile.jpg`, `smart_streams.jpg`, `player_dsp.jpg` and `livetv_epg.jpg`
are captures of other screens and were not re-shot in this round — they will be replaced when
fresh captures of those screens are delivered. The in-app UI itself was not changed, so nothing
in them is wrong; they are simply older renders of the same screens.
