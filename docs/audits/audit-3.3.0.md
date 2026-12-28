# Round 19 — the assistant's eyes · 3.3.0 (`versionCode 297`)

The report was two sentences: *"Ami Google search er kotha boltasi, and advanced tool ja tumi o use
koro"* and *"web search mane tomar motoh bibinno website visit korteh parbe"*.

Fair. Round 18 gave the model tools, but the tools were thin: `web_search` ran the whole research
pass and handed back its digest, and `open_url` returned 4,000 stripped characters with no way to go
further. That is a lookup, not browsing. This round makes them what was asked for: a real search box,
a real page reader, and the ability to walk from one page to the next.

---

## 1. What the search covers, and what it honestly cannot

Measured first, because the answer decides the design:

| Endpoint | Result |
|---|---|
| `google.com/search` (browser UA, with and without `gbv=1`) | **200, 93 KB, zero result links** — the JavaScript shell (`enablejs`), no results in the HTML |
| Google News RSS search | 200, real headlines with dates and links |
| Bing web HTML | 200, but the markup moved: 5 `b_algo` blocks, one parseable result |
| **Bing RSS** (`&format=rss`) | 200, **10 clean results** with titles, URLs and descriptions |
| DuckDuckGo lite/html | 202 anti-bot, no results |
| Mojeek / Ecosia | 403 · Brave 429 · Startpage: Anubis challenge · Yahoo 500 |
| SearXNG × 10 public instances | no JSON API anywhere; 429 or a bot wall on every one |

So Google's *web* page is not available to a script at all, and the only sanctioned route is the
Custom Search API — which needs a key and a Search-engine id (`cx`) belonging to the user. That is now
supported (`Settings → AI & API keys → Google Search`, stored in the extended preferences as
`aiGoogleSearchKey` / `aiGoogleSearchCx`), and when it is set those results come back labelled
`google` and first. Without it the assistant searches **Google's own news index, Bing's web index,
Wikipedia and IMDb** — three of those four are real web results, and one of them is Google.

`web_search` returns up to 12 hits, deduplicated by URL, each saying which engine answered
(`google` · `web` · `google_news` · `wikipedia` · `imdb`) because a headline and an encyclopaedia entry
are different kinds of evidence. It accepts `site:` for narrowing, and takes a real query: the model is
told to search the way a search box wants, not the way a sentence reads.

## 2. The reader: prose, links, and somewhere to go next

`open_url` is now a page reader:

- **Article extraction, not tag stripping.** The old reader turned a Wikipedia article into 83,000
  characters of menu; the article itself was a seventh of that. The new one cuts the chrome, prefers
  `<article>`, and harvests paragraphs and headings — with stripper artefacts fixed (`Villeneuve , from`
  → `Villeneuve, from`), Wikipedia's `[12]` footnotes dropped, and a fallback to the whole-page strip
  when a page has no paragraphs at all.
- **The links that lead onward.** Up to 24 absolute URLs with their anchor text, so the model can walk
  from a search result to an article to the interview it quotes. Anchors under eight characters and
  `javascript:` links are dropped: they are decoration, not navigation.
- **Chunks with a continuation.** 6,000 characters at a time plus `next_offset`; a 20,000-character
  feature is read in three calls instead of being silently cut in half.
- **Entities, including the numeric ones.** `&#8217;` and `&#x2014;` are everywhere; a reader that
  knows only `&amp;` hands the model `director&#8217;s cut` to quote.
- **The right charset.** Decoded from the response's own `Content-Type`; `readUtf8` on a Latin-1 or
  Bangla page was producing mojibake the model would then quote.
- **An honest note** when a page is a JS shell or a bot wall ("little prose — it is a list or an
  index" / "answered with a bot check").

`read_pages` opens up to three URLs in parallel: comparing three reviews costs one round, not three.

## 3. The loop behind it

- Tool rounds per turn: 3 → **5**. Browsing is iterative by nature — search, open, follow a link,
  open again.
- Tool calls **run in parallel** (`coroutineScope` + `awaitAll`, order preserved so the transcript
  still matches what the model asked for). Three page reads are one round trip.
- The budget still ends in an answer: on the last round the tools are withdrawn and the model is told
  to write what it has.
- The system prompt now describes the browsing loop and — a real behaviour fix — tells the model to
  answer from the research block **instead of searching again** when the block already holds the
  facts, so the extra capability does not turn into a slower duplicate of round 17.

## 4. Revised on the way through

- `WebResearch.look()` (the pre-research pass) now uses the same article extraction as the tool, so
  the prompt gets prose instead of chrome — a smaller prompt and a better one.
- The research pass is unchanged in behaviour otherwise: it remains the safety net that made round 17
  answer film questions, and it is cached for ten minutes per query.
- `Hit` carries the feed's `pubDate`, so a search result can be dated.
- Everything from round 18 kept: the details page as it was before round 17, Gemini's
  `thoughtSignature` replay, the tool-only-round fix, Anthropic deliberately without app tools.

## Verification

- `WebBrowseTest` (9 cases), new and offline: chrome/script/footer are cut and prose survives;
  stripper artefacts and `[12]` footnotes are cleaned; short paragraphs are dropped; links are made
  absolute, deduplicated, and `javascript:`/text-less anchors dropped; a JS-built index still yields
  its links; Custom Search JSON parses to openable hits and an error body parses to nothing; Wikipedia
  snippets lose their HTML; numeric and named entities are decoded; RSS items keep their date and
  lose their markup.
- `AppToolsTest` (11 cases) and `ResearchQueryTest` (5 cases) unchanged and green.
- The extraction was prototyped against live pages before any Kotlin was written: Wikipedia
  (`Dune: Part Three`), Rotten Tomatoes, MovieWeb, BBC News, Prothom Alo and Variety — prose came back
  clean, index pages came back as links, and IMDb/TMDB/Reddit answered 202/403 and are reported as
  unreadable rather than quoted.
- Search endpoints were measured live, as tabulated above; nothing in this round is claimed to work
  that was not fetched from the network first.
- CI green before tagging (unit tests debug + release, lint, `assembleDebug`).

## Known limits, stated rather than hidden

- **Google web results need the user's own key.** No key, no Google web; that is Google's rule, not a
  setting. Google News (Google's index) always runs.
- IMDb, TMDB and Reddit refuse scripted readers; IMDb facts still arrive through its suggestion API,
  and the reader reports the refusal instead of inventing content.
- A page built entirely by JavaScript returns its links and a note, not its prose — measured on
  Prothom Alo's front page, which is built client-side and yields zero paragraphs. Rendering such a
  page would mean shipping a browser engine; the links and the note are the honest alternative.
