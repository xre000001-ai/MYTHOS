# Full-app audit — 2.5.8

Round 9. The brief was a whole-APK diagnosis, with the assistant held to a higher bar than the rest:
it has to feel smooth, and it must never spend a token it does not have to. Nothing here is a guess
about how the code behaves — every entry was read in the source before it was touched, and every
change carries the reason in a comment beside it.

Scope read in full: `ai/` (4,645 lines across engine, view model, wire, stores, search),
`ui/ai/` (10 files), `ui/discover/` AI search path, catalog/hero settings, the two stores that grow,
and the render path (`AiMarkdown`, `AiChatTab`).

---

## 1. Tokens that were being spent for nothing

| # | Where | What happened | Fix | File |
| --- | --- | --- | --- | --- |
| 1 | `AiHttp.stream` | **Stop did not stop the request.** It cancelled the coroutine, which left `execute()` blocked on the socket until the provider finished writing — the answer kept being generated, and billed, for a reader who had walked away. | The call now registers a cancellation hook and cancels the OkHttp call when the coroutine dies: Stop, the 12 s search ceiling, or leaving the screen. | `ai/data/AiHttp.kt:177`, `:317` |
| 2 | `AiHttp.stream` `.catch` | A cancelled turn was mapped to `Kind.UNKNOWN`, so a Stop could surface as "connection failed (Canceled)" and, in the ladder, look retryable. | `CancellationException` is rethrown, not reported. | `ai/data/AiHttp.kt` |
| 3 | `AiHttp.generateImage` | Same leak as #1, on the most expensive request the app makes. | Same cancellation hook. | `ai/data/AiHttp.kt:442`, `:477` |
| 4 | `AiChatEngine.chat` | The panel trims history to ~12k tokens for **every** model. A small-context model therefore received a prompt it rejects with a 400 — one wasted round trip, then the ladder moved on and paid for the *same long prompt again* on the next model. | `fitTurns` trims to the window of the model about to be tried, keeping the question and dropping the oldest turns. Only a catalogue that states a window is trusted. | `ai/engine/AiChatEngine.kt:111` |
| 5 | `WebResearch.look` | Every turn re-fetched the same pages and appended ~5.4k characters to the system prompt again. | A 10-minute LRU (8 entries) serves a fresh bundle without a fetch, so the same subject costs nothing the second time. | `ai/data/WebResearch.kt` |
| 6 | `AiChatViewModel.runTurn` | A follow-up question re-ran the whole live search even when it was still the same subject, paying for pages the conversation had already read. | Research is skipped when the new question shares half or more of its significant words with the last lookup. A new subject still searches. | `ai/AiChatViewModel.kt:889`, `:1103` |
| 7 | `AiChatEngine.probe` (the Test button) | Sent an uncapped chat request just to prove a key works. | Capped at 16 output tokens — enough for "OK". | `ai/engine/AiChatEngine.kt:395` |
| 8 | `DiscoverScreen.startAiSearch` | A query that came back with a 429, a timeout or an empty answer was asked **again** every time the same text settled, because the duplicate guard only covered "answered". | The guard covers "already asked", failed included. Only a deliberate act asks again: Retry, or a new model. | `ui/discover/DiscoverScreen.kt:795` |

Not changed, on purpose: the failure ladder itself (`candidates()`, `MAX_ATTEMPTS = 12`). Every rung
is only reached after a real rejection from the provider, and cutting the ladder short would turn
"one retired model id" back into a panel that cannot answer. It is bounded and it is logged.

## 2. Smoothness

| # | Where | What happened | Fix |
| --- | --- | --- | --- |
| 9 | `AiMarkdown` | **Every streamed delta re-parsed the entire answer**, then rebuilt an `AnnotatedString` for every block. A 10k-character answer was re-read from the top ~16 times a second on the main thread. | `MarkdownMemo` parses the document as blank-line-separated chunks and keeps each chunk, so a push costs the growing tail only. `MarkdownParser.split` is fence-aware, and the parser already terminates every block at a blank line, which is what makes chunk-caching equivalent to parsing the whole. Inline styling is memoised per block and colour pair. |
| 10 | `AiChatTab` | `state.messages.reversed()` copied the whole transcript on every recomposition — an allocation and a walk of every message per frame, while the answer streamed. | Indexed `items(count, key)` reads back to front instead; no copy. |
| 11 | `AiChatViewModel` | `accumulated += delta` copied the whole answer per token: quadratic memory traffic over a long reply. | `StringBuilder`. |
| 12 | `AiChatViewModel` | UI push cadence (60 ms, 150 ms past 8k characters) — checked, correct, left alone. It is the reason a 30-token burst is a handful of frames instead of 30. |

## 3. Checked and found correct

- `trimmedHistory` — 48k-character budget, always keeps the last user turn.
- Key ring failover, per-provider multi-key slots, quota snapshots, `AiLog` (capped at 1,500 lines).
- `AiConversationStore` — capped at 500 conversations / 2,000 messages, oldest dropped first.
- `AiUsageStore` — bounded per provider/key/slot.
- Streaming stop and regenerate paths; `finally` always clears `sending` and `streaming`.
- `AiSearch` — 6 titles, short system prompt, no availability claims; resolution goes back through the
  user's own addons so an unresolvable title is never drawn as a card.
- Reverse-layout scroll: following is a decision the reader makes; only the newest bubble can be
  regenerated.

## 4. Repository

- `README.md` brought up to date: versions (Kotlin 2.3.0, Media3 1.8.0, SDK 36, AGP 8.13.2), a
  Download line, the assistant and catalog/hero sections, a documentation index, and the current
  version.
- `docs/README.md` — one index for every document in `docs/`, so nothing has to be guessed at by
  filename.
- Version: `versionCode 287` / `versionName "2.5.8"`.

## 5. Verification

- Kotlin parse/balance gate over every touched file.
- CI (`.github/workflows/ci.yml`) is the compile gate: `assembleDebug`, lint, and the 158
  `:core:sources` unit tests must be green before this ships.
