# MYTHOS AI — design review (round 33)

**How this was produced:** every composable under `app/src/main/kotlin/app/mythos/ui/ai/` was read
line by line, and every number below was read out of that code — font sizes, dp values, colour
hexes, contrast ratios computed from those hexes. Nothing here is estimated, and nothing comes from
a device run: the build is CI-only, so this is code reading plus a compiler parse gate. Where that
limits the claim, it says so.

**সারসংক্ষেপ:** ১০টি বাগ ঠিক করা হয়েছে (§1), ১২টি ডিজাইন সমস্যা চিহ্নিত (§2)। এর মধ্যে সবচেয়ে বড়
তিনটা ডিজাইন সমস্যা — মেনু ভুল জায়গায় খোলা (এখন ঠিক), provider tabs নেই (এখনো বাকি), আর শূন্য-key
অবস্থায় ডেড-এন্ড।

---

## 1. Bugs fixed while writing this review

| # | Bug | Where | What was wrong | Fix |
|---|---|---|---|---|
| 1 | Model list showed raw ids | `ui/ai/AiSelector.kt`, `ui/ai/AiChatTab.kt:119` | `openai/gpt-oss-20b` instead of `GPT OSS 20B` | provider's own label as title, id as 9.5sp monospace subtitle |
| 2 | Model details downloaded, never drawn | `ai/domain/AiTypes.kt` | `AiModelInfo` parsed context, max output, modalities, features; only `contextLabel` was ever rendered | `detailLine` → `131K ctx · 65K out · text · tools, json_mode` |
| 3 | Delete-key target was a 20×16dp glyph | `ui/ai/AiProvidersScreen.kt` | easy to hit the wrong key; no `contentDescription` | 36dp box + `Icons.Rounded.Close` + label |
| 4 | Key row comment lied | same | "Key 1 is the active one" — wrong after `promoteKey()` reorders; the row already labels the real active slot | comment corrected to describe `activeSlot()` |
| 5 | Code blocks were dark-only | `ui/ai/AiMarkdown.kt` | `Color(0xFF0E1420)` hardcoded; light theme = pale text on a dark slab | follows `isSystemInDarkTheme()` |
| 6 | `AiOk` / `AiWarn` fail contrast in light mode | `ui/ai/AiComponents.kt` | `#34C759` = **2.2:1** and `#FFB020` = **1.8:1** on white (7:1 / 8.4:1 on dark) | `@Composable` getters, darkened hues in light mode |
| 7 | Sheet inset applied twice | `ui/ai/MythosAiPanel.kt` | `ModalBottomSheet` already pads with `BottomSheetDefaults.windowInsets` (includes nav bar); the extra `navigationBarsPadding()` lifted the composer 24–48dp off the bottom | removed ours |
| 8 | `CARD` badge at 7sp | `ui/ai/AiProvidersScreen.kt` | ~1.9mm tall text, and the word explains nothing | `BILLING`, 9sp, wider padding |
| 9 | Would not compile | `ui/ai/AiProvidersScreen.kt` | new delete button used `Icons.Rounded.Close` with no import | import added |
| 10 | Model list opened half a screen from its chip | `ui/ai/MythosAiPanel.kt`, `ui/ai/AiChatTab.kt` | `ModelMenu` was rendered in the panel's top column, under the header, while the chip that opens it is in the composer at the bottom | `AiChatTab` takes a `modelMenu` slot and draws it directly above the composer |

Also removed: five composables with **zero** call sites — `SegmentedTab`, `PillRow`, `KeyValueRow`,
`TinyDivider`, `IconText` (~120 lines) plus the imports only they needed. `AiComponents.kt` went
from 300 to 179 lines and now contains only things the app draws.

---

## 2. Design problems — ranked

### P0 — these cost the user something on every use

**2.1 The model menu opened half a screen away from the chip that opened it. — fixed this round**
`MythosAiPanel.kt` rendered `ProviderChip`, then `ProviderMenu` and `ModelMenu` inside the same
`Column`, directly under the header. The model chip lives at the **bottom**, beside Send. So you
tapped a control at the bottom and the list appeared at the top, ~500dp away, *above* the transcript
it covers — and because both menus drew in the same place, it was unclear which list you were
looking at. `AiChatTab` now takes a `modelMenu` slot and draws it immediately above the composer;
`ModelMenu` moved into it. Provider list stays at the top, where its chip is.

The remaining P0 problems are 2.2 and 2.3.

**2.2 Provider switching is a chip + menu, not tabs.** Requirement 2 asks for providers as tabs
along the top edge. What exists is one chip with a chevron that opens a list. Consequence: the
current provider is not visible at a glance as a set, switching takes two taps, and the list covers
the conversation while it is open. **This requirement is still un-met — it is a feature gap, not a
bug, and should not be reported as done.**

