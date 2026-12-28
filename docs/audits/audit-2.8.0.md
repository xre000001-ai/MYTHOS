# Round-14 audit — the providers' own research, Stream badges, banner removal

Reports this round:

1. *"Do the providers not have their own research? Fix research properly."*
2. *"The research chip showed failed and no answer came — fix whatever is broken on our side."*
3. *"Stream badges have problems with latency and stability."*
4. *"Remove that picture from GitHub."* (the banner)

## 1. Research now uses the provider's own web search first

The app fetched the web itself. Google and Anthropic both expose their search as a **server-side
tool** — the model searches, reads and cites inside one request — so that is now the first path:

| Provider | Tool |
|---|---|
| Google Gemini | `tools: [{ google_search: {} }]` |
| Anthropic Claude | `tools: [{ type: "web_search_20250305", name: "web_search", max_uses: 3 }]` |
| Everyone else (Groq, Cerebras, DeepSeek, Mistral, Z.ai, OpenRouter, custom) | no tool exists — the app's own RSS research, as before |

**Why it is measured rather than assumed.** Against a real free-tier key the grounded request came
back `429 RESOURCE_EXHAUSTED` while the same model answered instantly without the tool. A turn that
depended on the tool would simply have failed — which is exactly the "it does not answer" report. So
`AiGrounding` sends **one 16-token grounded handshake** per provider+model, caches the verdict (yes
for 24 h, no for 6 h), and the app's own research covers every turn where the answer is no. The
capability never becomes a single point of failure, and the request bodies are unit-tested so the
tool is present exactly when it should be.

## 2. "Research failed" and no answer

Three separate causes, all fixed:

- **The trading deadline.** The on-device search had a 4 s budget for a search plus three page
  fetches; on mobile data the search alone could spend it, leaving nothing to send. It is 6 s now,
  with the searches running in parallel, and the top pages are optional.
- **A stuck indicator.** `researching` was cleared inside the turn, so a cancelled turn (Stop, panel
  closed, provider died) left the globe spinning forever — which reads as a failed research that
  never ended. It is cleared in the turn's `finally` on every exit path.
- **Silence.** When research produced nothing, nothing said so. Now Diagnostics logs
  `web research · no sources` and the panel shows *"Live research found nothing — answering without
  it"*, so an answer built from the model's memory is labelled as such instead of looking broken.

## 3. Stream badges: latency and stability

`BadgePackCache` is the shared multi-pack cache behind every badge chip. Three changes:

| Problem | Fix |
|---|---|
| A stale or dead pack was re-fetched on **every** visit to Streams — up to 8 s of background work each time, forever | One fetch per URL at a time, and a failed URL is left alone for 30 minutes. Badges already cached keep drawing, so the cooldown costs only a retry that was going to fail |
| Each successful refresh wrote the whole pack JSON **twice** (per-URL key + a legacy mirror nothing reads) | One write. The legacy keys are still read, so an upgrade from an older build keeps its pack |
| A pack bigger than a pack (error page, redirect hole) was parsed and written like any other | Anything over 512 KB is refused before parsing |
| An exception inside the refresh could propagate into the Streams screen's composition | The whole refresh path is wrapped: a badge pack can no longer take the screen down |

## 4. The banner

`docs/assets/mythos_banner.jpg` is deleted and removed from the README and `docs/BRAND.md`. The repo
now carries exactly one piece of brand art — the helmet mark — and device captures of the app.

## Reviewed and left alone

A pass over the guarded `!!` sites (`AiMarkdown`, `PngTsUnwrapDataSource`), the `first()` calls on
provider flows, the badge image request cache and the Continue Watching hydration added last round
found no further defects worth a change: each `!!` follows a `matches`/`isNotEmpty` check on the
same value, and every `first()` sits on a `StateFlow` with an initial value.

## Verification

- New unit tests: `GroundedRequestTest` (4 cases: Gemini tool present only when grounded, system and
  output budget still carried, Anthropic server tool, OpenAI-shaped provider never sent a tool).
- CI: unit tests across all modules, Android Lint, `assembleDebug`, web preview.
- Release: built and published by the tag workflow.
