package app.mythos.core.sources.plugin

import android.os.Process
import android.util.Log
import app.mythos.core.model.LocalScraperResult
import app.mythos.core.model.PluginManifest
import app.mythos.core.model.PluginRepository
import app.mythos.core.model.PluginTestDiagnostics
import app.mythos.core.model.ScraperInfo
import app.mythos.core.model.ScraperManifestInfo
import app.mythos.core.model.ScraperSettingField
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.jsPluginMediaType
import app.mythos.core.model.planPluginRun
import app.mythos.core.model.scraperIdFromPluginBingeGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "MythosPluginManager"
private const val MAX_CONCURRENT_SCRAPERS = 10
private const val MAX_PARALLEL_DOWNLOADS = 10
private const val MAX_RESULT_ITEMS = 150
private const val MAX_SCRAPER_SCRIPT_BYTES = 5 * 1024 * 1024L // 5 MB
private const val SCRAPER_TIMEOUT_MS = 120_000L
private const val STARTUP_REFRESH_MIN_AGE_MS = 6 * 60 * 60 * 1000L

data class PluginStreamEmission(
    val scraper: ScraperInfo,
    val repoName: String,
    val groupByRepository: Boolean,
    val streams: List<StreamCandidate>,
)

/**
 * Full Nuvio JS Plugin manager matching official `NuvioTV/core/plugin/PluginManager.kt`:
 * - Short-code resolution (`cutt.ly/{code}`) + scheme sanitization + `/manifest.json` canonicalization
 * - Low-priority background thread pool (`THREAD_PRIORITY_BACKGROUND`) isolated from ExoPlayer/UI
 * - Semaphore-capped parallel execution (max 10), single-flight dedup, 60 ms stagger
 * - Per-scraper settings (`onSettings()` + `SCRAPER_SETTINGS`) and live `testScraper()` diagnostics
 * - Automatic `StreamCandidate` conversion with exact Nuvio `bingeGroup`, `headers`, and `subtitles`.
 */
