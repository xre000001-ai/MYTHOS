# Round 18 — the assistant's own tools · 3.2.0 (`versionCode 296`)

Two reports, one release.

1. **"Detailed page agei thik chilo back daw"** — the previous details page, restored.
2. **"browser or Google search er Jonno tools add koro ai er Jonno, ai jeno metadata addon catalog
   ber read korteh pare … Dekho kono search tool, browsing tool ase ni"** — the assistant was asked
   to be given tools, and told, correctly, that it had none.

---

## 1. The details page, put back

Round 17 rebuilt the details hero with Nuvio's own geometry: a taller hero, the artwork scaled 1.08,
a seven-stop gradient into the page colour, and a `featherArtwork()` alpha mask for Cinematic built
on a 17-stop smoothstep. It was measured, it was Nuvio's numbers — and it was the wrong page.

`DetailsScreen.kt` was restored from `96d66e9` (the 3.0.0 state) and `featherArtwork()` plus its four
imports were removed from `core/designsystem/.../ArtworkBackdrop.kt`, so nothing dead ships. Round 17
touching only those two files is what makes a clean revert possible; the history keeps the experiment,
the build no longer carries it.

Everything else round 17 fixed stays: Wikimedia's user-agent split (`BROWSER_UA` for HTML and feeds,
`API_UA` for the Wikipedia and IMDb JSON endpoints), question-to-query resolution, IMDb and Google
News as sources.

## 2. Why the assistant had no tools

A chat-completion endpoint **has no tools of its own**. Every hosted assistant that appears to search
the web is an application around a model: the application declares the tools, the model answers with
"call `web_search` with this argument", the application runs it, and the result goes back into the
conversation as a fact.

Until now MYTHOS did the first and last part but skipped the middle: it researched and injected the
text, so the model could read facts but could never ask for one. Ask it to use a search tool and it
answers — truthfully — that it has no such tool. That is exactly what was reported.

So the middle part now exists.

### The four tools

`AiToolbox` (`ai/data/AiToolbox.kt`) declares them and runs them. All four answer in JSON, never in
prose, so the model reads fields instead of guessing at a sentence; a failure answers `{"error": …}`
rather than throwing, because a tool that breaks should be information for the model, not a dead turn.

| Tool | Reaches | Called when |
|---|---|---|
| `web_search` | the open web — IMDb, Wikipedia, Google News, the same four sources the research pass reads, freshest first | the answer depends on anything after the training cutoff |
| `open_url` | one page, as text, 4,000 characters | a snippet cited something the model wants to finish reading |
| `search_catalog` | **this device's** installed addons and their catalogs, 8 rows | the question is about what the user can actually watch |
| `title_details` | full metadata for one title from those addons: overview, cast, directors, genres, rating, runtime, status, season and episode counts | after `search_catalog`, or about a specific title |

`search_catalog` and `title_details` are the second half of the request: the model can now read the
metadata of the addon catalogs installed on the phone. Before this, the app knew what was on the
device and the model did not.

### The loop

`AiChatEngine.chat()` became a small state machine over one turn: up to **three** tool rounds, each a
normal streamed completion.

```
fitted turns → stream → tool calls?  ── no ──→ text was the answer → done
                  │
                 yes
                  ↓
        assemble calls (fragments keyed by index)
                  ↓
        AiToolbox.execute() each → JSON
                  ↓
        conversation += assistant(tool_calls) + tool(results)
                  ↓
              next round
```

Three deliberate rules inside it:

- **Text streamed before a tool call is preamble, not the answer.** A model that says "let me check"
  and then calls a tool must not leave that sentence on screen as the reply, so `produced` is reset
  when a round turns out to be a call.
- **The budget ends in an answer, not an error.** When the third round is also a call, the tools are
  taken away and the model is told to answer from what it already has. Left alone, a model can search,
  read, search again and never answer; the turn then failed with "the model sent nothing".