**2.3 With zero providers connected, the panel is a dead end.** Zero keys → provider chip disabled,
model chip empty, Send dimmed. The screen still says "How can I help?" and there is nothing on it
that leads anywhere. The "no key talk near the orb" rule is right, but silence is not: one neutral
line ("No provider connected") plus an entry point outside the orb (the Settings row) is the
minimum. Right now a first-run user is simply stuck.

### P1 — correctness of the visual language

**2.4 The type scale is too small.** Counted across `ui/ai`: 48 `fontSize` values, **18 of them
≤ 10sp**, eleven at 9.5sp, seven at 9sp (before this round, one at 7sp). The status line under the
title, the "via X" line, key usage lines and quota lines are all 9–9.5sp. On a 360dp-wide phone
that is under 2.5mm of text height; Material's readable floor is ~11sp, and a user reading
"99/100 requests left · resets in 14m" at 9sp will not read it.
*Fix:* four steps — 15 / 13 / 11.5 / 10.5 — and nothing below 10.5sp except decorative dots.

**2.5 Tap targets are below the 48dp guideline.** Close button 30dp, provider avatar 26dp in the
header and 30dp in lists, the check mark 13dp, the status dot 7dp, the delete-key button (now 36dp,
was 20×16). Anything a finger is meant to hit should be ≥44dp even when the drawn glyph is small —
padding, not bigger icons.

**2.6 Settings is one very long column.** `AiProvidersScreen` is a single `LazyColumn` of eight
provider cards, and each card carries a header row, a key list, a password field, two buttons and a
usage block — roughly 170dp each when a key exists, i.e. ~1,400dp of scrolling, with the intro
paragraph taking the first three lines before any provider is reachable. Diagnostics sits at the
very bottom.
*Fix:* collapse each provider to one row (logo · name · status dot · "2 keys") that expands on tap;
one open at a time. That turns the screen from 1,400dp into ~400dp.

**2.7 Quota is only ever visible in Settings.** The place a user discovers a quota wall is the chat,
and the place the number lives is two screens away. A single dim line under the model chip —
"99/100 left · resets in 14m", only when the provider actually sent headers — closes the loop
without adding keys talk to the orb.

**2.8 Empty states are empty literally.** A new chat shows "How can I help?" and nothing else: no
suggestions, no example of what the model can do with the attached file, no hint that the model
list is one tap away.

### P2 — polish

**2.9 The brand mark reads as a record button.** `SparkOrb` is a gradient circle with a white dot in
the middle. At 26dp in the header that is the universal "recording" glyph. A radial highlight or an
off-centre specular dot would separate it from that meaning; keep white centred only at large sizes.

**2.10 Menus animate with the default.** `AnimatedVisibility` defaults to fade + expand; the
project's own motion spec is a spring, `cubic-bezier(.22,1.2,.32,1)`, 260–320ms. Two motion
languages in one panel.

**2.11 Mixed case and voice in copy.** "MYTHOS AI" (caps), "No key yet" (sentence case), "Key saved",
"`3 models from your key`", "in use · 1 left" (lower case), "BILLING" (caps badge). Pick one:
sentence case everywhere, caps only for the two badges.

**2.12 Accent colour is a brand hue doing text duty.** Provider accents range over brand colours;
`#4FA8FF` is 2.5:1 on white. Text in accent colour now goes through `Color.forText()`, but accents
are still used as *icon tints and borders* at 1dp where the same ratio applies to meaning (a 1dp
`#4FA8FF` border on white is barely visible).

---

## 3. What I would do next, in order

1. **Anchor the model list to the composer** (2.1) — it is the single most-felt flaw, and it is a
   layout change, not a feature.
2. **Provider tabs on the top edge** (2.2) — the remaining un-met requirement; needs the tab row
   plus `selectProvider` already in place.
3. **Type scale + 44dp targets pass** (2.4, 2.5) — mechanical, high return, low risk.
4. **Collapsible provider rows** (2.6), then the chat-side quota line (2.7).

## 4. What this review cannot claim

- No device or emulator run: the sandbox cannot build (AGP/Gradle memory), so layout behaviour is
  read from the code, not observed.
- Contrast ratios are computed from the hex values in `AiComponents.kt`, not from a screenshot.
- Dark-mode and light-mode both go through the same composables; the light-mode fixes above were
  applied by reading, not by looking at a rendered light theme.

---

## Addendum — round 34: five more, found after the review was written

