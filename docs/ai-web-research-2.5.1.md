# 2.5.1 — the assistant reads the live web

Two things, both about the chat: it now scrolls itself, and it can look things up.

## 1. The transcript follows the reader

`AiChatTab.kt` keeps a `LazyColumn` in `reverseLayout`, so item 0 is the newest message. Two
effects move it:

| When | What happens |
|---|---|
| A turn the reader typed (`userTurns` changes) | Always scrolls to the newest message, even if they had scrolled up to re-read something. Sending is the instruction to look at the answer. |
| A stream arriving (`messages.size`, last message length) | Follows only while they are still near the bottom (`firstVisibleItemIndex <= 1`). A growing answer must not drag the screen out from under someone reading further up. |

Both wait one frame (`withFrameNanos`) before jumping. The list is keyed by message id, so a new
turn is inserted without moving the item on screen — the answer that arrives next is laid out
*below* the fold, which is exactly the bug: the jump used to land short by the height of the new
message. Waiting for the frame that added it fixes that.

## 2. Web research

`ai/data/WebResearch.kt` (new) fetches the live web on the device and hands it to the model as
context. It is done here rather than through a provider's search tool because the calls this app
makes are plain chat completions with no tools: doing it locally means it works on Groq, Gemini,
Z.ai, Cerebras, Mistral, OpenRouter and any custom OpenAI-compatible server alike.

- `worth(query)` — a greeting, a slash command or a two-word line is answered without a search.
- `look(query)` — one search, three pages, 1800 characters each, all with short timeouts.
  - First the open web (DuckDuckGo's no-JavaScript HTML endpoint, redirects unwrapped).
  - If that is blocked, empty or a challenge page, Wikipedia's own search plus plain-text
    extracts — a real API, no key, no bot wall.
  - If both come back empty the answer is exactly what it was before: no context, no error.
- `Bundle.asPromptBlock()` — numbered sources with their URLs, so the model can cite them and the
  reader can check them.

Wiring: `runTurn()` in `AiChatViewModel.kt` calls it on `Dispatchers.IO` before `engine.chat(...)`,
and appends the block to `SYSTEM_PROMPT`. `researching` is set while a fetch is in flight and is
cleared by `stop()` as well, so a cancelled turn cannot leave the panel saying it is searching.

The switch is the globe to the left of the model chip in the composer: lit means on, and a ring
turns around it while a fetch is running. It is persisted as `aiWebResearch` (default `true`).
