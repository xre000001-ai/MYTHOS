package app.mythos.ai.data

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Live web context for the assistant.
 *
 * The chat completion calls this app makes have no tools and no browsing — every provider is asked
 * only to write text — so a question about something that happened last week used to be answered
 * from the model's training data alone, with no way to check. This fetches, on the device, what the
 * open web says right now and hands it to the model as context. Because it runs here rather than
 * inside a provider, it works the same on Groq, Gemini, Z.ai, Cerebras, Mistral, OpenRouter and any
 * custom OpenAI-compatible server.
 *
 * It is deliberately small: one search, three pages, a couple of thousand characters each, all with
 * short timeouts. The point is grounding, not crawling — and a slow search must never hold the
 * answer hostage, which is why everything is best-effort and returns null on any trouble.
 */
object WebResearch {

    /** How many pages to open. Three fills the context without drowning the model. */
    private const val MAX_PAGES = 3

    /** How many headlines/snippets are kept. Short by design — they are context, not an article. */
    private const val MAX_SNIPPETS = 10

    /** Characters kept per page, roughly 350 words. */
    private const val MAX_CHARS = 2200

    /** Bytes read off a page. Enough for any article, too little for an accidental download. */
    private const val MAX_BYTES = 700_000L

    /**
     * Every fetch is on a short leash. Research stands between the question and the first token, so
     * a slow host must cost a fraction of a second, not the turn: a search engine that takes four
     * seconds to say nothing is worse than no search at all.
     */
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(9, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /**
     * The whole job — search, then a couple of pages — gets this long and no longer. Four seconds
     * was too tight for a phone on mobile data: the search alone could spend the lot and the answer
     * went out with no context at all, which read as "the assistant cannot research anything".
     */
    private const val DEADLINE_MS = 11_000L

    /**
     * A search the *model* asked for gets a little longer. Research stands between the question and
     * the first token, so it is cut short; a tool call is already inside the turn, and answering it
     * with nothing after eleven seconds is worse than a second late.
     */
    private const val TOOL_DEADLINE_MS = 15_000L

    /**
     * Research is a cost, not a free extra: three pages of text sit in the system prompt and are
     * paid for again on every turn that carries them. The answer to "what is the latest iPhone"
     * does not change inside one conversation, so a bundle that was fetched a minute ago is handed
     * back instead of fetched and paid for a second time. Ten minutes keeps it current; eight
     * entries is more than one conversation ever needs.
     */
    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private const val CACHE_SIZE = 8

    private val cache = object : LinkedHashMap<String, Pair<Long, Bundle>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, Bundle>>) =
            size > CACHE_SIZE
    }

    private fun cached(query: String): Bundle? = synchronized(cache) {
        val hit = cache[query.lowercase().trim()] ?: return null
        if (System.currentTimeMillis() - hit.first > CACHE_TTL_MS) {
            cache.remove(query.lowercase().trim())
            null
        } else {
            hit.second
        }
    }

    private fun remember(query: String, bundle: Bundle) {
        synchronized(cache) { cache[query.lowercase().trim()] = System.currentTimeMillis() to bundle }
    }

    /**
     * A plain browser user agent, for pages and RSS feeds.
     *
     * Search engines and news feeds hand their machine-readable surfaces to something that looks
     * like a browser and a challenge page to anything else.
     */
    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/124.0.0.0 Mobile Safari/537.36"

    /**
     * Wikimedia and IMDb want the opposite: an honest client that names itself.
     *
     * This is the bug that made the assistant look like it had never heard of a film. The app sent
     * the browser agent above to Wikipedia's API, and Wikimedia answers that agent with **HTTP 429
     * — "we suspect this request is automated"** — so every encyclopaedia lookup quietly returned
     * nothing, on every question, for every user. With this agent the same request returns the
     * article.
     */
    private const val API_UA =
        "MYTHOS/3.1 (Android; +https://github.com/xre000001-ai/MYTHOS) okhttp/5"

    /** One page that was opened, trimmed to the part worth reading. */
    data class Source(val title: String, val url: String, val text: String)

    data class Bundle(
        val query: String,
        val sources: List<Source>,
        val fetchedAtMs: Long = System.currentTimeMillis(),
    ) {
        /**
         * The context block that goes into the system prompt. Sources are numbered and their URLs
         * spelled out, so the model can cite them and the reader can check them.
         */
        fun asPromptBlock(): String {
            if (sources.isEmpty()) return ""
            return buildString {
                append("\n\n---\n")
                append("Live web research, fetched ")
                append(java.text.SimpleDateFormat("d MMM yyyy, HH:mm", java.util.Locale.US).format(java.util.Date(fetchedAtMs)))
                append(", for this question. ")
                append("Use it as the current facts; prefer it to your training data where they disagree, ")
                append("and cite the pages by their URLs.\n")
                sources.forEachIndexed { index, source ->
                    append("\n[${index + 1}] ${source.title}\n")
                    append("${source.url}\n")
                    append(source.text.trim()).append('\n')
                }
            }
        }
    }

    /**
     * Whether a question is worth researching. A greeting, a coding question or a two-word command
     * is answered faster and better without a search, and every search spends the reader's time.
     */
    fun worth(query: String): Boolean {
        val text = query.trim()
        if (text.length < 8) return false
        if (text.startsWith("/")) return false
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size < 2) return false
        val lower = text.lowercase()
        if (SMALL_TALK.any { lower.trim(' ', '?', '!', '.') == it }) return false
        // "hello there", "hey MYTHOS, how are you": a greeting with a word or two after it is still
        // a greeting. Anything that asks about the world — a news word, a question mark — is not.
        if (GREETING_OPENERS.any { lower.startsWith(it) } &&
            NEWS_WORDS.none { lower.contains(it) } &&
            !lower.contains('?')
        ) {
            return false
        }
        return true
    }

    private val GREETING_OPENERS = listOf(
        "hi", "hey", "hello", "yo", "thanks", "thank you", "ok", "okay",
        "good morning", "good afternoon", "good evening", "good night",
        "how are you", "who are you", "what can you do",
    )

    private val SMALL_TALK = setOf(
        "hi", "hey", "hello", "yo", "thanks", "thank you", "ok", "okay", "cool", "nice",
        "good morning", "good night", "how are you", "who are you", "what can you do",
    )

    /**
     * Search, then open the top results. Returns null when nothing usable came back.
     *
     * Two sources, in order, because a search engine that answers a browser will happily decide a
     * phone is a robot: the open web first, and when that comes back empty — blocked, offline, a
     * challenge page — the encyclopaedia, which has an API made for exactly this and no key to ask
     * for. A question the web cannot answer at all returns null and the model answers unaided,
     * which is how it behaved before any of this existed.
     */
    suspend fun look(query: String): Bundle? {
        // A fresh copy settles it: no search, no fetch, no wait, and no second copy of the same
        // three pages going into the prompt.
        cached(query)?.let { return it }
        return research(query)?.also { remember(query, it) }
    }

    /**
     * The whole job: work out what the question is about, then read up on it.
     *
     * The order matters and it took a real failure to see it. A question written the way people
     * actually write one — "Dune Part Three 2026 niye latest info ki? kobe release" — is answered by
     * **neither** IMDb nor Wikipedia: both returned nothing at all for that sentence, which is
     * exactly why the assistant looked like it had never heard of a film. IMDb's suggestion endpoint
     * does answer "Dune Part Three". So the question is first resolved to a title, and the
     * encyclopaedia, the news feed and the film database are then asked about the *title*.
     */
    private suspend fun research(query: String): Bundle? = withTimeoutOrNull(DEADLINE_MS) {
        val subject = runCatching { resolveSubject(query) }.getOrNull()
        val primary = subject?.let { "${it.title} ${it.year}".trim() } ?: refinedQuery(query) ?: query
        val first = gather(query, primary)
        val resolved = if (first.size >= MIN_SOURCES) {
            first
        } else {
            // Nothing (or almost nothing) the first time round: ask the sources the cleaner
            // question as well, and keep both.
            val refined = refinedQuery(query)
            if (refined == null || refined.equals(primary, ignoreCase = true)) {
                emptyList()
            } else {
                gather(refined, primary)
            }
        }
        val merged = (first + resolved).distinctBy { it.url }.take(MAX_SNIPPETS)
        if (merged.isEmpty()) null else Bundle(query, merged)
    }

    /** What the web says the question is about: a film, a series, an anime, with its year. */
    private class Subject(val title: String, val year: String)

    /**
     * Tries the question as a series of shorter, cleaner queries until one of them names a title.
     *
     * This is the difference between "I know nothing about that film" and an answer: every candidate
     * is a query a search engine can actually match, shortest last.
     */
    private fun resolveSubject(query: String): Subject? {
        for (candidate in candidateQueries(query)) {
            val entry = imdbEntries(candidate).firstOrNull() ?: continue
            return Subject(entry.title, entry.year)
        }
        return null
    }

    /**
     * The same question, written the way a search box wants it.
     *
     * Anything that is not Latin script is dropped first — a Bangla sentence wrapped around an
     * English title otherwise poisons the query — then the question words are dropped, then the
     * whole thing is tried as short prefixes, because a title is usually the first few words.
     */
    internal fun candidateQueries(query: String): List<String> {
        val out = LinkedHashSet<String>()
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) out += trimmed
        val latin = latinWords(query)
        if (latin.isNotEmpty()) {
            for (size in listOf(5, 4, 3)) {
                if (latin.size >= size) out += latin.take(size).joinToString(" ")
            }
            val withoutFiller = latin.filterNot { it.lowercase() in FILLER }
            if (withoutFiller.size >= 2 && withoutFiller.size != latin.size) {
                out += withoutFiller.joinToString(" ")
            }
            out += latin.joinToString(" ")
        }
        return out.take(6).toList()
    }

    /** The Latin-script words of a question, in order: "Dune Part Three 2026 …". */
    private fun latinWords(query: String): List<String> =
        query.split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { token -> token.isNotEmpty() && token.all { it.code < 128 } }

    /**
     * Everything the app can read, asked at once.
     *
     * Four sources, because they fail differently: IMDb knows what a title is, Wikipedia knows what
     * it is about, Google News knows what happened this week, and Bing's RSS surface knows the rest
     * of the open web. Whichever of them answers, the model gets facts it cannot remember.
     */
    private suspend fun gather(query: String, primary: String): List<Source> = coroutineScope {
        val factsChannel = async(Dispatchers.IO) { runCatching { imdbFacts(primary) }.getOrDefault(emptyList()) }
        // Always, not as a last resort: the encyclopaedia is the only source here that carries a
        // plot, a cast list and a release date for a film nobody has written a headline about yet.
        val wikiChannel = async(Dispatchers.IO) { runCatching { wikipedia(primary) }.getOrDefault(emptyList()) }
        val newsChannel = async(Dispatchers.IO) { runCatching { googleNewsRss(primary) }.getOrDefault(emptyList()) }
        val openChannel = async(Dispatchers.IO) { runCatching { bingRss(query) }.getOrDefault(emptyList()) }

        val fromFacts = factsChannel.await()
        val fromWiki = wikiChannel.await()
        val fromNews = newsChannel.await()
        val openHits = openChannel.await()

        // The snippets alone are often enough (a headline and two sentences is what a question
        // about "the latest" actually needs), but the top two pages are opened in parallel for
        // the ones that answer better with prose.
        val deepened = coroutineScope {
            openHits.take(2)
                .map { hit -> async(Dispatchers.IO) { runCatching { read(hit) }.getOrNull() } }
                .awaitAll()
        }
        val deepByUrl = deepened.filterNotNull().associateBy { it.url }

        buildList {
            // Facts first, in the order a film answer needs them: what it is, what it is about,
            // what happened this week, and then the open web.
            addAll(fromFacts)
            addAll(fromWiki)
            // A news feed asked about a title answers with headlines about that title; asked about
            // the original sentence it answers with almost nothing.
            fromNews.take(3).forEach { hit ->
                add(Source(hit.title, hit.url, hit.snippet.ifBlank { hit.title }.take(MAX_CHARS).trim()))
            }
            openHits.take(MAX_PAGES).forEach { hit ->
                val deep = deepByUrl[hit.url]
                if (deep != null) {
                    add(deep)
                } else if (hit.snippet.isNotBlank()) {
                    add(Source(hit.title, hit.url, hit.snippet.take(MAX_CHARS).trim()))
                }
            }
        }.distinctBy { it.url }.take(MAX_SNIPPETS)
    }

    /** Two sources is the point where an answer stops being a guess. */
    private const val MIN_SOURCES = 2

    private val FILLER = setOf(
        "what", "whats", "what's", "who", "whos", "who's", "when", "where", "why", "how", "is", "are",
        "was", "were", "be", "the", "a", "an", "of", "for", "about", "tell", "me", "please", "do",
        "does", "did", "can", "could", "would", "should", "i", "you", "your", "my", "to", "in", "on",
        "at", "and", "or", "any", "some", "there", "it", "its", "ki", "kii", "kobe", "kivabe", "kemon",
        "ache", "achhe", "nai", "nei", "bolo", "bolun", "janabo", "info", "information", "details",
        "detail", "know", "latest", "update", "updates", "news", "er", "ta", "te", "o", "ar",
    )

    /**
     * The question, with the question words taken out.
     *
     * A search engine is not a conversational partner: "tell me everything you know about Dune Part
     * Three please" is a bad query and "Dune Part Three" is a good one. The result is only used for
     * the second pass, so a bad rewrite costs nothing but a second of research.
     */
    internal fun refinedQuery(query: String): String? {
        val words = query.replace(Regex("""[?!.,"'“”‘’]"""), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        val kept = words.filterNot { it.lowercase() in FILLER }
        // A two-word question has nothing to strip; a long one is already specific.
        if (kept.size < 2) return null
        return kept.take(8).joinToString(" ")
    }

    /** One IMDb suggestion hit: what the title is, when it came out, what kind of thing it is. */
    internal class ImdbEntry(val title: String, val year: String, val kind: String, val stars: String, val id: String)

    /** IMDb's suggestion endpoint, parsed. Keyless, no bot wall, and it takes a whole sentence. */
    internal fun imdbEntries(query: String): List<ImdbEntry> {
        val trimmed = query.trim().take(96)
        if (trimmed.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val json = fetch("https://v3.sg.media-imdb.com/suggestion/x/$encoded.json?includeVideos=0", api = true)
            ?: return emptyList()
        val entries = runCatching {
            org.json.JSONObject(json).optJSONArray("d") ?: return emptyList<ImdbEntry>()
        }.getOrNull() ?: return emptyList()
        val out = ArrayList<ImdbEntry>()
        for (i in 0 until entries.length()) {
            val entry = entries.optJSONObject(i) ?: continue
            val title = entry.optString("l").trim()
            val id = entry.optString("id").trim()
            if (title.isBlank() || !id.startsWith("tt")) continue
            val kind = entry.optString("q").trim()
            // Pictures only: a "video" or a "name" is not what was asked about.
            if (kind !in setOf("feature", "tvSeries", "tvMiniSeries", "tvMovie", "short")) continue
            val year = entry.opt("y")?.toString()?.takeIf { it.length == 4 } ?: ""
            out += ImdbEntry(title, year, kind, entry.optString("s").trim(), id)
        }
        return out
    }

    /**
     * IMDb's public suggestion endpoint — no key, no bot wall, and it takes a whole sentence.
     *
     * `Is Dune Part Three 2026 worth watching` comes back as `Dune: Part Three · 2026 · feature ·
     * Timothée Chalamet, Zendaya`, which is the part of a film answer a language model is most
     * likely to get wrong from memory. A question that names no title returns nothing at all.
     */
    private fun imdbFacts(query: String): List<Source> = imdbEntries(query).take(2).map { entry ->
        val year = entry.year.ifEmpty { "year unknown" }
        val text = buildString {
            append(entry.title).append(" (").append(year).append(") · ")
            append(entry.kind.replace("tv", "TV "))
            if (entry.stars.isNotBlank()) append(" · stars: ").append(entry.stars)
            append(" · IMDb ").append(entry.id)
        }
        Source("${entry.title} ($year)", "https://www.imdb.com/title/${entry.id}/", text)
    }

    /** Questions that want a headline rather than an encyclopaedia entry. */
    private val NEWS_WORDS = listOf(
        "latest", "news", "today", "tonight", "yesterday", "this week", "this month", "right now",
        "current", "currently", "release date", "released", "coming out", "box office", "update",
        "announced", "trailer", "review", "score", "rating", "when is", "when will", "how much",
        "election", "price", "stock", "weather", "won", "winner", "died", "arrested", "match",
    )

    /**
     * Bing's RSS surface. Every `<item>` carries a real URL, a title and a description, which is
     * exactly a source with nobody to strip and no bot wall to get past.
     */
    private fun bingRss(query: String): List<Hit> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val xml = fetch("https://www.bing.com/search?q=$encoded&format=rss&count=10") ?: return emptyList()
        return rssHits(xml)
    }

    /**
     * Google News' RSS search. The links are Google's own redirect URLs, so they are used for
     * citation only — the description is what goes into the prompt.
     */
    private fun googleNewsRss(query: String): List<Hit> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val xml = fetch("https://news.google.com/rss/search?q=$encoded&hl=en-US&gl=US&ceid=US:en")
            ?: return emptyList()
        return rssHits(xml)
    }

    internal fun rssHits(xml: String): List<Hit> {
        if (!xml.contains("<item")) return emptyList()
        return ITEM.findAll(xml).mapNotNull { match ->
            val block = match.value
            val title = strip(xmlTag(block, "title")).trim()
            val link = xmlTag(block, "link").trim().ifBlank { CDATA_LINK.find(block)?.groupValues?.get(1).orEmpty() }
            val description = strip(xmlTag(block, "description")).replace(Regex("\\s+"), " ").trim()
            val date = xmlTag(block, "pubDate").trim()
            if (title.isBlank() || link.isBlank()) return@mapNotNull null
            // "x", "Read more", a bare link: too short to be context, so the headline carries it.
            Hit(title, link, if (description.length >= 25) description else "", date)
        }.distinctBy { it.title.lowercase() }.take(8).toList()
    }

    private fun xmlTag(block: String, tag: String): String =
        Regex("<$tag[^>]*>(.*?)</$tag>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(block)?.groupValues?.get(1).orEmpty()
            .replace("<![CDATA[", "")
            .replace("]]>", "")

    internal data class Hit(
        val title: String,
        val url: String,
        val snippet: String = "",
        /** The feed's own `pubDate`, kept as the feed wrote it. Empty when there was none. */
        val date: String = "",
    )

    // ── the encyclopaedia ────────────────────────────────────────────────────────────────────

    /**
     * Wikipedia's own search and plain-text extracts: no key, no bot wall, and an article that is
     * a paragraph of prose rather than a page of markup to be stripped.
     */
    private fun wikipedia(query: String): List<Source> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val searchJson = fetch(
            "https://en.wikipedia.org/w/api.php?action=query&list=search&srlimit=3" +
                "&format=json&formatversion=2&srsearch=$encoded",
            api = true,
        ) ?: return emptyList()
        val titles = runCatching {
            val hits = org.json.JSONObject(searchJson)
                .getJSONObject("query").getJSONArray("search")
            (0 until hits.length()).mapNotNull { index ->
                hits.optJSONObject(index)?.optString("title")?.takeIf { it.isNotBlank() }
            }
        }.getOrDefault(emptyList<String>())
        if (titles.isEmpty()) return emptyList()

        return titles.take(2).mapNotNull { title ->
            val page = URLEncoder.encode(title.replace(' ', '_'), "UTF-8")
            val url = "https://en.wikipedia.org/wiki/$page"
            val json = fetch(
                "https://en.wikipedia.org/w/api.php?action=query&prop=extracts&explaintext=1" +
                    "&redirects=1&format=json&formatversion=2&titles=$page",
                api = true,
            ) ?: return@mapNotNull null
            val text = runCatching {
                org.json.JSONObject(json).getJSONObject("query").getJSONArray("pages")
                    .optJSONObject(0)?.optString("extract").orEmpty()
            }.getOrDefault("")
            val body = text.replace(Regex("\n{3,}"), "\n\n").trim()
            if (body.length < 200) null else Source(title, url, body.take(MAX_CHARS).trim())
        }
    }

    // ── the assistant's search tool ───────────────────────────────────────────────────────────

    /** One search result, and which engine answered. */
    data class WebHit(
        val title: String,
        val url: String,
        val snippet: String,
        val engine: String,
        val date: String = "",
    )

    /**
     * One search, every engine that can answer it, in parallel.
     *
     * The model asked for a search box, so it gets a search box: open-web results with real URLs it
     * can then open, the week's headlines with dates, and — when the query names a film — the IMDb
     * record for it. Each hit says which engine produced it, because a headline from Google News and
     * an encyclopaedia entry are different kinds of evidence and the model should weigh them
     * differently.
     *
     * Google's own web results are not scraped here. Its search page is served to scripts as a
     * JavaScript shell with no results in it (measured: 93 KB, zero result links), so the only honest
     * way to get them is the Custom Search API, which needs a key of the user's own. When one is
     * configured it is asked first, and its results are labelled `google`.
     */
    suspend fun search(
        query: String,
        googleKey: String = "",
        googleCx: String = "",
        site: String = "",
        limit: Int = 12,
    ): List<WebHit> = withTimeoutOrNull(TOOL_DEADLINE_MS) {
        val asked = buildString {
            append(query.trim())
            if (site.isNotBlank()) append(" site:").append(site.trim().removePrefix("site:"))
        }.trim()
        if (asked.isBlank()) return@withTimeoutOrNull emptyList()

        coroutineScope {
            val google: Deferred<List<Hit>> = async(Dispatchers.IO) {
                if (googleKey.isBlank() || googleCx.isBlank()) {
                    emptyList()
                } else {
                    runCatching { googleCse(asked, googleKey, googleCx) }.getOrDefault(emptyList())
                }
            }
            val open: Deferred<List<Hit>> = async(Dispatchers.IO) { runCatching { bingRss(asked) }.getOrDefault(emptyList()) }
            val news: Deferred<List<Hit>> = async(Dispatchers.IO) { runCatching { googleNewsRss(asked) }.getOrDefault(emptyList()) }
            val wiki: Deferred<List<Hit>> = async(Dispatchers.IO) { runCatching { wikipediaHits(asked) }.getOrDefault(emptyList()) }
            val film: Deferred<List<Source>> = async(Dispatchers.IO) { runCatching { imdbFacts(asked) }.getOrDefault(emptyList()) }

            val fromGoogle = google.await()
            val fromOpen = open.await()
            val fromNews = news.await()
            val fromWiki = wiki.await()
            val fromFilm = film.await()

            // Google first when the user brought a key, then the open web, then headlines, then the
            // encyclopaedia and the film record. Interleaving would bury a Wikipedia entry under
            // four copies of the same story, which is what a news-led ordering does.
            val ordered = buildList {
                fromGoogle.forEach { add(WebHit(it.title, it.url, it.snippet, "google", it.date)) }
                fromOpen.forEach { add(WebHit(it.title, it.url, it.snippet, "web", it.date)) }
                fromNews.forEach { add(WebHit(it.title, it.url, it.snippet, "google_news", it.date)) }
                fromWiki.forEach { add(WebHit(it.title, it.url, it.snippet, "wikipedia")) }
                fromFilm.forEach { add(WebHit(it.title, it.url, it.text, "imdb")) }
            }
            ordered.distinctBy { it.url.trimEnd('/') }.take(limit)
        }
    } ?: emptyList()

    /** Google's Custom Search JSON API — the sanctioned way to ask Google itself. */
    private fun googleCse(query: String, key: String, cx: String): List<Hit> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val json = fetch(
            "https://www.googleapis.com/customsearch/v1?key=${URLEncoder.encode(key, "UTF-8")}" +
                "&cx=${URLEncoder.encode(cx, "UTF-8")}&num=10&q=$encoded",
            api = true,
        ) ?: return emptyList()
        return parseGoogleCse(json)
    }

    /** The Custom Search response, parsed. Separated from the call so it can be tested offline. */
    internal fun parseGoogleCse(json: String): List<Hit> {
        return runCatching {
            val items = org.json.JSONObject(json).optJSONArray("items") ?: return emptyList()
            (0 until items.length()).mapNotNull { index ->
                val item = items.optJSONObject(index) ?: return@mapNotNull null
                val title = item.optString("title").trim()
                val link = item.optString("link").trim()
                if (title.isBlank() || !link.startsWith("http")) return@mapNotNull null
                Hit(title, link, item.optString("snippet").replace(Regex("\\s+"), " ").trim())
            }
        }.getOrDefault(emptyList())
    }

    /** Wikipedia's search API: titles and the matched sentence, which is a snippet with a source. */
    private fun wikipediaHits(query: String): List<Hit> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val json = fetch(
            "https://en.wikipedia.org/w/api.php?action=query&list=search&srlimit=4" +
                "&format=json&formatversion=2&srsearch=$encoded",
            api = true,
        ) ?: return emptyList()
        return parseWikipediaHits(json)
    }

    /** Wikipedia's search response, parsed. Its snippets arrive as HTML fragments to be stripped. */
    internal fun parseWikipediaHits(json: String): List<Hit> {
        return runCatching {
            val hits = org.json.JSONObject(json).getJSONObject("query").getJSONArray("search")
            (0 until hits.length()).mapNotNull { index ->
                val item = hits.optJSONObject(index) ?: return@mapNotNull null
                val title = item.optString("title").trim()
                if (title.isBlank()) return@mapNotNull null
                // ':' is legal in a path segment, and a percent-encoded colon in every citation the
                // model writes is noise; the rest still has to be escaped.
                val page = URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("%3A", ":")
                Hit(
                    title = "$title — Wikipedia",
                    url = "https://en.wikipedia.org/wiki/$page",
                    snippet = strip(item.optString("snippet")).replace(Regex("\\s+"), " ").trim(),
                )
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Reads one page, for the assistant's own `open_url` tool.
     *
     * The model picks the URL — usually one the research block already cited — and gets the text
     * back as context. It is the same reader the research pass uses, so nothing new can go wrong
     * here, and a page that will not load simply answers null.
     */
    suspend fun openPage(url: String): Source? = withContext(Dispatchers.IO) {
        val clean = url.trim()
        if (!clean.startsWith("http")) return@withContext null
        runCatching { read(Hit(clean, clean)) }.getOrNull()
    }

    /** One link found on a page: the anchor text, and where it goes. */
    data class PageLink(val text: String, val url: String)

    /**
     * One page, read the way a reader reads it: the prose, the links that lead on, and where to
     * carry on from when the article is longer than one chunk.
     */
    data class Page(
        val url: String,
        val title: String,
        val text: String,
        val links: List<PageLink>,
        val totalChars: Int,
        val nextOffset: Int,
        val note: String = "",
    )

    /**
     * Opens one page for the assistant.
     *
     * The model picks the URL — from a search result, from a citation, or from a link on a page it
     * already read — and gets back what a reader would see: a title, the article's prose with the
     * navigation stripped out, and the links that leave the page, which is how it browses onward.
     * A long article is handed over in chunks: `nextOffset` continues where this one stopped, so a
     * 20,000-character feature is not silently cut in half.
     */
    suspend fun browse(url: String, offset: Int = 0, chars: Int = PAGE_CHARS): Page? =
        withContext(Dispatchers.IO) {
            val clean = url.trim()
            if (!clean.startsWith("http")) return@withContext null
            val html = fetch(clean) ?: return@withContext null
            val title = pageTitle(html)
            val links = extractLinks(html, clean)
            if (looksLikeChallenge(html)) {
                return@withContext Page(
                    url = clean,
                    title = title,
                    text = "",
                    links = emptyList(),
                    totalChars = 0,
                    nextOffset = 0,
                    note = "That host answered with a bot check instead of the page. Try a different source.",
                )
            }
            val body = extractArticle(html)
            // A chunk smaller than this is not a read, and dividing by it would be a crash.
            val span = chars.coerceAtLeast(1_000)
            val from = offset.coerceIn(0, body.length)
            val chunk = body.substring(from, (from + span).coerceAtMost(body.length))
            val next = from + chunk.length
            val note = when {
                body.length < 400 && links.size >= 6 ->
                    "Little prose on this page — it is a list or an index. The links are the content."
                body.length < 400 ->
                    "Little prose on this page: it may be built by JavaScript, or be a wall."
                next < body.length ->
                    "Part ${from / span + 1} of ${body.length / span + 1}. " +
                        "Read on with offset=$next, or answer from this."
                else -> ""
            }
            if (chunk.isBlank() && links.isEmpty()) return@withContext null
            Page(
                url = clean,
                title = title,
                text = chunk.trim(),
                links = links.takeIf { from == 0 }.orEmpty(),
                totalChars = body.length,
                nextOffset = if (next < body.length) next else 0,
                note = note,
            )
        }

    private fun pageTitle(html: String): String {
        val raw = TITLE.find(html)?.groupValues?.get(1).orEmpty()
        return strip(raw).replace(Regex("\\s+"), " ").trim().take(200)
    }

    internal fun extractLinks(html: String, base: String): List<PageLink> {
        val seen = HashSet<String>()
        val out = ArrayList<PageLink>(24)
        for (match in ANCHOR.findAll(html)) {
            val href = unescape(match.groupValues[1]).trim()
            if (href.isEmpty() || href.startsWith("#")) continue
            if (href.startsWith("javascript:", true) || href.startsWith("mailto:", true) ||
                href.startsWith("tel:", true)
            ) continue
            val absolute = runCatching { java.net.URI(base).resolve(href).toString() }.getOrNull() ?: continue
            if (!absolute.startsWith("http")) continue
            val text = strip(match.groupValues[2]).replace(Regex("\\s+"), " ").trim()
            // An icon, a logo, "Home": a link needs words to be worth handing to a model.
            if (text.length < 8) continue
            if (absolute.length > 500) continue
            if (!seen.add(absolute)) continue
            out += PageLink(text.take(120), absolute)
            if (out.size >= 24) break
        }
        return out
    }

    /**
     * The article, without the page around it.
     *
     * A whole page stripped of tags is mostly navigation: the first attempt at this returned 83,000
     * characters for a Wikipedia article, of which the article was a seventh. So the prose is
     * harvested from paragraphs and headings instead, inside `<article>` when the page has one, with
     * the chrome cut first. A page that harvests nothing falls back to the old whole-page strip.
     */
    internal fun extractArticle(html: String): String {
        var body = html
        val article = ARTICLE.find(html)
        if (article != null && article.groupValues[1].length > 800) body = article.groupValues[1]
        CUT_CHROME.forEach { regex -> body = regex.replace(body, " ") }
        val kept = StringBuilder()
        for (match in PROSE.findAll(body)) {
            val text = cleanProse(match.groupValues[2])
            val tag = match.groupValues[1].lowercase()
            val minimum = if (tag.startsWith("h")) 12 else 60
            if (text.length < minimum) continue
            if (kept.isNotEmpty()) kept.append('\n')
            kept.append(text)
            if (kept.length > MAX_ARTICLE_CHARS) break
        }
        if (kept.length >= 200) return kept.toString()
        // Nothing paragraph-shaped: strip the page and keep the long lines, which is what a
        // JS-built or table-shaped page leaves behind.
        CUT_BLOCKS.forEach { regex -> body = regex.replace(body, " ") }
        val flat = BLOCK_BREAK.replace(body, "\n")
        val stripped = unescape(TAG.replace(flat, " "))
        return stripped.lineSequence()
            .map { it.replace(HSPACE, " ").trim() }
            .filter { it.length > 40 }
            .joinToString("\n")
            .replace(MULTI_NEWLINE, "\n")
    }

    private fun cleanProse(value: String): String {
        var text = TAG.replace(value, " ")
        text = unescape(text)
        text = CITATION.replace(text, "")
        text = text.replace(Regex("\\[\\s*edit\\s*]"), "")
        text = text.replace(Regex("\\s+"), " ")
        // A stripped tag leaves a space in front of its punctuation: "Villeneuve , from".
        text = text.replace(Regex("\\s+([,.;:!?])"), "$1")
        return text.trim()
    }

    // ── reading ──────────────────────────────────────────────────────────────────────────────

    private fun read(hit: Hit): Source? {
        val html = fetch(hit.url) ?: return null
        if (looksLikeChallenge(html)) return null
        val body = extractArticle(html)
        if (body.length < 200) return null
        return Source(hit.title, hit.url, body.take(MAX_CHARS).trim())
    }

    private fun fetch(url: String): String? = fetch(url, api = false)

    /**
     * [api] selects the honest client agent that Wikimedia and IMDb require, and asks for JSON.
     * A feed or a page keeps the browser agent and the HTML accept header.
     */
    private fun fetch(url: String, api: Boolean): String? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", if (api) API_UA else BROWSER_UA)
            .header("Accept", if (api) "application/json" else "text/html,application/xhtml+xml")
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val body = response.body ?: return@use null
            // A page measured in megabytes is not a source, it is a mistake; the head of it is all
            // that is read, so a video site cannot pull the whole file into memory.
            val source = body.source()
            source.request(MAX_BYTES)
            val buffer = source.buffer
            val bytes = if (buffer.size > MAX_BYTES) buffer.readByteArray(MAX_BYTES) else buffer.readByteArray()
            // Decoded by the charset the server says it used. `readUtf8` assumed UTF-8 and turned
            // every Latin-1 or Shift-JIS page into mojibake — unreadable pages are worse than none,
            // because the model still quotes them.
            val charset = body.contentType()?.charset() ?: Charsets.UTF_8
            String(bytes, charset)
        }
    }.getOrNull()

    private fun looksLikeChallenge(html: String): Boolean {
        val lower = html.lowercase()
        return lower.contains("captcha") || lower.contains("are you a robot") ||
            lower.contains("unusual traffic")
    }

    /**
     * Text out of markup, entities first: feeds escape their HTML, so stripping tags before
     * decoding leaves the tags behind in the prompt ("&lt;a href=…" survived as a link).
     */
    private fun strip(html: String): String {
        val decoded = unescape(html)
        return unescape(TAG.replace(decoded, " ")).replace(HSPACE, " ").trim()
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    private fun unescape(text: String): String {
        val named = text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace("&rsquo;", "’")
            .replace("&lsquo;", "‘")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
        // Every other numeric entity: `&#8217;` and `&#x2019;` sit in the middle of sentences on
        // half the web, and a prompt that quotes them looks broken to the reader.
        return NUMERIC_ENTITY.replace(named) { match ->
            val raw = match.groupValues[1]
            val code = if (raw.startsWith("x") || raw.startsWith("X")) {
                raw.drop(1).toIntOrNull(16)
            } else {
                raw.toIntOrNull()
            }
            val decoded = code?.takeIf { it in 1..0x10FFFF }?.let { point ->
                runCatching { String(Character.toChars(point)) }.getOrNull()
            }
            decoded ?: match.value
        }
    }

    private val CUT_BLOCKS = listOf(
        Regex("""<script[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<style[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<noscript[^>]*>.*?</noscript>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<svg[^>]*>.*?</svg>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<nav[^>]*>.*?</nav>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<footer[^>]*>.*?</footer>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<!--.*?-->""", setOf(RegexOption.DOT_MATCHES_ALL)),
    )

    private val BLOCK_BREAK = Regex(
        """</(p|div|li|h[1-6]|tr|section|article|br)>|<br\s*/?>""",
        RegexOption.IGNORE_CASE,
    )

    /** Characters handed over per `open_url` chunk. A long read continues with `nextOffset`. */
    private const val PAGE_CHARS = 6_000

    /** The whole article is extracted up to here; chunking happens after that. */
    private const val MAX_ARTICLE_CHARS = 40_000

    private val ARTICLE = Regex(
        """<article[^>]*>(.*?)</article>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    /** Paragraphs and headings: the shape prose has, as opposed to the shape chrome has. */
    private val PROSE = Regex(
        """<(p|h1|h2|h3|h4|blockquote)\b[^>]*>(.*?)</\1>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    private val TITLE = Regex(
        """<title[^>]*>(.*?)</title>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    private val ANCHOR = Regex(
        """<a\s[^>]*href\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    /** Wikipedia's `[12]` footnotes: noise in a prompt, never a fact. */
    /** `&#8217;`, `&#x2019;`, `&#39;` — numeric character references, in either base. */
    private val NUMERIC_ENTITY = Regex("""&#([xX]?[0-9a-fA-F]{1,6});""")

    private val CITATION = Regex("""\[\s*\d{1,3}\s*]""")

    /** The page around the article: menus, banners, footers, embeds. */
    private val CUT_CHROME = listOf(
        Regex("""<script[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<style[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<noscript[^>]*>.*?</noscript>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<svg[^>]*>.*?</svg>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<template[^>]*>.*?</template>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<iframe[^>]*>.*?</iframe>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<nav[^>]*>.*?</nav>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<header[^>]*>.*?</header>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<footer[^>]*>.*?</footer>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<aside[^>]*>.*?</aside>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<form[^>]*>.*?</form>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
        Regex("""<!--.*?-->""", setOf(RegexOption.DOT_MATCHES_ALL)),
    )

    private val ITEM = Regex("""<item[^>]*>.*?</item>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val CDATA_LINK = Regex("""<link>\s*(?:<!\[CDATA\[)?([^\]<]+)""", RegexOption.IGNORE_CASE)

    private val TAG = Regex("""<[^>]+>""")
    private val HSPACE = Regex("""[ \t\u00A0]+""")
    private val MULTI_NEWLINE = Regex("""\n{3,}""")
}