| # | Bug | Where | What was wrong | Fix |
|---|---|---|---|---|
| 11 | Z.ai logo rendered as a solid green square | `ui/ai/AiComponents.kt` | `ColorFilter.tint(accent)` was applied to every logo except Groq. Z.ai's drawable is a green tile **with white glyph paths**; tinting flattens all paths to one colour, glyph included. Cerebras is the same kind of artwork. | `SELF_FRAMED_IDS = {GROQ, ZAI, CEREBRAS}` — those three are drawn untinted at full size |
| 12 | Cerebras logo was a plain orange square | `res/drawable/ic_provider_cerebras.xml` | the mark is a wafer with a square cut out, drawn as two subpaths of one path. Android's default `nonZero` fill rule fills the inner subpath too. | `android:fillType="evenOdd"` (API 24+, minSdk 26) |
| 13 | The model you picked was forgotten on provider switch | `ai/AiChatViewModel.kt` | `selectProvider` set `model = cached.firstOrNull()`, so Groq → Gemini → Groq silently dropped GPT OSS 120B back to whatever sorts first | `AiUiState.chosenModel` remembers the pick per provider |
| 14 | The header status stuck on old news | `ui/ai/MythosAiPanel.kt`, `ai/AiChatViewModel.kt` | `notice` outranks every other status line, and `dismissNotice()` had **zero** callers: one save left "key saved" in the header for the whole session, even mid-stream | `LaunchedEffect(state.notice)` clears it after 6 s |
| 15 | "Test" could fail with a fake key error | `ai/engine/AiChatEngine.kt` | `probe()` fell through to an empty model id for providers with no published default, and the 400/404 read as "your key is bad" | it now refuses and names the state: "no model id known yet — reload the model list first" |

Rendering proof for 11 and 12: the eight drawables were rasterised from their XML and inspected. Groq,
Z.ai and Cerebras carry their own tile; the other five are single-colour marks that tint cleanly.

---

## Addendum 2 — round 35: seven wire/stream bugs

These do not change a single pixel; they change what the answer *says*.

| # | Bug | Where | What was wrong | Fix |
|---|---|---|---|---|
| 16 | The word "null" spliced into answers | `data/wire/OpenAiWire.kt` | `JSONObject.optString("content")` renders a JSON null as the four characters `null`, so any delta whose content is null (reasoning, tool call) added that word to the reply | content read as `opt("content") as? String` |
| 17 | A `null` modality in the model line | `data/wire/AiWire.kt` | `stringList()` had the same trap on `/models` arrays | `array.opt(i) as? String` |
| 18 | Gemini's thinking leaked into the answer | `data/wire/GeminiWire.kt` | parts flagged `thought: true` were appended like answer text, so the model's own notes were shown as the reply | thought parts skipped |
| 19 | Gemini 400s on a regenerated transcript | `data/wire/GeminiWire.kt` | Gemini needs a leading user turn and no two same-role turns; the Anthropic wire repaired this, Gemini did not | same repair: merge same-role turns, drop leading model turns |
| 20 | The real error replaced by a generic one | `data/AiHttp.kt` | an error frame arriving mid-stream was swallowed, then overwritten by "returned no text — it may have spent the reply budget on reasoning" | the mid-stream failure is kept and reported verbatim |
| 21 | A bad model burned every key and the whole attempt cap | `engine/AiChatEngine.kt` | after all candidate models failed on one key, the ladder walked the provider's other keys and repeated the same requests against `MAX_ATTEMPTS = 6` | model-level failure moves to the next provider directly |
| 22 | Half an answer presented as a whole one | `AiChatViewModel.kt` | if the stream died after the first token, the bubble was marked complete and the failure vanished | the text is kept and the bubble ends with "— reply cut short: <reason>", plus a self-clearing notice |

---

## Addendum 3 — round 36: the chips were text-only

| # | Bug | Where | What was wrong | Fix |
|---|---|---|---|---|
| 23 | The selected provider had no mark | `ui/ai/MythosAiPanel.kt` | the chip was a 6dp status dot, a word and a chevron; which provider you were on was only knowable by reading | provider's own drawable at 18dp, health dot on its corner |
| 24 | The selected model had no mark | `ui/ai/AiChatTab.kt` | the model chip was text only, even though a model always belongs to one provider | provider mark at 16dp before the name; chip cap 136dp so the message field still fits a 360dp screen |
| 25 | Quota followed the wrong key after a removal | `ai/AiChatViewModel.kt` | `removeKeyAt` renumbered the usage counters but left the quota snapshots alone, so key 2 wore key 3's "N left" | slots below the removed one shift down, the removed slot's snapshot is dropped |
| 26 | Provider switch ignored the remembered model | `ai/AiChatViewModel.kt` | `watchKeys` had its own rule and picked the first model of the new provider | it now reads `chosenModel` like `selectProvider` |
| 27 | The diagnostics log was unreadable in light mode | `ui/ai/AiDiagnosticsCard.kt` | `#FF8A80` / `#9BE3A3` / `#FFC46B` were picked against the dark surface (1.5:1 on white) | theme-aware pair, same values as the rest of the AI layer |
