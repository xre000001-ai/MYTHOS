# Round-13 audit — research, Continue Watching artwork, Details background mode, real screenshots

Four reports this round, all reproduced from the code and fixed:

1. *"The AI cannot research, cannot give the latest news, cannot answer about most films."*
2. *"Do the Normal and Cinematic options on the Details page even work?"*
3. *"Continue Watching loses its artwork — it shows a raw id like tt6464664 instead of a poster."*
4. *"Remove the AI-created pictures from GitHub; here are real interface captures."*

## 1. The assistant could not research

**Root cause.** The research layer searched the web through `https://html.duckduckgo.com/html/?q=…`.
That endpoint no longer answers software clients with results: it returns **HTTP 202 and an
anti-bot page with zero results** (verified against the live endpoint while fixing this). The parser
found nothing, the fallback was Wikipedia, and Wikipedia has no news — so any question about
something current was answered from the model's memory alone, with nothing in the prompt saying when
"today" even is.

**Fix.**

| Before | After |
|---|---|
| One HTML search engine, now blocked | **Bing RSS** (`?format=rss`) and **Google News RSS**, fetched in parallel — machine-readable, no key, no bot wall. Headlines and descriptions are used directly, and the top two real pages are still opened in parallel for fuller text. |
| DuckDuckGo HTML | kept, but only as a last fallback before Wikipedia |
| 4 s budget for the whole job | 9 s, with 4 s connect / 7 s read — a mobile network no longer spends the entire budget on the search |
| Questions had to be ≥ 12 characters and ≥ 3 words | ≥ 8 characters, ≥ 2 words, and greetings are still skipped |
| No date in the prompt | `Today is <weekday, date>` on **every** turn, plus a rule: for news, releases, cast, ratings, prices — the live-research block outranks memory, and say when something may be out of date |
| Nothing said about films | the prompt now states that titles from every catalogue are fair game (year, cast, plot, franchise) and that obscurity is not a reason to refuse |
| Research block had no timestamp | the block states when it was fetched |

Tests: `app/src/test/.../WebResearchRssTest.kt` — search-engine RSS, news RSS whose description is
only a redirect link, a challenge page that must parse to nothing, dedupe/cap, and the "is this worth
a search" gate.

## 2. Continue Watching lost its posters

**Root cause.** `watch_progress` stores an id and a progress number — no title, no artwork. The rail
rebuilt its cards from the in-memory metadata cache and the library, and on a cold start neither has
an entry for something that was played straight from Streams. When the lookup failed the card drew
`rec.mediaId` as its label, which is where `tt6464664` came from.

**Fix.**

- The Home view model now **hydrates** unresolved Continue Watching rows through the addon metadata
  endpoint (two at a time, eight rows a pass, remembered so it cannot loop, retried on the next
  progress emission if the addons were not loaded yet).
- The resolved artwork is published as state, so the cards fill in without a refresh.
- The raw id is gone from the UI: an unresolved card draws its artwork slot with no label at all,
  and the Library history list says "Unknown title" instead of an id.

## 3. Details Background Mode did nothing visible

**Root cause.** Cinematic and Normal differed only by an ambient colour wash, and that wash was also
gated on Home's separate *Dynamic Hero Background Tint* switch. With that switch off — the default —
the two modes were pixel-identical, so the toggle looked dead.

**Fix.** The Details mode now decides on its own: Cinematic always extracts the film's colour and
paints the atmospheric wash, Normal never does. `HeroAtmosphericScrim` takes an explicit
`forceDynamic`, so Home keeps its own behaviour.

## 4. Pictures

- `docs/screenshots/` now holds **device captures only**: Home (two), Details, Streams and MYTHOS AI.
- The three AI-rendered screenshots (`smart_streams.jpg`, `player_dsp.jpg`, `livetv_epg.jpg`) are
  deleted. Two of them have no capture to stand in for them yet, so nothing was substituted — an
  empty slot is better than a picture of a screen that does not exist.
- `docs/README.md` states the rule: screenshots are captures of the running app, never renders.

## Not changed, on purpose

- The user's API key shared in the report is **not** in the repository. Keys belong in the app's own
  provider settings, which already stores them; nothing about this build hard-codes one.
- `preview-web/public/assets/` still holds the web demo's fictional posters. They are clearly
  invented titles for a browser mock-up and are not presented as app screenshots — say the word and
  they go too.
