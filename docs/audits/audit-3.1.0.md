# Round-17 audit — why the assistant knew nothing about any film, and a details page that is Nuvio's

Reported: *"the AI knows no information about any film, it cannot research, no knowledge — every AI
has a search and a browsing system, why is there nothing here"*, and *"the details page is still not
Nuvio, Cinematic does not match, the blur does not match, Normal should be Nuvio's too"*.

Both complaints had one cause each, and both were measurable.

## 1. The assistant knew nothing about films because Wikipedia was rejecting every request

The research pipeline asked four sources. Three answered. The fourth — the encyclopaedia, the only
one that carries a plot, a cast list and a release date — answered **HTTP 429** every single time,
for every question, on every device:

```
GET https://en.wikipedia.org/w/api.php?action=query&list=search&…&srsearch=Dune
User-Agent: Mozilla/5.0 (Linux; Android 14) … Chrome/124.0.0.0 Mobile Safari/537.36
→ 429  "We suspect this request is automated: if so, please respect our robot policy"
```

Wikimedia requires a client that names itself. The app sent a browser agent (it had been copied from
the old DuckDuckGo scraper), so the article was never fetched, and the model was handed a headline or
two and answered "no information". With the agent this build now sends, the same request returns the
article — 32,214 characters of it, opening with *"Dune: Part Three is a 2026 epic space opera film
directed by Denis Villeneuve … Timothée Chalamet leads an ensemble cast"*.

Two agents now, chosen per request: a browser agent for pages and RSS (search engines serve their
machine-readable surfaces to it and a challenge page to anything else), and an honest client agent
for JSON APIs (`MYTHOS/3.1 (Android; +github) okhttp/5`), which is what Wikimedia and IMDb ask for.

## 2. The question had to be turned into a query

Fixing the agent was not enough. Both IMDb and Wikipedia returned **nothing at all** for the way this
app's questions are actually written:

| Query | IMDb | Wikipedia |
|---|---|---|
| `Dune Part Three 2026 niye latest info ki? kobe release, cast ke ke, rating kemon?` | — | — |
| `Dune Part Three 2026` | *Dune: Part Three (2026) · Timothée Chalamet, Zendaya · tt31378509* | *Dune: Part Three* |

So research now **resolves the title first**: the question is tried as written, then as the first
five/four/three Latin-script words, then with the question words removed. The first candidate that
names a title wins, and the encyclopaedia, the news feed and the film database are then asked about
*that title*. A Bangla sentence wrapped around an English title can no longer poison the query.

Measured, with the same four questions the app gets:

| Question | Resolved | What came back |
|---|---|---|
| `Dune Part Three 2026 niye latest info ki?…` | *Dune: Part Three* (2026) | Wikipedia article + Slate and Seattle Times headlines |
| `Is Doomsday 2026 worth watching?` | *Avengers: Doomsday* (2026) | Deadline and Variety box-office headlines |
| `demon slayer infinity castle release date` | *Demon Slayer: Kimetsu No Yaiba Infinity Castle* (2025) | ScreenRant release-date piece |
| `ei bochorer best anime ki` | nothing to resolve | falls back to the open web, as before |

And end to end, with that block in the prompt, the same Gemini model that previously said *"still in
pre-production, no rating published"* now answers with the release date, the cast list, the review
split and the box office.

## 3. Research runs first; the provider's search is the fallback

The provider's own search tool used to run **instead of** the app's research. On a free-tier key that
tool is refused with a 429, so the turn went out with no research at all — which is the second half of
"it can't research". The order is now the other way round: the app reads its four sources for every
worth-asking question, and the provider's search is only used when every local source came back
empty. A refusal can no longer cost the turn its facts.

Also removed: the "same topic as last look" gate (a follow-up was silently research-free; the
ten-minute cache already prevents paying twice), and the whole DuckDuckGo HTML scraper — ~90 lines,
a redirect unwrapper, two regexes and a host blacklist that no longer had a caller, because that
endpoint has answered browsers with an anti-bot page for months.

## 4. Details page: Nuvio's compositing, not an approximation

> **Reverted in 3.2.0.** The user asked for the previous details page back ("detailed page agei thik
> chilo back daw"), so `DetailsScreen.kt` was restored to its 3.0.0 state and `featherArtwork()` was
> removed from the design system. Everything below is kept as the record of what was measured and
> why it did not stay — the geometry was Nuvio's, but the page was not the page the user wanted.

Nuvio's `DetailHero` does three things this page did not:

| Nuvio | This build |
|---|---|
| hero height `1.33 × screenWidth`, clamped 420–760 dp (tablet: `0.42 ×`, 300–420) | was `0.60 ×`, 236–340 dp — a banner, not a hero |
| artwork scaled **1.08** so a backdrop's edge is never on screen | not scaled |
| **Normal / Dominant Color:** a 320 dp gradient into the page colour, stops `0 / .04 / .14 / .34 / .62 / .84 / 1` | a generic scrim, no fade into the page |
| **Cinematic:** the artwork *feathers* into the blurred page — the picture's own alpha is faded out from 58 % of its height with a smoothstep, no gradient at all | a black scrim over a card with a hard bottom edge |

All four are now Nuvio's numbers, not impressions. The feather is a `CompositingStrategy.Offscreen`
layer with a 17-stop smoothstep `DstIn` mask, applied to the artwork and the hero trailer together,
and in Cinematic the hero has **no surface behind it** — the blurred page is what shows through where
the picture fades out, which is the whole effect.

## Verification

- CI green before tagging: unit tests debug + release, Android Lint, `assembleDebug`, web preview.
- New `ResearchQueryTest` (5 cases): a mixed Bangla/English question yields `Dune Part Three 2026`,
  an English question is tried as written, a pure-Bangla question resolves nothing and invents
  nothing, question words are stripped for the fallback query, and a one-word question has no
  fallback.
- Every claim above was reproduced against the live endpoints (Wikimedia, IMDb suggestion, Google
  News RSS, Bing RSS) and against the live Gemini endpoint with the real block.