- **A tool-only round is not a failure.** `AiHttp` used to treat "no text" as a dead stream. It now
  tracks `toolCalled` and stays quiet, so the "connected, but the model returned no text" failure no
  longer fires on every successful tool round.

### Each provider, in its own dialect

| Wire | Declares | Replays | Streams |
|---|---|---|---|
| OpenAI-compatible | `tools[]` + `tool_choice: "auto"` | `assistant.tool_calls`, then `role: "tool"` with `tool_call_id` | `delta.tool_calls[]`, assembled by index |
| Gemini | `tools[].functionDeclarations[]` | `functionCall` parts, and `functionResponse` **under the user role** | `functionCall` part, name and args in one frame |
| Anthropic | nothing — documented, not pretended | n/a | relies on the injected research block |

Two things worth recording. Gemini cannot take `google_search` and `functionDeclarations` in the same
request — tools win, so grounding is off whenever the app offers tools. And a `functionResponse` filed
under the model role is read by Gemini as a call the model made to itself; it goes back as a user turn.

Gemini 3.x also **signs** every `functionCall` with a `thoughtSignature` and refuses the next request
without it — `400 · Function call is missing a thought_signature in functionCall parts`. Measured live:
a call replayed unsigned is rejected, and the same call replayed with its signature answers in round
two. The signature therefore travels on `AiToolCall.signature`: read out of the stream, carried through
the engine, put back on the part next to `functionCall`. OpenAI-compatible providers send none, and a
call without one is replayed without the field rather than with an empty one.

If a provider rejects the request for offering tools at all, that is recognised (`AiFailure.Kind.MODEL`
mentioning "tool") and the turn is retried once without them instead of failing over to a provider with
no tools.

### What the model is told

The system prompt now names the tools and says when to use them: call rather than guess when the answer
depends on anything after training, search the catalog first when the question is about what the user
can watch, keep arguments short, and never describe the call to the reader. Without that paragraph a
model sits next to `web_search` in its own request and still says it cannot browse.

The pre-research pass stayed. It is cheap, it runs in parallel on the device, and when it finds sources
the model starts the turn already holding the encyclopaedia entry — and can still search for whatever
that missed.

## Verification

- Live probes against Gemini 3.5 (the same key the app ships notes for): a `functionDeclarations`
  request answers with `functionCall: web_search {query: "Dune Part Three release date"}`; replayed
  with its signature and a `functionResponse` under the **user** role, round two answers in prose.
  Without the signature, the same request is a 400.
- `AppToolsTest` (11 cases), new: OpenAI declares the tools with their schemas and `tool_choice: auto`;
  no tools means no trace of them; the call and its answer are replayed on the right roles; a
  fragmented `delta.tool_calls` is read as `index / id / name / arguments`; Gemini declares
  `functionDeclarations` and *not* `google_search`, even on a grounded turn; the call is replayed as a
  model turn and the response as a user turn (counted); a `functionCall` frame is read; Gemini's
  `thoughtSignature` comes out of the stream and back into the next request; a call without one is
  replayed without the field; Anthropic is sent none of it and the conversation is untouched.
- `GroundedRequestTest` unchanged and still green: the provider's own search is asked for only when
  the caller asked for grounding.
- CI green before tagging: unit tests debug + release, Android Lint, `assembleDebug`.
- Nothing here is claimed as working on a device until the release APK is built by CI — the local
  Gradle build does not fit in this sandbox's memory, which is why every round is compiled by CI.

## Left alone on purpose

- Anthropic is not given the app's tools. Its `tool_use` arrives as a content block, not as a message
  role; the response format differs again, and shipping it half-done would trade a working research
  path for a broken one. It keeps the injected research block.
- The four sources behind `web_search` are the ones round 17 proved reachable. DuckDuckGo's HTML
  endpoint has been answering browsers with an anti-bot page for months and was removed then; it is
  not back.
- No permission, service or background job was added. Every tool call happens inside the turn that
  asked for it, in the same IO scope as the request.