@Singleton
class PluginManager @Inject constructor(
    private val storage: PluginStorage,
    private val runtime: PluginRuntime,
) {
    private val httpClient = OkHttpClient.Builder()
        .dns(IPv4FirstDns)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val reconcileMutex = Mutex()
    private val scraperSemaphore = Semaphore(MAX_CONCURRENT_SCRAPERS)
    private val inFlightScrapers = ConcurrentHashMap<String, Deferred<List<LocalScraperResult>>>()
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val pluginDispatcher: CoroutineDispatcher =
        Executors.newFixedThreadPool(MAX_CONCURRENT_SCRAPERS) { runnable ->
            Thread({
                runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
                runnable.run()
            }, "mythos-plugin-worker").apply { isDaemon = true }
        }.asCoroutineDispatcher()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val orchestrationDispatcher: CoroutineDispatcher =
        Dispatchers.IO.limitedParallelism(MAX_CONCURRENT_SCRAPERS)

    val repositories: StateFlow<List<PluginRepository>> = storage.repositories
    val pluginsEnabled: StateFlow<Boolean> = storage.pluginsEnabled
    val groupStreamsByRepository: StateFlow<Boolean> = storage.groupStreamsByRepository
    val scraperSettings: StateFlow<Map<String, Map<String, String>>> = storage.scraperSettings

    val scrapers: Flow<List<ScraperInfo>> = combine(
        storage.scrapers,
        storage.repositories,
    ) { scraperList, repoList ->
        val validIds = repoList.mapTo(HashSet(repoList.size)) { it.id }
        scraperList.filter { it.repositoryId in validIds }
    }

    val enabledScrapers: Flow<List<ScraperInfo>> = combine(
        scrapers,
        storage.pluginsEnabled,
    ) { scraperList, enabled ->
        if (enabled) scraperList.filter { it.enabled } else emptyList()
    }

    suspend fun warmUp() {
        storage.ensureLoaded()
    }

    suspend fun addRepository(urlOrShortCode: String): Result<PluginRepository> =
        reconcileMutex.withLock {
            storage.ensureLoaded()
            withContext(Dispatchers.IO) {
                try {
                    val trimmed = urlOrShortCode.trim()
                    if (trimmed.isEmpty()) {
                        return@withContext Result.failure(IllegalArgumentException("Enter a plugin repository URL or short code."))
                    }
                    val resolved = if (PluginJsonParser.isShortCode(trimmed)) {
                        resolveShortCode(trimmed)
                            ?: return@withContext Result.failure(
                                IllegalStateException("Could not resolve short code '$trimmed'.")
                            )
                    } else {
                        PluginJsonParser.sanitizeScheme(trimmed).trimEnd('/')
                    }
                    val canonicalUrl = PluginJsonParser.canonicalizeManifestUrl(resolved)
                    val normalized = PluginJsonParser.normalizeRepoUrl(canonicalUrl)

                    val existing = storage.repositories.value.firstOrNull {
                        PluginJsonParser.normalizeRepoUrl(it.url) == normalized
                    }
                    if (existing != null) {
                        // Re-refresh existing repository so user gets updated scrapers
                        val refreshRes = refreshRepositoryLocked(existing.id)
                        return@withContext if (refreshRes.isSuccess) {
                            Result.success(storage.repositories.value.firstOrNull { it.id == existing.id } ?: existing)
                        } else {
                            Result.failure(refreshRes.exceptionOrNull() ?: Exception("Repository already installed; refresh failed."))
                        }
                    }

                    val manifest = fetchManifest(canonicalUrl)
                        ?: return@withContext Result.failure(
                            IllegalStateException("Could not load valid Nuvio plugin manifest from $canonicalUrl")
                        )

                    val repo = PluginRepository(
                        id = UUID.randomUUID().toString(),
                        name = manifest.name,
                        url = canonicalUrl,
                        description = manifest.description,
                        enabled = true,
                        lastUpdated = System.currentTimeMillis(),
                        scraperCount = manifest.scrapers.size,
                    )
                    storage.upsertRepository(repo)
                    val downloaded = downloadScrapers(repo.id, canonicalUrl, manifest.scrapers)
                    if (downloaded == 0) {
                        storage.removeRepository(repo.id)
                        return@withContext Result.failure(
                            IllegalStateException("Manifest loaded, but none of its scraper scripts could be downloaded.")
                        )
                    }
                    Result.success(repo)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Log.e(TAG, "addRepository failed: ${e.message}", e)
                    Result.failure(e)
                }
            }
        }

    suspend fun removeRepository(repoId: String) = reconcileMutex.withLock {
        storage.ensureLoaded()
        val current = storage.scrapers.value
        current.filter { it.repositoryId == repoId }.forEach { storage.deleteScraperCode(it.id) }
        storage.saveScrapers(current.filterNot { it.repositoryId == repoId })
        storage.removeRepository(repoId)
    }

    suspend fun refreshRepository(repoId: String): Result<Unit> = reconcileMutex.withLock {
        storage.ensureLoaded()
        refreshRepositoryLocked(repoId)
    }

    suspend fun refreshAllRepositories() {
        storage.ensureLoaded()
        val now = System.currentTimeMillis()
        val activeScrapers = storage.scrapers.value
        val repos = storage.repositories.value.filter { repo ->
            val due = (now - repo.lastUpdated) !in 0 until STARTUP_REFRESH_MIN_AGE_MS
            val missing = activeScrapers.count { it.repositoryId == repo.id } < repo.scraperCount
            due || missing
        }
        repos.forEach { repo ->
            reconcileMutex.withLock { refreshRepositoryLocked(repo.id) }
        }
    }

    private suspend fun refreshRepositoryLocked(repoId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val repo = storage.repositories.value.firstOrNull { it.id == repoId }
                ?: return@withContext Result.failure(IllegalStateException("Repository not found."))
            val manifest = fetchManifest(repo.url)
                ?: return@withContext Result.failure(IllegalStateException("Failed to fetch manifest from ${repo.url}"))
            val updated = repo.copy(
                name = manifest.name,
                description = manifest.description,
                lastUpdated = System.currentTimeMillis(),
                scraperCount = manifest.scrapers.size,
            )
            storage.upsertRepository(updated)
            downloadScrapers(repo.id, repo.url, manifest.scrapers)
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleScraper(scraperId: String, enabled: Boolean) = reconcileMutex.withLock {
        storage.ensureLoaded()
        val next = storage.scrapers.value.map { s ->
            if (s.id == scraperId) s.copy(enabled = enabled) else s
        }
        storage.saveScrapers(next)
    }

    suspend fun toggleAllScrapersForRepo(repoId: String, enabled: Boolean) = reconcileMutex.withLock {
        storage.ensureLoaded()
        val next = storage.scrapers.value.map { s ->
            if (s.repositoryId == repoId) s.copy(enabled = enabled) else s
        }
        storage.saveScrapers(next)
    }

    suspend fun setPluginsEnabled(enabled: Boolean) {
        storage.setPluginsEnabled(enabled)
    }

    suspend fun setGroupStreamsByRepository(enabled: Boolean) {
        storage.setGroupStreamsByRepository(enabled)
    }

    suspend fun saveScraperSettings(scraperId: String, values: Map<String, String>) {
        storage.updateScraperSettings(scraperId, values)
    }

    suspend fun loadScraperSettingsSchema(scraperId: String, tmdbApiKey: String): Result<List<ScraperSettingField>> {
        storage.ensureLoaded()
        val code = storage.getScraperCode(scraperId)
            ?: return Result.failure(IllegalStateException("Scraper code not found on disk."))
        val settings = storage.getScraperSettings(scraperId)
        return runCatching {
            withContext(pluginDispatcher) {
                runtime.inspectSettingsSchema(
                    code = code,
                    scraperId = scraperId,
                    scraperSettings = settings,
                    tmdbApiKey = tmdbApiKey,
                )
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }
    }

    fun recordPluginProviderPlay(bingeGroup: String?) {
        val scraperId = scraperIdFromPluginBingeGroup(bingeGroup) ?: return
        backgroundScope.launch {
            runCatching { storage.recordPlay(scraperId) }
        }
    }

    /**
     * Streams enabled JS scraper results progressively as each scraper finishes.
     * Emits zero events immediately when plugins are disabled or none match `mediaType`.
     */
    fun executeScrapersStreaming(
        tmdbId: String,
        mediaType: String,
        season: Int? = null,
        episode: Int? = null,
        priorityBingeGroup: String? = null,
        tmdbApiKey: String = "",
    ): Flow<PluginStreamEmission> = channelFlow {
        storage.ensureLoaded()
        if (!storage.pluginsEnabled.value || tmdbId.isBlank()) return@channelFlow

        val repoMap = storage.repositories.value.associateBy { it.id }
        val groupByRepo = storage.groupStreamsByRepository.value
        val candidates = storage.scrapers.value
            .filter { it.repositoryId in repoMap && it.enabled && it.supportsType(mediaType) }

        if (candidates.isEmpty()) return@channelFlow

        val stats = runCatching { storage.getPlayStats() }.getOrDefault(emptyMap())
        val plan = candidates.planPluginRun(
            id = { it.id },
            priorityBingeGroup = priorityBingeGroup,
            stats = stats,
            preferredOnly = false,
        )

        var emittedTotal = 0
        plan.others.forEachIndexed { index, scraper ->
            launch(orchestrationDispatcher) {
                if (index > 0) delay(index * 60L)
                try {
                    val rawResults = executeScraperSingleFlight(
                        scraper = scraper,
                        tmdbId = tmdbId,
                        mediaType = mediaType,
                        season = season,
                        episode = episode,
                        tmdbApiKey = tmdbApiKey,
                    )
                    if (rawResults.isNotEmpty() && emittedTotal < MAX_RESULT_ITEMS) {
                        val repoName = repoMap[scraper.repositoryId]?.name.orEmpty()
                        val remaining = (MAX_RESULT_ITEMS - emittedTotal).coerceAtLeast(1)
                        val mapped = rawResults
                            .distinctBy { it.url }
                            .take(remaining)
                            .map { res ->
                                PluginJsonParser.toStreamCandidate(
                                    result = res,
                                    scraper = scraper,
                                    repoName = repoName,
                                    groupByRepository = groupByRepo,
                                )
                            }
                        emittedTotal += mapped.size
                        send(
                            PluginStreamEmission(
                                scraper = scraper,
                                repoName = repoName,
                                groupByRepository = groupByRepo,
                                streams = mapped,
                            )
                        )
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Log.w(TAG, "Scraper ${scraper.name} failed: ${e.message}")
                }
            }
        }
    }

    suspend fun getMatchingEnabledScrapers(mediaType: String): List<ScraperInfo> {
        storage.ensureLoaded()
        if (!storage.pluginsEnabled.value) return emptyList()
        val repoIds = storage.repositories.value.mapTo(HashSet()) { it.id }
        return storage.scrapers.value.filter { it.repositoryId in repoIds && it.enabled && it.supportsType(mediaType) }
    }

    suspend fun testScraper(
        scraperId: String,
        tmdbApiKey: String = "",
    ): Result<Pair<List<LocalScraperResult>, PluginTestDiagnostics>> {
        storage.ensureLoaded()
        val diag = PluginTestDiagnostics()
        val scraper = storage.scrapers.value.firstOrNull { it.id == scraperId }
            ?: return Result.failure(IllegalStateException("Scraper not found."))

        val isMovie = scraper.supportsType("movie")
        val testTmdbId = if (isMovie) "603" else "1396" // The Matrix / Breaking Bad
        val testType = if (isMovie) "movie" else "tv"
        val season = if (isMovie) null else 1
        val episode = if (isMovie) null else 1

        diag.addStep("Scraper: ${scraper.name} v${scraper.version}")
        diag.addStep("Target: TMDB $testTmdbId ($testType${if (season != null) " S${season}E${episode}" else ""})")

        val code = storage.getScraperCode(scraper.id)
        if (code.isNullOrBlank()) {
            diag.addStep("Error: script file missing on disk.")
            return Result.success(emptyList<LocalScraperResult>() to diag)
        }
        diag.addStep("Script: ${code.toByteArray(Charsets.UTF_8).size} bytes (sha256:${PluginJsonParser.sha256Hex(code).take(10)})")
        val startMs = System.currentTimeMillis()
        return try {
            val results = executeJsScraper(scraper, testTmdbId, testType, season, episode, tmdbApiKey)
            val elapsed = System.currentTimeMillis() - startMs
            diag.addStep("Completed in ${elapsed}ms → ${results.size} stream(s)")
            Result.success(results to diag)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            diag.addStep("Exception: ${e.javaClass.simpleName}: ${e.message}")
            Result.success(emptyList<LocalScraperResult>() to diag)
        }
    }

    private suspend fun executeScraperSingleFlight(
        scraper: ScraperInfo,
        tmdbId: String,
        mediaType: String,
        season: Int?,
        episode: Int?,
        tmdbApiKey: String,
    ): List<LocalScraperResult> {
        val key = "${scraper.id}:$tmdbId:$mediaType:$season:$episode"
        inFlightScrapers[key]?.let { existing ->
            return try {
                existing.await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                emptyList()
            }
        }
        return coroutineScope {
            val deferred = async {
                scraperSemaphore.withPermit {
                    executeJsScraper(scraper, tmdbId, mediaType, season, episode, tmdbApiKey)
                }
            }
            inFlightScrapers[key] = deferred
            try {
                deferred.await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Single-flight scraper ${scraper.name} error: ${e.message}")
                emptyList()
            } finally {
                inFlightScrapers.remove(key)
            }
        }
    }

    private suspend fun executeJsScraper(
        scraper: ScraperInfo,
        tmdbId: String,
        mediaType: String,
        season: Int?,
        episode: Int?,
        tmdbApiKey: String,
    ): List<LocalScraperResult> {
        val code = storage.getScraperCode(scraper.id)
        if (code.isNullOrBlank()) return emptyList()
        val settings = storage.getScraperSettings(scraper.id)
        val effectiveType = jsPluginMediaType(mediaType, scraper.supportedTypes, season, episode)
        val results = withTimeoutOrNull(SCRAPER_TIMEOUT_MS) {
            withContext(pluginDispatcher) {
                runtime.executePlugin(
                    code = code,
                    tmdbId = tmdbId,
                    mediaType = effectiveType,
                    season = season,
                    episode = episode,
                    scraperId = scraper.id,
                    scraperSettings = settings,
                    tmdbApiKey = tmdbApiKey,
                )
            }
        }
        return results?.map { it.copy(provider = scraper.name) }.orEmpty()
    }

    private fun resolveShortCode(code: String): String? {
        val noRedirect = httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        runCatching {
            val req = Request.Builder()
                .url("https://cutt.ly/$code")
                .header("User-Agent", PLUGIN_USER_AGENT)
                .build()
            noRedirect.newCall(req).execute().use { res ->
                if (res.code in 301..308) {
                    val loc = res.header("Location")
                    if (!loc.isNullOrBlank()) return PluginJsonParser.sanitizeScheme(loc)
                }
            }
        }
        return runCatching {
            val req = Request.Builder()
                .url("https://cutt.ly/$code")
                .header("User-Agent", PLUGIN_USER_AGENT)
                .build()
            httpClient.newCall(req).execute().use { res ->
                val finalUrl = res.request.url.toString()
                if (res.isSuccessful && finalUrl != "https://cutt.ly/$code") {
                    PluginJsonParser.sanitizeScheme(finalUrl)
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun fetchManifest(url: String): PluginManifest? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", PLUGIN_USER_AGENT)
                .header("Cache-Control", "no-cache")
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    Log.w(TAG, "Manifest HTTP ${res.code} for $url")
                    return null
                }
                val respBody = res.body ?: return null
                val maxBytes = 2 * 1024 * 1024
                val body = respBody.byteStream().use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = input.read(chunk)
                        if (read == -1) break
                        total += read
                        if (total > maxBytes) {
                            Log.w(TAG, "Manifest exceeded 2 MiB limit for $url")
                            return null
                        }
                        out.write(chunk, 0, read)
                    }
                    out.toString(Charsets.UTF_8.name())
                }
                PluginJsonParser.parseManifest(body)
            }
        }.onFailure { e ->
            Log.w(TAG, "Manifest fetch failed for $url: ${e.message}")
        }.getOrNull()
    }

    private suspend fun downloadScrapers(
        repoId: String,
        manifestUrl: String,
        scraperInfos: List<ScraperManifestInfo>,
    ): Int = coroutineScope {
        val manifestIds = scraperInfos.mapTo(HashSet()) { "$repoId:${it.id}" }
        val existingScrapers = storage.scrapers.value.toMutableList()
        val existingRepoScrapers = existingScrapers.filter { it.repositoryId == repoId }
        val retained = existingRepoScrapers.filter { it.id in manifestIds }
        val repoState = retained.ifEmpty { existingRepoScrapers }
        val repoAllDisabled = repoState.any { it.manifestEnabled } && repoState.none { it.enabled }

        val semaphore = Semaphore(MAX_PARALLEL_DOWNLOADS)
        val updatedRows = java.util.Collections.synchronizedList(mutableListOf<ScraperInfo>())

        scraperInfos.map { info ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    try {
                        val codeUrl = PluginJsonParser.resolveScraperCodeUrl(manifestUrl, info.filename)
                        val req = Request.Builder()
                            .url(codeUrl)
                            .header("User-Agent", PLUGIN_USER_AGENT)
                            .header("Cache-Control", "no-cache")
                            .build()
                        val code = httpClient.newCall(req).execute().use { res ->
                            if (!res.isSuccessful) return@withPermit
                            val len = res.header("Content-Length")?.toLongOrNull() ?: 0L
                            if (len > MAX_SCRAPER_SCRIPT_BYTES) return@withPermit
                            val text = res.body?.string() ?: return@withPermit
                            if (text.toByteArray(Charsets.UTF_8).size > MAX_SCRAPER_SCRIPT_BYTES) return@withPermit
                            text
                        }
                        val scraperId = "$repoId:${info.id}"
                        val prev = existingScrapers.firstOrNull { it.id == scraperId }
                        storage.saveScraperCode(scraperId, code)
                        updatedRows.add(
                            ScraperInfo(
                                id = scraperId,
                                repositoryId = repoId,
                                name = info.name,
                                description = info.description,
                                version = info.version,
                                filename = info.filename,
                                supportedTypes = info.supportedTypes,
                                enabled = prev?.enabled ?: (!repoAllDisabled && info.enabled),
                                manifestEnabled = info.enabled,
                                logo = info.logo,
                                contentLanguage = info.contentLanguage,
                                formats = info.formats,
                                supportsExternalPlayer = info.supportsExternalPlayer,
                                limited = info.limited,
                            )
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed downloading scraper ${info.name}: ${e.message}")
                    }
                }
            }
        }.awaitAll()

        val updatedIds = updatedRows.mapTo(HashSet()) { it.id }
        existingScrapers.removeAll { it.id in updatedIds }
        existingScrapers.addAll(updatedRows)

        // Only prune scrapers removed from manifest when manifest actually had entries
        if (manifestIds.isNotEmpty()) {
            val removed = existingScrapers.filter { it.repositoryId == repoId && it.id !in manifestIds }
            removed.forEach { storage.deleteScraperCode(it.id) }
            val removedIds = removed.mapTo(HashSet()) { it.id }
            existingScrapers.removeAll { it.repositoryId == repoId && it.id in removedIds }
        }

        storage.saveScrapers(existingScrapers)
        updatedRows.size
    }
}
