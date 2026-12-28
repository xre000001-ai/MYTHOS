package app.mythos.ai.data

import app.mythos.ai.AiLog
import app.mythos.ai.domain.AiToolSpec
import app.mythos.core.model.MediaItem
import app.mythos.core.preferences.MythosPreferencesRepository
import app.mythos.data.InstalledAddonRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the assistant can *do*, as opposed to what it remembers.
 *
 * A chat-completion endpoint has no tools of its own — the search and browsing every hosted
 * assistant appears to have is the application around the model. This app is that application: the
 * tools below are handed to the model in its own dialect, the model decides when to call one, and
 * the answer comes back into the conversation as a fact.
 *
 * | Tool | What it reaches |
 * |---|---|
 * | `web_search` | the open web: Google's index when a key is configured, Bing, Google News, Wikipedia and IMDb |
 * | `open_url` | one page, read as prose, with the links that lead onward and a `next_offset` for long reads |
 * | `read_pages` | up to three pages at once, so a comparison costs one round instead of three |
 * | `search_catalog` | **this device's** installed addons and their catalogs |
 * | `title_details` | full metadata for one title from those addons: overview, cast, genres, rating, runtime, seasons |
 *
 * Every tool answers with JSON, never with prose, so the model reads fields rather than guessing at
 * a sentence. A tool that fails says so in its own JSON: a failure is information, not silence.
 */
