# Round 20 — the providers' own search · 3.4.0 (`versionCode 298`)

The report: *"Are bhi AI model gulor kasei toh online search thakar kotha, jemon tomar kase ase"* — the
models themselves should have a web search, the way I do. They do, and one of them is reachable with a
key already in the app. Two keys were supplied for testing (a Groq `gsk_…` key and the Gemini key);
both were used live, neither is stored in this repository.

---

## 1. What each provider actually offers, measured

| Provider | Its own search | Measured |
|---|---|---|
| **Groq** | built-in tool `{"type":"browser_search"}` | **works** on `openai/gpt-oss-20b` and `-120b`: the model searched (Exa-backed), read the results and answered with live facts — *"its Beijing premiere … has been scrapped"* — plus inline citations |
| Gemini | `google_search` grounding | **429, "exceeded your current quota"** on this key, on every model tried. The same answer as round 15; the app already probes before depending on it |
| Anthropic | `web_search` server tool | implemented (round 14), not re-tested — no key |
| OpenAI-compatible (OpenRouter, Mistral, Z.AI, Cerebras, custom) | none | a built-in tool type is a 400 there; the round-19 test that proves we never send one now uses OpenRouter instead of Groq |

Two facts came out of the Groq runs and both changed the code:

1. `reasoning_effort: "low"` is not optional with this model. At 300 completion tokens the whole budget
   went to thinking and the answer came back **empty**; with low effort and a real budget the answer
   arrived in 326 tokens.
2. The built-in browser tool **mixes with function tools** — the API accepts
   `[browser_search, function:…]` and the model still uses them. That is why a grounded turn can keep
   the app's catalog tools.

## 2. What the app does with it

- `AiProviderSpec.nativeSearch` — true for Groq, which is the OpenAI-shaped provider that has a
  server-side browser. `OpenAiWire` appends `{"type":"browser_search"}` when the turn is grounded and
  the provider has one; `tool_choice: auto` is only set when function tools are also present.
- `AiGrounding.supportedBy()` now includes native-search providers, and `usable()` **skips the probe**
  for them: a probe cannot prove anything when the tool runs server-side (a 16-token request returns
  no answer text, which would have been cached as a "no" for six hours).
- The view model escalates to provider search when the app's own research came back with **fewer than
  two sources**, not only when it came back empty. One weak source is not research; that is the point
  at which letting the model search for itself is better than handing it a page and hoping.
  The turn says so in the panel: *"Groq is searching the web for this one…"*.

The order is deliberate and unchanged in spirit: the app's own fast, cached, on-device research runs
first — it works on every provider and costs nothing — and the provider's search takes over where that
research is thin. Round 15's failure (a refused 429 tool leaving the turn with no research at all) is
exactly what that ordering prevents.

## 3. The bug that came out of it: thinking was in the answer

Groq's gpt-oss streams `delta.reasoning` before `delta.content`, and `OpenAiWire` returned both as
**answer text**. Every grounded answer therefore opened with paragraphs of the model deciding what to
search for. Gemini's `thought` parts were dropped instead of shown, so the two wires behaved in
opposite ways.

Now:

- `AiEvent.Thinking` is its own event. `OpenAiWire` maps `reasoning` / `reasoning_content` to it,
  `GeminiWire` maps thought-flagged parts to it, and `AiHttp` **accumulates it without emitting**.
- If the stream ends with no answer text and no tool call, the accumulated thinking is shown as the
  reply — which preserves the one case that motivated the old behaviour (a reasoning model that runs
  out of budget before writing a summary), without polluting every other answer.
- The provider's own search is recorded: `executed_tools` in a response or a stream frame writes one
  line to Diagnostics — *"provider ran its own web search for this turn"* — because "answered from
  memory" and "answered from the live web" should not look identical.

## Verification

- Live, before writing code: Groq model list (11 models, no `groq/compound` on this key), `browser_search`
  accepted on gpt-oss-20b/120b, `web_search` rejected with `tools[0].type must be one of [function, mcp]`,
  mixed tool list accepted, streamed frames carry `reasoning`, `executed_tools` and `x_groq`.
  Gemini grounding: 429 on three models.
- `ReasoningTest` (5 cases), new: Groq reasoning and DeepSeek's `reasoning_content` are thinking, not
  answer; a content delta is still an answer; Gemini thought parts are thinking; a frame with both
  prefers the answer.
- `GroundedRequestTest` (now 8 cases): Groq is asked for its browser tool **only** when grounded, with
  `reasoning_effort: low`; Groq's browser tool and the app's function tools travel together with
  `tool_choice: auto`; OpenRouter is still never sent a tool it does not have.
- CI green before tagging: unit tests debug + release, lint, `assembleDebug`.

## Notes for the reader

- Keys pasted into a chat are pasted in public. The Groq key was used only for these measurements and
  was never written into the app, the repository or a build; rotate it in `console.groq.com` and paste
  the new one into **Settings → AI & API keys → Groq**.
- Groq's free tier is 8,000 tokens per minute **per account**. A grounded turn sends the model about
  17,000 tokens of search results, so a few of them in one minute will hit the limit; the engine backs
  off and fails over, and the app's own research still covers the question.
