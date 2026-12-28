package app.mythos.ai.data

import app.mythos.ai.AiLog
import app.mythos.ai.domain.AiToolSpec
import app.mythos.core.model.MediaItem
import app.mythos.data.InstalledAddonRepository
import kotlinx.coroutines.Dispatchers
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
 * four tools below are handed to the model in its own dialect, the model decides when to call one,
 * and the answer comes back into the conversation as a fact.
 *
 * | Tool | What it reaches |
 * |---|---|
 * | `web_search` | the open web: IMDb, Wikipedia, Google News and Bing, the same four sources the research pass reads |
 * | `open_url` | one page, read as text, for when the model wants the rest of an article it saw cited |
 * | `search_catalog` | **this device's** installed addons and their catalogs — the films and series the user can actually play |
 * | `title_details` | full metadata for one title from those addons: overview, cast, genres, rating, runtime, seasons |
 *
 * Every tool answers with JSON, never with prose, so the model reads fields rather than guessing at
 * a sentence. A tool that fails says so in its own JSON: a failure is information, not silence.
 */
@Singleton
class AiToolbox @Inject constructor(
    private val addons: InstalledAddonRepository,
) {

    private companion object {
        /** Characters of a page handed to the model. Two pages of this is already a long prompt. */
        const val PAGE_CHARS = 4_000
        /** Rows returned by a catalog search. */
        const val CATALOG_ROWS = 8
    }

    /** The tools, in the shape every wire can translate. */
    fun specs(): List<AiToolSpec> = listOf(
        AiToolSpec(
            name = "web_search",
            description = "Search the live web for anything that changes over time: news, release " +
                "dates, cast, ratings, box office, prices, scores, who currently holds a role. " +
                "Returns titles, URLs and text snippets, freshest first. Use it whenever the " +
                "answer depends on facts after your training data.",
            parametersJson = """
                {"type":"object","properties":{"query":{"type":"string","description":"What to search for, as a search box would take it. Keep it short: a title and a year, not a sentence."}},"required":["query"]}
            """.trimIndent(),
        ),
        AiToolSpec(
            name = "open_url",
            description = "Read one web page as plain text. Use it on a URL you were given or saw " +
                "cited, when its snippet was not enough to answer.",
            parametersJson = """
                {"type":"object","properties":{"url":{"type":"string","description":"An absolute http(s) URL."}},"required":["url"]}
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
                "web_search" -> webSearch(args.optString("query"))
                "open_url" -> openUrl(args.optString("url"))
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

    private suspend fun webSearch(query: String): String = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext JSONObject().put("error", "empty query").toString()
        val bundle = WebResearch.look(clean)
        if (bundle == null || bundle.sources.isEmpty()) {
            return@withContext JSONObject()
                .put("results", JSONArray())
                .put("note", "No live source answered. Answer from what you know and say it may be out of date.")
                .toString()
        }
        val results = JSONArray()
        bundle.sources.forEach { source ->
            results.put(
                JSONObject()
                    .put("title", source.title.take(160))
                    .put("url", source.url)
                    .put("text", source.text.take(900)),
            )
        }
        JSONObject().put("results", results).toString()
    }

    private suspend fun openUrl(url: String): String {
        val page = WebResearch.openPage(url)
            ?: return JSONObject().put("error", "That page could not be read.").toString()
        return JSONObject()
            .put("url", page.url)
            .put("title", page.title.take(160))
            .put("text", page.text.take(PAGE_CHARS))
            .toString()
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
                    .put("type", if (item.kind.name.startsWith("SERIES") || item.kind.name == "ANIME") "series" else "movie")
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
                val kind = if (candidate.kind.name == "SERIES" || candidate.kind.name == "ANIME") {
                    "series"
                } else {
                    "movie"
                }
                addons.fetchMeta(kind, candidate.id) ?: candidate
            }
            else -> null
        } ?: return JSONObject().put("error", "No addon knew that title.").toString()

        return JSONObject()
            .put("id", item.id)
            .put("title", item.title)
            .put("originalTitle", item.originalTitle.orEmpty())
            .put("year", item.year)
            .put("type", item.kind.name.lowercase())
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
}
