# Round 21 audit — 3.4.1

Three reports, one rule: change nothing that already works. Everything below is additive or a
correction of the exact line that produced the behaviour, and the round-16/17 geometry — the hero
crop, the framing bias, the back button — is untouched.

---

## 1. "I switch the provider or the model and it does not switch — sometimes the first provider's
first model answers"

Four separate faults were stacked behind that one sentence. Each is small on its own; together they
explain every symptom in the report.

### 1.1 The pick was forgotten between sessions

`AiUiState.chosenModel` — the map that remembers what you chose on each provider — started **empty**
on every launch. The saved model *was* restored into `state.model`, but nothing told `chosenModel`
about it, so the first time you moved to another provider and back, the "remembered" model was
`null` and the fallback — the first chat model in the catalogue — took over. That is a switch that
apparently undid itself.

**Fix.** `init` seeds `chosenModel` with the restored pair, so the model the panel opens on is
treated as your pick from the first frame (`AiChatViewModel.init`).

### 1.2 A model list arriving late rewrote the selection

`refreshModels` ended its model decision with `ids.firstOrNull() ?: spec.defaultModel`. A refresh is
fired by `selectProvider`, by `chooseModel`, by `watchKeys`, and on a cold start for every provider
whose list was stale. Any one of them landing a moment after you picked moved the selector to
whatever sorted first — and the first id of a modern catalogue is frequently an image, embedding or
audio model, which cannot answer a chat turn at all. The next send then came back empty: "it gets
stuck".

**Fix.** The decision is now: a non-blank model is never replaced by a listing. The list only
supplies a model when there is none, and then it prefers a chat model (`refreshModels`). The
"is not on this key — pick another model" notice is unchanged, so a genuinely missing id is still
reported rather than hidden.

### 1.3 A cooling provider lost its place in the queue

`AiChatEngine.chain()` ordered providers as `healthy + cooling`, partitioned *after* the preferred
provider was moved to the front. So the preferred provider went to the front and was immediately
sorted to the back by the same partition — one 429 in an earlier turn pushed your pick behind every
other key on the device for the whole cooldown window, and the reply arrived from the first provider
in the list on its first model. Exactly the reported symptom.

**Fix.** The preferred provider is sorted on its own and always leads: `[pick] + healthy + cooling`.
A cooling pick gets one attempt; if the provider still refuses, the failure is reported instead of
being answered silently from elsewhere. Cooldown still applies to every other provider.

### 1.4 The request was built from live state, not from the pick

`runTurn` captured `requestedModel` for its labels — and then passed `_state.value.model` to the
engine. The web-research phase sits between the two, and it can run for seconds; anything that
touched the selection in that window (a refresh, a second tap) sent the request out as a different
model than the one the bubble would be labelled with.

**Fix.** `preferredModel = requestedModel`. The pick is captured once, at send, and that is what
goes on the wire.

### What was deliberately *not* changed

Failover still exists. If the provider you picked is *reachable* and refuses the model (retired id,
no access, bad parameter), nothing else answers — that was round 20's `strictModel` rule and it
holds. If the provider itself fails (bad key with no spare, server down, quota exhausted), the
ladder still moves on, and the header still says `answered via …` plus the `⚠ … did not answer, …
did` line in Diagnostics. A dead end that answers from somewhere else and says so is better than a
dead end that answers nothing; what was wrong was doing it *silently* and *first*.

---

## 2. Discover: no heading, no layout button, and a real mic

- The `Discover` display heading and the round grid/rows button beside it are gone. That button was
  the one that turned the page into a wall of every title, and it was the only thing in that row
  besides the word. The screen now opens on the search field and the trending rows.
- Search mode keeps its header, because `Unified / Addons` has to live somewhere and the word
  `Search` is what distinguishes the two modes. The now-unreachable grid/rows branch was removed
  rather than left behind a flag.
- Grid mode is still a preference (`discoverDefaultLayout`); it is simply not a button on this page.

### The mic

The field's trailing slot now holds **clear + mic**. The mic always shows, including when there is
text, because replacing what was typed with what was said is the common case.

- It uses the system recogniser (`ACTION_RECOGNIZE_SPEECH`), so the phone's own listening UI opens
  and hands back text. No `RECORD_AUDIO` permission of ours is requested and no audio is buffered —
  the recogniser app already has the microphone, and this is scope we do not need.
- The keyboard is dismissed before the sheet opens, so the two never fight for the screen.
- Language is the phone's own (`Locale.getDefault()`), so a Bengali title is recognised as Bengali;
  the recogniser's sheet can still be switched there.
- The result is written straight into the query and the search effect (keyed on `trimmedQuery`)
  fires. A one-character result is force-released past the debounce, the same path the keyboard's
  Search action uses.
- Three failure modes each say something under the bar for four seconds: nothing heard, no
  recogniser installed (`ActivityNotFoundException`), microphone blocked (`SecurityException`).
  Cancelling is silent — a user who closed the sheet knows what they did.
- `AndroidManifest.xml` gained two `<queries>` entries for `android.speech.action.RECOGNIZE_SPEECH`
  and `android.speech.RecognitionService`; without them Android 11+ hides the recogniser from this
  app and the mic reads as dead on a phone that has one installed.

---

## 3. Details page: the hero now melts into the page instead of stopping on a line

The report was precise: the picture does not blur — it *suddenly goes* blurry. Two edges caused it.

1. **The billboard's bottom edge.** The hero is a hard-edged crop, and everything under it is page.
   On key art whose lower third is already soft, that straight cut is where the eye lands.
2. **The page wash.** In Cinematic mode the same artwork sits blurred behind the whole page, at full
   strength from the very top. At the billboard's edge the wash was therefore already there, so the
   transition was sharp-photograph → smear in one step.

**Fix, in two lines of geometry, no new artwork:**

- `CinematicBackdrop` gained `washStartFraction`. The wash is held at zero under the billboard and
  rises to full strength over `WASH_FADE` (16 % of the page) below it, using a `DstIn` mask in the
  image's own offscreen layer. Details passes the billboard's real height as a fraction of the
  page, so the number is geometry, not a guess. Default `0` keeps the full-page wash for Home and
  Streams — nothing else on the app is affected.
- The hero gained a bottom ramp (96 dp on phones, 128 dp on wide) from transparent to the colour the
  content below is actually drawn on — `canvasColor`, or the dominant page colour in that mode. Six
  stops, so it reads as one continuous falloff rather than a banded gradient.

Result: the picture ends where the eye expects it to end, on a colour that is already the page's, and
the wash arrives underneath afterwards. No blurred band, no edge.

### Not changed

`96d66e9` behaviour stands: hero height, `BiasAlignment` framing, `HeroAtmosphericScrim`,
`MythosHeroArtwork` candidate chain, the back button, the poster transition. The round-17 feather is
not back.

---

## Verification

`gradle testDebugUnitTest test`, `:app:lintDebug` and `:app:assembleDebug` on CI. The AI changes are
pure state-machine ordering (no wire format touched), so the round-20 provider probes still describe
the requests: one model id, `browser_search` only when grounded, reasoning separated from the answer.

---

## House style

Written in English, top to bottom — release notes, audits, commit messages and replies. Bengali
appears only where it is quoted (a report, a title). A release body is read by people skimming a
version page, and by whatever model the user asks about it; one language is enough for both.
