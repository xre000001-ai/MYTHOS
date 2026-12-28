# Round-15 audit — why Gemini "sent nothing", live film facts, and a Cinematic that is visible

Reported, with the app's own diagnostics pasted in:

1. *"AI integration is still wrong; look at how research works in other projects — latest live news
   and info is nowhere."*
2. Diagnostics: `native web search · Gemini · refused the search tool` → `✕ Gemini · the model sent
   nothing` → `failover Google Gemini → Groq` → answered by a different model.
3. *"Details page: Cinematic and Normal do the same thing."*
4. *"Fix the other buggy settings too."*

## 1. "The model sent nothing" — reproduced against the live API

The log was the clue: a `200` stream, a routed model, and then no text at all. Reproduced with the
same endpoint, the same question ("search about doomsday") and the same research block:

```
data: {"candidates":[{"content":{"parts":[{"functionCall":{"name":"web_research",
       "args":{"query":"Doomsday clock 2026 status"}}}]}}]}
data: {"candidates":[{"content":{"parts":[{"text":""}]},"finishReason":"STOP"}]}
```

**Gemini 3.x decides on its own to call a server-side research tool.** The endpoint hands the call
back instead of running it, the app looked only for text, found none, and reported "the model sent
nothing" — then failed over to a provider with no tools, which answered from memory. That is exactly
"the AI cannot research".

Two fixes, both verified against the live API:

- **Tools are switched off when the app is not the one offering one**:
  `toolConfig.functionCallingConfig.mode = "NONE"`. Measured: with it, the same question answers
  normally (`200`, text). With `google_search` declared (grounding allowed on the key), the field is
  left alone.
- **A tool call, a safety block or a recitation stop is now named** instead of arriving as silence:
  the candidate's `finishReason`, its `functionCall` parts and `promptFeedback.blockReason` all
  produce a sentence the reader can act on, and the ladder is free to try the next model knowingly.

Also rejected on evidence: `thinkingConfig.thinkingBudget = 0` returns `400 INVALID_ARGUMENT` on this
model, so it is not sent; and `google_search_retrieval` (the older tool) is refused with the same
`429` as `google_search` on a free-tier key.

## 2. Live facts the model does not have

The research bundle now carries three kinds of source, all fetched in parallel:

| Source | Why |
|---|---|
| **IMDb suggestion API** (keyless) | `Is Dune Part Three 2026 worth watching` → `Dune: Part Three (2026) · feature · stars: Timothée Chalamet, Zendaya · tt31378509`. Title, year, type and leads are the part of a film answer a model gets wrong from memory. A question naming no title returns nothing, so it costs nothing |
| **Google News RSS** (now always, not only for "newsy" wording) | A review headline is the answer to "is it worth watching" |
| **Bing RSS + top pages** | General web prose, as before |

The prompt also gained two rules learned from real failures: **never reproduce the research block
verbatim** (a quoted reply was what triggered the provider's recitation stop), and **prefer the
block's title/year/cast/rating/release date over memory, saying where it came from** — plus, when the
block has nothing on the question, mark the answer as possibly out of date instead of inventing
current details.

## 3. Cinematic and Normal now differ

They differed only by a tint, and a 20 % tint over a dark still is invisible. Cinematic now **pushes
the backdrop in slowly** (1 → 1.08 over 18 s, reversing) as well as tinting it with the film's own
colour; Normal is a still image with no tint. The scale is read inside `graphicsLayer`, so the hero
does not recompose every frame. The settings row now says what each mode does.

## 4. Other settings

A scripted pass over all **180** extended settings fields found **no field that is written and never
read** — every toggle has a consumer. Poster shape (`globalPosterShapeMode`/`posterShapeMode`/
`posterLandscapeEnabled`) is honoured by Home, Library and Discover through
`effectivePosterShape()`; `updateChannel` drives the update check; `backupIncludeSensitive` drives the
export. The settings that *looked* dead were the ones whose effect was too small to see, Cinematic
being the one reported and now fixed.

## Verification

- Unit tests: `GroundedRequestTest` +2 cases (tool shut-off present when ungrounded, absent when
  grounded), 6 in total in that class, plus the research-parser, hero-selection and markdown suites.
- CI green on the commit before tagging: unit tests (debug + release), Android Lint,
  `assembleDebug`, web preview.
