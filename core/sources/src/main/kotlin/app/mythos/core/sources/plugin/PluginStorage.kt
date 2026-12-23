package app.mythos.core.sources.plugin

import android.content.Context
import app.mythos.core.model.PluginProviderPlayStat
import app.mythos.core.model.PluginRepository
import app.mythos.core.model.ScraperInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class PersistedPluginState(
    val pluginsEnabled: Boolean = true,
    val groupStreamsByRepository: Boolean = false,
    val repositories: List<PluginRepository> = emptyList(),
    val scrapers: List<ScraperInfo> = emptyList(),
    val scraperSettings: Map<String, Map<String, String>> = emptyMap(),
    val playStats: Map<String, PluginProviderPlayStat> = emptyMap(),
)

/**
 * Atomic, crash-safe file-backed storage for Nuvio JS Plugin repositories, scraper metadata,
 * downloaded `.js` source bundles, per-scraper `SCRAPER_SETTINGS`, and provider play stats.
 * Keeps DataStore clean and lightweight even when users install large community repositories.
 */
@Singleton
class PluginStorage @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val rootDir = File(context.filesDir, "mythos_plugins")
    private val scriptsDir = File(rootDir, "scrapers")
    private val stateFile = File(rootDir, "state.json")
    private val mutex = Mutex()

    @Volatile
    private var loaded = false

    private val _pluginsEnabled = MutableStateFlow(true)
    val pluginsEnabled: StateFlow<Boolean> = _pluginsEnabled.asStateFlow()

    private val _groupStreamsByRepository = MutableStateFlow(false)
    val groupStreamsByRepository: StateFlow<Boolean> = _groupStreamsByRepository.asStateFlow()

    private val _repositories = MutableStateFlow<List<PluginRepository>>(emptyList())
    val repositories: StateFlow<List<PluginRepository>> = _repositories.asStateFlow()

    private val _scrapers = MutableStateFlow<List<ScraperInfo>>(emptyList())
    val scrapers: StateFlow<List<ScraperInfo>> = _scrapers.asStateFlow()

    private val _scraperSettings = MutableStateFlow<Map<String, Map<String, String>>>(emptyMap())
    val scraperSettings: StateFlow<Map<String, Map<String, String>>> = _scraperSettings.asStateFlow()

    private var playStats: Map<String, PluginProviderPlayStat> = emptyMap()

    suspend fun ensureLoaded() {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            withContext(Dispatchers.IO) {
                rootDir.mkdirs()
                scriptsDir.mkdirs()
                val restored = if (stateFile.exists()) {
                    runCatching {
                        PluginJsonParser.json.decodeFromString<PersistedPluginState>(stateFile.readText(Charsets.UTF_8))
                    }.getOrNull()
                } else {
                    null
                }
                if (restored != null) {
                    _pluginsEnabled.value = restored.pluginsEnabled
                    _groupStreamsByRepository.value = restored.groupStreamsByRepository
                    _repositories.value = restored.repositories
                    _scrapers.value = restored.scrapers
                    _scraperSettings.value = restored.scraperSettings
                    playStats = restored.playStats
                }
                loaded = true
            }
        }
    }

    private suspend fun persistLocked() {
        val snapshot = PersistedPluginState(
            pluginsEnabled = _pluginsEnabled.value,
            groupStreamsByRepository = _groupStreamsByRepository.value,
            repositories = _repositories.value,
            scrapers = _scrapers.value,
            scraperSettings = _scraperSettings.value,
            playStats = playStats,
        )
        withContext(Dispatchers.IO) {
            rootDir.mkdirs()
            val encoded = PluginJsonParser.json.encodeToString(snapshot)
            val tmp = File(rootDir, "state.json.tmp")
            tmp.writeText(encoded, Charsets.UTF_8)
            if (!tmp.renameTo(stateFile)) {
                stateFile.writeText(encoded, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    suspend fun setPluginsEnabled(enabled: Boolean) {
        ensureLoaded()
        mutex.withLock {
            _pluginsEnabled.value = enabled
            persistLocked()
        }
    }

    suspend fun setGroupStreamsByRepository(enabled: Boolean) {
        ensureLoaded()
        mutex.withLock {
            _groupStreamsByRepository.value = enabled
            persistLocked()
        }
    }

    suspend fun upsertRepository(repo: PluginRepository) {
        ensureLoaded()
        mutex.withLock {
            val updated = _repositories.value.toMutableList()
            val idx = updated.indexOfFirst { it.id == repo.id }
            if (idx >= 0) updated[idx] = repo else updated.add(repo)
            _repositories.value = updated
            persistLocked()
        }
    }

    suspend fun removeRepository(repoId: String) {
        ensureLoaded()
        mutex.withLock {
            _repositories.value = _repositories.value.filterNot { it.id == repoId }
            persistLocked()
        }
    }

    suspend fun saveScrapers(scrapers: List<ScraperInfo>) {
        ensureLoaded()
        mutex.withLock {
            _scrapers.value = scrapers
            persistLocked()
        }
    }

    suspend fun updateScraperSettings(scraperId: String, settings: Map<String, String>) {
        ensureLoaded()
        mutex.withLock {
            val next = _scraperSettings.value.toMutableMap()
            val cleaned = settings.filterKeys { it.isNotBlank() }
            if (cleaned.isEmpty()) next.remove(scraperId) else next[scraperId] = cleaned
            _scraperSettings.value = next
            persistLocked()
        }
    }

    suspend fun getScraperSettings(scraperId: String): Map<String, String> {
        ensureLoaded()
        return _scraperSettings.value[scraperId].orEmpty()
    }

    suspend fun getPlayStats(): Map<String, PluginProviderPlayStat> {
        ensureLoaded()
        return mutex.withLock { playStats }
    }

    suspend fun recordPlay(scraperId: String) {
        ensureLoaded()
        mutex.withLock {
            val prev = playStats[scraperId]
            playStats = playStats + (
                scraperId to PluginProviderPlayStat(
                    playCount = (prev?.playCount ?: 0) + 1,
                    lastPlayedAtMs = System.currentTimeMillis(),
                )
                )
            persistLocked()
        }
    }

    private fun scriptFileFor(scraperId: String): File =
        File(scriptsDir, "${PluginJsonParser.sha256Hex(scraperId)}.js")

    suspend fun saveScraperCode(scraperId: String, code: String) {
        withContext(Dispatchers.IO) {
            scriptsDir.mkdirs()
            val target = scriptFileFor(scraperId)
            val tmp = File(scriptsDir, "${target.name}.tmp")
            tmp.writeText(code, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(code, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    suspend fun getScraperCode(scraperId: String): String? = withContext(Dispatchers.IO) {
        val f = scriptFileFor(scraperId)
        if (!f.exists()) return@withContext null
        runCatching { f.readText(Charsets.UTF_8) }.getOrNull()
    }

    suspend fun deleteScraperCode(scraperId: String) {
        withContext(Dispatchers.IO) {
            runCatching { scriptFileFor(scraperId).delete() }
        }
    }
}
