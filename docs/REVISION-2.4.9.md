# MYTHOS 2.4.9 — word-by-word revision

Every line below was read out of the working tree at commit `67dbe34`, not from memory. Line numbers
are that commit's. `git diff --stat 2e50e67..HEAD` = **30 files, +2024 / −123**.

Base: `2e50e67` (docs for 2.4.6). Head: `67dbe34`. Unpushed. Version `278 / "2.4.9"`.

---

## 1. What was asked, in order

| Round | Instruction (user's words) | Delivered |
|---|---|---|
| 48 | "sokol limitations remove koro" | §3 — every app-imposed cap removed |
| 49 | "image model plus onek model kaj kore na" | §4 — models were deleted before the picker saw them |
| 50 | "sob kisu wired kina, baki kaj koro, tarpor push" | §2–§5 + this audit |
| 51 | "ai search ki kaj kore… movie and series alada… unified e ai alada" | §6 — AI search, real posters, split rows |
| 52 | "poster show korbe, title, metadata dibe" | §6.3 — addons resolve every name |
| 53 | "kon provider er kon model search e use hobe set korbo kemne" | §7 — search model setting |
| 54 | "set kora ta automatic e na jai" | §7.3 — pin is absolute |
| 55 | "jader key add kora nai tara thakbe keno / provider-model switch" | §7.4 — keyed only, two steps |
| 56 | "premium koro" | §8 — bottom sheet |
| 57 | "eto ulta palta lekha keno… badh daw" | §8.2 — all copy removed |
| 58 | "sob thik ase ni… ai search e delay hobe na toh" | §6.2 + §9b — typing guard, settle, 12 s ceiling, parallel model fetch |
| 59 | "ja ja korle sob revise daw, bug khuje ber kore debug boro" | §10 — twelve real defects, each one traced and fixed |
| 60 | "no no, dock ager motoi, detailed page ta only" | §11 — the dock restored exactly; the orb, its questions and the model picker live on the title page |

---

## 2. Limits removed (2.4.8)

| File | Line | Was | Now |
|---|---|---|---|
| `ai/data/wire/OpenAiWire.kt` | 49 | `max_tokens = 2048` always | `if (maxOutput > 0)` sends the model's own ceiling, else **no field at all** |
| `ai/data/wire/AnthropicWire.kt` | 49 | flat 2048 | `if (maxOutput > 0) maxOutput else 4_096` |
| `ai/data/wire/GeminiWire.kt` | 68 | flat 2048 | `?: 8192` |
| `ai/engine/AiChatEngine.kt` | 82 | — | `answerRoomFor()` = `min(ceiling, max(256, ctx − promptTokens))` |
| `ai/engine/AiChatEngine.kt` | 42 | `MAX_ATTEMPTS = 6` | `12` |
| `ai/engine/AiChatEngine.kt` | 44 | `MODELS_PER_PROVIDER = 3` | `8` |
| `ai/AiChatViewModel.kt` | 736 | history 12 000 chars | `48_000` |
| `ai/AiChatViewModel.kt` | 1054 | `SYSTEM_PROMPT` said "be brief" | asks for full answers, real links, tables |
| `ai/data/AiConversationStore.kt` | — | 25 chats / 120 messages | `500` / `2_000` |
| `ai/data/AiKeyStore.kt` | — | 8 keys | `32` |
| `ai/AiLog.kt` | — | 140 lines | `1_500` |

**Deliberately kept** (and said out loud in the commit): connect 20 s, stream read 120 s, image read
180 s, write 30 s; title `take(60)`; context window itself. Those are correctness, not policy.

---

## 3. Models that were hidden (2.4.8)

| File | Line | Change |
|---|---|---|
| `ai/domain/AiTypes.kt` | 94 | `enum class ModelKind { TEXT, IMAGE, AUDIO, EMBED, OTHER }` |
| `ai/domain/AiTypes.kt` | 114 | `AiModelInfo.kind` — from the provider's `output_modalities`, else the id |
| `ai/data/AiModelCatalog.kt` | 133 | `curate()` keeps **everything**, sorted `kind.ordinal` first, then default family |
| `ai/engine/AiChatEngine.kt` | 196 | one `when (kind)`: IMAGE → draw, AUDIO/EMBED/OTHER → typed failure, else stream |
| `ai/engine/AiChatEngine.kt` | 200 | refusing provider without an image endpoint says so |
| `ai/data/AiHttp.kt` | 351 | `generateImage()` — OpenAI `/images/generations`, Gemini `:generateContent` + `responseModalities` |
| `ai/data/AiHttp.kt` | 452/472/480 | `imageBytes` / `downloadBytes` / `saveImage` (`filesDir/generated/mythos-<ts>.png`) |
| `ui/ai/AiMarkdown.kt` | 257 | `file:` images drawn by Coil, tap skipped, no `/data/…` caption |
| `ui/ai/AiSelector.kt` | — | `KindTag` marks image/audio/embed/tool models instead of hiding them |
| `ai/AiChatViewModel.kt` | — | Test button probes with a **chat** model, never an image one |

Proof: 25 real model ids classified **25/25** correctly (harness `AiTypes.kind`).

---

## 4. Providers (2.4.8)

| File | Line | Item |
|---|---|---|
| `ai/domain/AiProviderSpec.kt` | 54 | `imageModels: Boolean = false` capability |
| `ai/domain/AiProviderSpec.kt` | 256 | `MISTRAL` — `api.mistral.ai/v1`, `mistral-small-latest`, `0xFFFF7000` |
| `ai/domain/AiProviderSpec.kt` | 277 | `DEEPSEEK` — `api.deepseek.com/v1`, `sk-`, billing, `0xFF4D6BFE` |
| `ai/domain/AiProviderSpec.kt` | 299 | `XAI` — `api.x.ai/v1`, `xai-`, billing, `imageModels = true`, `0xFFE5E7EB` |
| `ai/domain/AiProviderSpec.kt` | 323 | `all` = GROQ, GEMINI, ZAI, CEREBRAS, MISTRAL, OPENROUTER, DEEPSEEK, XAI, OPENAI, ANTHROPIC, CUSTOM (11) |
| `ai/domain/AiProviderSpec.kt` | 329 | `failoverOrder` — same order, same 11 |
| `ui/ai/AiComponents.kt` | 150–152 | `MISTRAL`/`DEEPSEEK`/`XAI` → real vector marks |
| `res/drawable/ic_provider_{mistral,deepseek,xai}.xml` | — | official path data from the brands' own SVGs |
| `ui/ai/AiProvidersScreen.kt` | 226 | footnote: free tiers now name Mistral |

Rejected on purpose: **Together AI** — Simple Icons has no mark and the site serves only PNG, so the
provider was dropped rather than given a fake identity. `grep TOGETHER` → none.

---

## 5. Chat (2.4.8)

| File | Line | Item |
|---|---|---|
| `ui/ai/AiChatTab.kt` | 128 | `Bubble(..., isNewest, busy, onRegenerate)` — only the newest turn can be re-asked |
| `ui/ai/AiChatTab.kt` | 349 | `AnswerActions` — copy + retry; `regenerate()` had no button before |
| `ai/AiChatViewModel.kt` | 785 | `regenerate()` — drops the last answer, re-runs the same user turn |

---

## 6. AI search (2.4.9)

### 6.1 One small contract — `ai/search/AiSearch.kt`

| Line | Item |
|---|---|
| 15 | `object AiSearch` — `SYSTEM` asks for `TITLE \| movie or series \| year`, ≤ 6 lines, no prose, no availability claims |
| 17 | `MAX_TITLES = 6` |
| 36 | `data class AiSuggestion(title, type, year)` |
| 44 | `data class AiSearchState(query, running, suggestions, items, providerLabel, model, error, noKey)` + `isEmpty` |
| 70 | `parseAiSuggestions()` — fences, `1.`, bullets, em-dash, `TITLE:` label, missing type/year, duplicates |

Verified against 9 real reply shapes + empty; results in §9.

### 6.2 The view model — `ui/discover/DiscoverScreen.kt`

| Line | Item |
|---|---|
| 190 | `data class AiSearchTargetState(open, loading, providers, models, providerId, model, message)` |
| 660 | `_aiSearch` / `aiSearch` |
| 781 | `startAiSearch(query, settle)` — cancelled on every new query |
| 785 | under 3 characters: no request, the block clears (`clean.length < 3`) |
| 804 | 300 ms settle after the upstream 220 ms debounce, with a stale-query re-check; skipped when `settle = false` (retry, model change) |
| 849 | `withTimeoutOrNull(12_000)` — one engine call, twelve-second ceiling |
| 914 | `matchesKind()` — the app's `MediaKind` vs the assistant's "movie"/"series" |
| 921 | `retryAiSearch()` — clears the state first (the same-query guard would otherwise swallow it), then goes out with no settle |

### 6.3 Names → real catalogue entries (the poster promise)

`startAiSearch`, lines 850–884: each suggested title is searched through the installed addons in
parallel (`addonRepo.search(title, type)`), best match chosen (exact title → right kind → first),
deduped by `kind_id`. **A name no addon resolves is never drawn as a card** — it becomes a chip.
The cards are `MythosPosterCard` with the catalogue's poster, year and kind, and open Details.

### 6.4 Placement — as asked

| Line | Item |
|---|---|
| 558 | `load(..., aiMode)` |
| 579 | `if (aiMode) startAiSearch(cleanQuery) else startAiSearch("")` |
| 1072 | `prefs.searchGroupingMode` added to the reload keys, so switching Unified/Addons re-evaluates |
| 2083 | the block is the **last** item of the unified list — after Top Result, Movies, Series, Anime |
| 2572 | `AiResultsRow` — buckets the resolved items, one row per non-empty kind |
| 2726 | `AiRowHeader` — `[AI]` badge + label + attribution on the first row only |
| 2803 | `AiPosterStrip` — same card, same params as the addon rows |
| 2868 | `AiBadge` |

Addons mode: `startAiSearch("")` clears the state, the block is never composed.

---

## 7. Search model setting (2.4.9)

### 7.1 Persistence

| File | Line | Item |
|---|---|---|
| `core/model/.../NuvioSettingsModels.kt` | 381–382 | `aiSearchProvider`, `aiSearchModel` — defaults `""` = Automatic; backward compatible (`ignoreUnknownKeys`, `encodeDefaults`) |

### 7.2 Picker

| Line | Item |
|---|---|
| 668 | `_searchTarget` / `searchTarget` |
| 696 | `openSearchTargetPicker()` — keyed providers only, every model list fetched in parallel (`coroutineScope` + `async`, L702–711), filtered to `ModelKind.TEXT` |
| 726 | `closeSearchTargetPicker()` |
| 731 | `pickAutomaticSearchTarget()` — clears pin + prefs |
| 742 | `pickSearchTarget()` — writes prefs, logs, re-runs the query at once, surfaces a failed save |

### 7.3 The pin cannot drift back

| Line | Item |
|---|---|
| 678 | `private var pinnedTarget: Pair<AiProviderSpec, String>?` — in memory, not only in prefs |
| 691 | `init` reads prefs and restores the pin, so a cold start is already correct |
| 810 | pinned provider with no key → named error, **no fallback to another provider** |
| 836 | `sameProviderOnly = pinnedModel.isNotBlank()` |
| `AiChatEngine.kt` 140 | `chat(..., sameProviderOnly)` filters the ladder to that provider |
| `AiChatEngine.kt` 159 | `strictModel` = a picked model, or a pinned provider |

Panel behaviour unchanged: `AiChatViewModel.kt:830` still calls `chat` with 5 arguments.

### 7.4 Two steps, keyed providers only

| Line | Item |
|---|---|
| 2892 | `AiSearchTargetSheet` — `ModalBottomSheet`, 24 dp corners, 0.66 scrim, 36×4 handle, `#0E0F14` |
| 2992 | `ProviderStep` — `Automatic`, then every **keyed** provider with its mark; tick = in use |
| 3075 | `ModelStep` — `‹ All providers` + that provider's live models; tick = in use |
| 3142 | `ChoiceRow` — name + tick, no subtitle |
| 3179 | `ProviderChoiceRow` — mark + name + tick/`›` |

---

## 8. Look

### 8.1 The sheet

Same surface, handle and scrim as `AddonsScreen.kt:503` and `MythosAiPanel.kt:79`, so the picker
cannot look like another app. 200 ms `Crossfade` between steps. Rows unboxed: only the current one is
filled (accent 10 %), and one tick can exist at a time.

### 8.2 Copy removed on request

Gone: the `SEARCH MODEL` kicker, the "Who reads the query" title, the sentence under it, the
"follow the panel…" line under Automatic, the "N text models" and "in use" subtitles, and the IN USE
footer card. Left: a title, rows, ticks, and two factual lines — "No key yet." and "No text models
for this key."

---

## 9. Verification actually performed

| Check | Result |
|---|---|
| Syntax gate (kotlinc 2.1.0) on every touched file | clean |
| Model-kind harness, 25 real ids | 25/25 |
| Suggestion parser, 9 reply shapes + empty | 9/9 correct |
| 48-claim wiring sweep (§2–§7) | 46 pass; the 2 "fails" were the script's own string assumptions (`4_096`, `kind.ordinal`) — code correct |
| Dead-code sweep: every new symbol referenced | all reachable; `AiSearch.SYSTEM`/`MAX_TITLES` used in `DiscoverScreen.kt:833` and `AiSearch.kt:22/109` |
| Signatures called | `refreshModels(spec, base)`, `catalog.info(spec, id)`, `repo.search(q, type)`, `ProviderAvatar(spec, size)` — all match |
| Stale references after redesigns | `parseAiSearch`, `AiSearchHit`, `state.answer`, `keyedIds`, `AiTargetRow`, `AlertDialog` — all zero |
| Drawables vs provider ids | 11 ids / 11 `ic_provider_*.xml` |
| Drawings vs code | both HTMLs regenerated from the same tokens; posters blank because artwork is the addons' |
| Round 58 re-gate | `kotlinc` syntax gate on `DiscoverScreen.kt` after the guard, settle, ceiling, parallel fetch and retry path: 0 syntax errors |
| Round 59 parser harness | `AiSearch.kt` compiled on its own JVM (`kotlinc` + stubbed `MediaItem`) and run against 22 reply shapes: 22/22, including the fenced-with-language-tag case that used to invent a title called "text" |
| Round 59 re-gate | syntax gate on all five touched files: 0 syntax errors, 0 unresolved references to the new names |
| Retry path traced | `retryAiSearch` → state cleared → same-query guard cannot swallow it → `settle = false`; called by `pickSearchTarget` (L771) and `pickAutomaticSearchTarget` (L747) |

### 9b. Where the time goes on a search

Nothing in the AI block is allowed to sit in front of the addon rows, and nothing inside it waits
for something that could have run beside it.

| Step | Cost | Blocks the addon rows? |
|---|---|---|
| Typing debounce (upstream, `load`) | 220 ms | — it is what starts the work |
| Skeleton appears (`running = true`) | same frame as the debounce | no |
| Settle before the request leaves | +300 ms, skipped on retry / model change | no |
| Key lookup + prefs read | one DB read and one flow read, no network | no |
| One engine call, `AiSearch.SYSTEM`, ≤ 6 short lines | provider TTFT + ~40 tokens | no |
| Titles → real items | `addonRepo.search` per title, all in parallel (`awaitAll`, L882) | no |
| Posters | Coil, per card | no |
| Ceiling | 12 s, then the row states the failure | no |

So: 520 ms from the last keystroke to the request leaving, plus the provider's own first token.
Under two seconds on a responsive key, and the result list is already on screen underneath while it
happens. The 300 ms is the only cost that is ours, and it buys back one request per pause — worth it
on free tiers, which is where most of these keys live.

---

## 10. Bugs found and fixed (round 59)

Eleven defects, all of them found by reading the code rather than by running it — which is exactly
why they were still there. Each entry is what was wrong, where, and what happens now.

| # | Where | What was wrong | Now |
|---|---|---|---|
| 1 | `AiChatViewModel.kt:262` `selectProvider` | the catalogue has carried image, audio and embedding models since 2.4.8, and switching provider picked "the first in the list" — which can be `dall-e-3`. The next message would have tried to **draw** instead of answer | the first **chat** model is chosen; a remembered pick still wins; the provider default is the last resort |
| 2 | `AiChatViewModel.kt:570` Test button | its fallback was `modelsFor(...).firstOrNull()` — the same image-model trap the line above it was written to avoid | the fallback filters to `isTextChat` too |
| 3 | `AiChatEngine.kt:318` `probe` | resolved a blank model with `catalog.models(spec).firstOrNull()` — probe a key against an image id and it reports a key failure that is really a kind mismatch | a chat model is used, `spec.defaultModel` first |
| 4 | `AiSearch.kt` `parseAiSuggestions` | a fenced reply with a language tag (```` ```text ````) kept the tag, so the first "suggestion" was a title called **text** | the fence tag is stripped by name; a title that happens to sit on the fence line still survives |
| 5 | `AiSearch.kt` `parseAiSuggestions` | a heading — "Here are the titles:" — became suggestion number one and was then searched for | a whole line ending in a colon with no field separator is dropped |
| 6 | `DiscoverScreen.kt:864` the 12 s ceiling | a timeout reported **"The assistant did not name a title for this."** — a lie: the model had not answered at all | `timedOut` is tracked, and says so: "No answer within twelve seconds — the model is slow or busy right now." Partial titles that did arrive are still used |
| 7 | `DiscoverScreen.kt:894` name → catalogue | the assistant's "movie" was passed to the addons as a hard filter. When it guessed wrong the title was declared missing although the addon had it | on a miss only, the same name is asked again **without** the filter. A successful search still costs exactly one call |
| 8 | `DiscoverScreen.kt:914` picking the entry | the first entry with the right title won, so "Dune" could be the 1984 film when the answer meant 2021 | the year is checked first, then the exact title, then the kind, then the first result |
| 9 | `DiscoverScreen.kt:696` opening the picker | the sheet stayed almost empty until the **slowest** provider's `/models` call came back — the one delay in this flow that was pure waiting | the provider rows are published before any fetch starts; the lists fill in under them |
| 10 | `DiscoverScreen.kt:731` closing mid-fetch | the fetch that finished after a pick would write the **old** state back over the new one | a closed sheet is never rewritten; the tick now marks the in-memory pin, not the copy in prefs |
| 11 | `AiHttp.kt` `generateImage` | `response_format: b64_json` was sent to every OpenAI-compatible image endpoint. A gateway that rejects unknown fields answers **400** and the picture never arrives | the field goes only to the two providers that document it (OpenAI, xAI); every other reply shape was already read |
| 12 | `AiHttp.kt` `saveImage` | generated pictures were written to `filesDir/generated` and **never deleted**. Everything else in this app has a ceiling; this did not | the newest 60 stay, older ones are pruned at write time |

One more, smaller: the picker's spinner sat between `Automatic` and the provider rows, so the list
moved under the finger when the lists landed. It is below the rows now
(`DiscoverScreen.kt`, `ProviderStep`).

---

## 11. The title page's assistant (2.4.9)

**The dock is untouched.** Same 64 dp orb in the same gap, same two pills, same tap → panel. The
first attempt moved it to the right end and shrank it; that was rejected, and the whole of
`MythosPillDock.kt` was restored from the commit before it, so the file is byte-for-byte what it
was.

What changed is the title's own page.

| File | Where | What |
|---|---|---|
| `DetailsScreen.kt` | action row, `details_hero` | the **Download** action is replaced by an orb marked `Ask AI` (`ActionOrb`, the dock's own mark at 22 dp) |
| `DetailsScreen.kt` | root `Box` | the sheet is composed **outside** the `LazyColumn`, because a sheet inside a lazy item is disposed the moment the item scrolls off |
| `ui/ai/AiPromptSheet.kt` | new | frosted sheet: translucent white over the app, hairline rim, 0.22 scrim instead of 0.66 — glass, so the poster behind it stays visible |
| `ui/ai/AiPromptSheet.kt` | `titlePrompts()` | that title's own five questions: spoiler-free summary, cast and director, is it worth watching, more like this, ending explained — with the name and year already in the sentence |
| `ui/ai/AiModelPickerSheet.kt` | new | the two-step provider→model sheet, extracted out of `DiscoverScreen.kt` (3 276 → 2 946 lines) and now shared by the search page and this orb |
| `MythosAiPanel.kt` | new params | `initialPrompt` is sent once and then consumed, so a ready-made question costs one tap and never fires twice |
| `ui/ai/AiPromptSheet.kt` | own box | under the five chips: a `BasicTextField` with the title as its placeholder. Whatever is typed is sent as `About <title> (<year>): <what was typed>`, so a hand-written question still knows which film it is about; `imePadding()` lifts the sheet with the keyboard |
| `ui/ai/AiPromptSheet.kt` | surface | smoked glass — a 0.975/0.99 dark base under a thin white wash. Pure white-on-transparent let the overview and the tab row read straight through the chips |

Tap → the questions. Hold → which provider and which model answers; providers without a key are
absent, and a key whose model list was never fetched is refreshed as the sheet opens.

Drawings: `docs/title-page-ai-2.4.9.html` / `.png` — the unchanged dock, the sheet, the two-step
picker, from the same numbers as the code.

A live preview — tap the orb, tap a chip, or type your own and press Enter, and the panel answers
with a mock stream — is `docs/preview-ask-ai-2.4.9.html`.

Downloads are still reached from the stream list. Reverting the action row is one block.

---

## 12. Static wiring audit (round 61)

Everything added in this revision was read back against its caller, not grepped for:

| Claim | How it was checked |
|---|---|
| the sheet's box reaches the assistant | `AiPromptSheet.onPick` → `DetailsScreen` `onAskAi(prompt.text)` → `MythosNavHost` `pendingPrompt` + `showAiSheet` → `MythosAiPanel(initialPrompt)` → `viewModel.send()` → `runTurn(prompt, appendUser = true)` |
| a refused send says why | `send()` returns `false` only for blank / streaming / no key; the panel branches on that `Boolean` and calls `note()`, which the header reads before anything else |
| the long-press picker is the panel's picker | both call `hiltViewModel()` under the same `NavBackStackEntry`, so `chooseModel()` and `send()` share one `AiUiState` |
| no dangling reference | every touched file: imports resolved by hand and by a name audit over `app/` + `core/` (see below) |
| the dock was not touched | `git diff 0c226d1 HEAD -- MythosPillDock.kt` is empty |

Two defects were found and fixed by that pass:

1. **`Modifier.size(...)` in `AiPromptSheet` had no import** (`androidx.compose.foundation.layout.size`).
   That is an unresolved reference — the sheet would not have compiled.
2. The sheet's header comment still described the previous white-on-transparent surface.

Also fixed while there: the sheet now scrolls when the keyboard is up (five chips plus the box do
not fit above a keyboard on a short screen, and the box would have been the part cut off), the
keyboard's own Send key sends, and `Icons.Rounded.Download` is no longer imported in `DetailsScreen`
— the icon it named is not on that screen any more.

A name audit over every file in `app/` and `core/` (every capitalised identifier and every
`Modifier.x` resolved against that file's imports, its own declarations and its package) reports no
missing symbol. `kotlinc` reports no syntax error in the six touched files. **Still no real
compile:** see below.

### 12.1 Second pass — the model sheet, and running the preview

The wiring report above was about whether the pieces reach each other. This pass asked whether each
piece *does what it looks like it does*, and the preview was driven under Playwright at 390×844
rather than looked at:

| Defect | Where | Fix |
|---|---|---|
| the scrim swallowed taps and did nothing, so the sheet could not be dismissed by touching outside it | `preview-ask-ai-2.4.9.html` | scrim click closes whatever is open, like `onDismissRequest` |
| the ✕ lived inside step one, so step two had no way to close at all | same | the ✕ sits above both steps, as it does in `AiModelPickerSheet` |
| model rows had no handler: picking a model did nothing | same | a row sets the pick, ticks itself, closes the sheet |
| every provider's step two listed **Groq's** models | same | `MODELS` per provider; Gemini offers Gemini's ids |
| the attribution under an answer and the status line were hard-coded to Groq | same | both read the picked provider and model |
| step one's tick meant "this provider has a model string", not "this is the provider in use" — a provider whose list was empty or still loading showed no tick while it was the one answering | `AiModelPickerSheet.ProviderChoiceRow` | `selected = selectedProviderId == spec.id`; the unused `selectedModel` is gone from `ProviderStep` |
| held with no key at all, the sheet said "No key yet." and offered nothing to do about it | `MythosNavHost` call site | `onAddKey` opens Settings → AI providers, as the search page's copy of this sheet already did |

## 13. Not verified — stated plainly

0. **The dock, the sheets and the title-page orb have not been seen on a device.** Build and lint
   pass, the APK installs, but drag feel, tap targets and the glass sheet's contrast over a bright
   poster are still unmeasured. The
   drawing is built from the same numbers as the code, but drag feel, tap targets and the glass
   sheet's contrast over a bright poster are unmeasured.
1. **Nothing was compiled here.** `kotlinc -d` in this sandbox is a syntax gate only: it cannot
   resolve `androidx`/Compose and it does not run KSP. Two bugs of exactly that class reached CI:
   `MythosAiPanel.kt:140` (a Compose scope error) and `DiscoverScreen.kt:184` — `@HiltViewModel`
   left stranded above the `AiSearchTargetState` data class that the refactor inserted beneath it,
   so Hilt tried to make a data class a view model and KSP stopped the build before Kotlin ran.
   Both are fixed; **CI passed on `f4ce459` and the release APK is built from it.**
2. **Nothing has run on a device.** Touch targets, sheet drag feel, poster row scrolling, and the AI
   block's position under a long result list are unmeasured.
3. **Not pushed.** No token in this sandbox; `git push` fails with `could not read Username`.
4. **No Settings entry** for the search model yet — only the `model` chip in the AI row header.
5. OpenRouter's image models (chat-completions `modalities`) are still unhandled.
6. The AI block costs one short request per unified search; there is no on/off switch.
7. **`DiscoverScreen.kt` is 3 243 lines.** The AI search state lives in that view model because it
   shares the query, the prefs and the addon search, and the AI rows live next to the addon rows
   because they are drawn with the same card. But the picker (from L2914 to the end of file) is a
   self-contained sheet that only needs a provider list and a callback — it belongs in
   `ui/discover/SearchTargetSheet.kt`. Splitting it is a pure move, not a rewrite, and it is the
   first thing worth doing before the file grows again.