@Singleton
class AiToolbox @Inject constructor(
    private val addons: InstalledAddonRepository,
    private val prefs: MythosPreferencesRepository,
) {

    private companion object {
        /** Rows returned by a catalog search. */
        const val CATALOG_ROWS = 8

        /** Pages one `read_pages` call may open. More than this is a crawl, not a question. */
        const val MAX_PAGES_PER_CALL = 3

        /** Characters of a page handed to the model in one go. */
        const val PAGE_CHARS = 6_000
    }

    /** The tools, in the shape every wire can translate. */
    fun specs(): List<AiToolSpec> = listOf(
        AiToolSpec(
            name = "web_search",
            description = "Search the live web. Returns titles, real URLs and snippets from Google's " +
                "own news index, the Bing web index, Wikipedia and IMDb. Use it whenever the answer " +
                "depends on facts after your training data: news, release dates, cast, ratings, box " +
                "office, prices, scores, who currently holds a role. Keep the query short, the way a " +
                "search box wants it — 'Dune Part Three 2026', not a whole sentence.",
            parametersJson = """
                {"type":"object","properties":{"query":{"type":"string","description":"What to search for, as a search box would take it."},"site":{"type":"string","description":"Optional: restrict to one site or domain, e.g. imdb.com or rottentomatoes.com."}},"required":["query"]}
            """.trimIndent(),
        ),
        AiToolSpec(
            name = "open_url",
            description = "Open one web page and read it. Returns the article's prose with navigation " +
                "stripped out, the links that lead onward (how you browse further), and next_offset " +
                "when the page is longer than one read — call again with that offset to continue. " +
                "Use it on a URL from a search result, or on a link you found on a page.",
            parametersJson = """
                {"type":"object","properties":{"url":{"type":"string","description":"An absolute http(s) URL."},"offset":{"type":"integer","description":"Character offset to continue from; 0 starts at the top."}},"required":["url"]}
            """.trimIndent(),
        ),
        AiToolSpec(
            name = "read_pages",
            description = "Open up to three web pages in one call, in parallel. Use it when a question " +
                "needs several sources compared — reviews, box office, a cast list — instead of " +
                "calling open_url three times.",
            parametersJson = """
                {"type":"object","properties":{"urls":{"type":"array","items":{"type":"string"},"description":"Absolute http(s) URLs, at most three."}},"required":["urls"]}
            """.trimIndent(),
        ),
        AiToolSpec(
            name = "search_catalog",
            description = "Search the catalogs of the addons installed on this device. Use it when " +
                "the question is about what this user can watch — 'find me a thriller', 'is Dune " +
                "in my addons', 'what is new in my catalogs'. Returns titles with their ids, which " +
                "can be passed to title_details.",
            parametersJson = """
                {"type":"object","properties":{"query":{"type":"string","description":"Title or words to look for."}},"required":["query"]}
            """.trimIndent(),
        ),
        AiToolSpec(
            name = "title_details",
            description = "Full metadata for one title from this device's addons: overview, cast, " +
                "genres, rating, runtime, status, seasons. Use it after search_catalog, or whenever " +
                "a question is about a specific film or series the addons know.",
            parametersJson = """
                {"type":"object","properties":{"id":{"type":"string","description":"The id returned by search_catalog, if you have it."},"title":{"type":"string","description":"The title to look up, when you do not have an id."},"type":{"type":"string","enum":["movie","series"],"description":"Only needed with an id."}},"required":[]}
            """.trimIndent(),
        ),
    )

    /**
     * Runs one call. Never throws: a tool that fails answers with `{"error": …}` so the model can
     * decide what to do instead of the turn dying.
     */
    suspend fun execute(name: String, argumentsJson: String): String {
        val args = runCatching { JSONObject(argumentsJson.ifBlank { "{}" }) }.getOrDefault(JSONObject())
        return try {
            when (name) {
                "web_search" -> webSearch(args.optString("query"), args.optString("site"))
                "open_url" -> openUrl(args.optString("url"), args.optInt("offset", 0))
                "read_pages" -> readPages(args.optJSONArray("urls"))
                "search_catalog" -> searchCatalog(args.optString("query"))
                "title_details" -> titleDetails(args)
                else -> error("unknown tool '$name'")
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (problem: Throwable) {
            AiLog.add("✕ tool $name failed · ${problem.javaClass.simpleName}: ${problem.message.orEmpty().take(120)}")
            JSONObject().put("error", problem.message ?: problem.javaClass.simpleName).toString()
        }
    }

    /** A Google Custom Search key, when the user brought one. Empty means Bing and Google News only. */
    private suspend fun googleSearchCredentials(): Pair<String, String> = runCatching {
        val extended = prefs.preferences.first().extended
        extended.aiGoogleSearchKey.trim() to extended.aiGoogleSearchCx.trim()
    }.getOrDefault("" to "")

    private suspend fun webSearch(query: String, site: String): String {
        val clean = query.trim()
        if (clean.isEmpty()) return JSONObject().put("error", "empty query").toString()
        val (key, cx) = googleSearchCredentials()
        val hits = withContext(Dispatchers.IO) {
            WebResearch.search(query = clean, googleKey = key, googleCx = cx, site = site.trim())
        }
        if (hits.isEmpty()) {
            return JSONObject()
                .put("results", JSONArray())
                .put("note", "No live source answered. Try a shorter query, or answer from what you " +
                    "know and say it may be out of date.")
                .toString()
        }
        val results = JSONArray()
        hits.forEach { hit ->
            results.put(
                JSONObject()
                    .put("title", hit.title.take(180))
                    .put("url", hit.url)
                    .put("snippet", hit.snippet.take(500))
                    .put("from", hit.engine)
                    .put("date", hit.date.take(40)),
            )
        }
        return JSONObject()
            .put("results", results)
            .put("note", "Open the ones that look right with open_url before answering from them.")
            .toString()
    }

    private suspend fun openUrl(url: String, offset: Int): String {
        val page = withContext(Dispatchers.IO) {
            WebResearch.browse(url, offset = offset, chars = PAGE_CHARS)
        } ?: return JSONObject()
            .put("error", "That page could not be read. It may be down, or refuse readers.")
            .toString()
        return pageJson(page).toString()
    }

    /** Several pages at once: a comparison should cost one round, not three. */
    private suspend fun readPages(urls: JSONArray?): String {
        val wanted = buildList {
            if (urls != null) {
                for (index in 0 until urls.length()) {
                    val url = urls.optString(index).trim()
                    if (url.startsWith("http")) add(url)
                }
            }
        }.distinct().take(MAX_PAGES_PER_CALL)
        if (wanted.isEmpty()) {
            return JSONObject().put("error", "Give me one to three absolute http(s) URLs.").toString()
        }
        val pages = coroutineScope {
            wanted.map { url ->
                async(Dispatchers.IO) {
                    url to runCatching { WebResearch.browse(url, chars = PAGE_CHARS) }.getOrNull()
                }
            }.awaitAll()
        }
        val array = JSONArray()
        pages.forEach { (url, page) ->
            array.put(
                if (page == null) {
                    JSONObject().put("url", url).put("error", "could not be read")
                } else {
                    pageJson(page)
                },
            )
        }
        return JSONObject().put("pages", array).toString()
    }

    private fun pageJson(page: WebResearch.Page): JSONObject {
        val links = JSONArray()
        page.links.take(20).forEach { link ->
            links.put(JSONObject().put("text", link.text).put("url", link.url))
        }
        return JSONObject()
            .put("url", page.url)
            .put("title", page.title.take(200))
            .put("text", page.text)
            .put("links", links)
            .put("total_chars", page.totalChars)
            .put("next_offset", page.nextOffset)
            .put("note", page.note)
    }

    private suspend fun searchCatalog(query: String): String {
        val clean = query.trim()
        if (clean.isEmpty()) return JSONObject().put("error", "empty query").toString()
        val items = addons.search(clean).take(CATALOG_ROWS)
        if (items.isEmpty()) {
            return JSONObject()
                .put("results", JSONArray())
                .put("note", "Nothing in the installed addons matched. The user may not have that title.")
                .toString()
        }
        val results = JSONArray()
        items.forEach { item ->
            results.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("year", item.year)
                    .put("type", kindOf(item))
                    .put("rating", if (item.rating > 0f) item.rating.toString() else "")
                    .put("overview", item.overview.take(300)),
            )
        }
        return JSONObject().put("results", results).toString()
    }

    private suspend fun titleDetails(args: JSONObject): String {
        val id = args.optString("id").trim()
        val title = args.optString("title").trim()
        val type = args.optString("type").trim().ifBlank { "movie" }
        // Explicitly non-null: the elvis below is the only way out with nothing, so everything
        // after this point may read the fields without a safe call on every line.
        val item: MediaItem = when {
            id.isNotEmpty() -> addons.fetchMeta(type, id)
            title.isNotEmpty() -> addons.search(title).firstOrNull()?.let { candidate ->
                addons.fetchMeta(kindOf(candidate), candidate.id) ?: candidate
            }
            else -> null
        } ?: return JSONObject().put("error", "No addon knew that title.").toString()

        return JSONObject()
            .put("id", item.id)
            .put("title", item.title)
            .put("originalTitle", item.originalTitle.orEmpty())
            .put("year", item.year)
            .put("type", kindOf(item))
            .put("rating", if (item.rating > 0f) item.rating.toString() else "")
            .put("runtimeMinutes", item.runtimeMinutes ?: 0)
            .put("genres", item.genres.joinToString(", "))
            .put("status", item.status)
            .put("overview", item.overview.take(1_200))
            .put("cast", item.cast.take(10).joinToString(", ") { it.name })
            .put("directors", item.directors.joinToString(", "))
            .put("seasons", item.seasons.size)
            .put("episodes", item.seasons.sumOf { season -> season.episodes.size })
            .toString()
    }

    /** The type string the tools speak, from the app's own enum. */
    private fun kindOf(item: MediaItem): String = when {
        item.kind.name == "SERIES" || item.kind.name == "ANIME" -> "series"
        else -> "movie"
    }
}
