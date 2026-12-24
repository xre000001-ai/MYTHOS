package app.mythos.core.sources.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseUpdateInfo(
    val tagName: String,
    val htmlUrl: String,
    val isPrerelease: Boolean,
    val isNewer: Boolean,
)

/**
 * Lightweight GitHub Releases checker honoring the user's Update Channel (STABLE vs BETA).
 */
object ReleaseUpdateChecker {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private const val API_URL = "https://api.github.com/repos/xre000001-ai/MYTHOS/releases?per_page=10"

    fun parseVersionParts(raw: String): List<Int> {
        val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')
        return clean.split('.').mapNotNull { it.toIntOrNull() }
    }

    /** Returns > 0 if candidate is newer than current, 0 if equal, < 0 if older. */
    fun compareVersions(candidate: String, current: String): Int {
        val a = parseVersionParts(candidate)
        val b = parseVersionParts(current)
        val n = maxOf(a.size, b.size)
        for (i in 0 until n) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        val candPre = candidate.contains('-')
        val curPre = current.contains('-')
        return when {
            candPre == curPre -> 0
            candPre -> -1
            else -> 1
        }
    }

    fun pickLatestRelease(
        rawJson: String,
        currentVersion: String,
        includePrereleases: Boolean,
    ): ReleaseUpdateInfo? {
        val arr = runCatching { json.parseToJsonElement(rawJson) as? JsonArray }.getOrNull() ?: return null
        val candidates = arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val draft = (obj["draft"] as? JsonPrimitive)?.booleanOrNull ?: false
            if (draft) return@mapNotNull null
            val pre = (obj["prerelease"] as? JsonPrimitive)?.booleanOrNull ?: false
            if (pre && !includePrereleases) return@mapNotNull null
            val tag = (obj["tag_name"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val url = (obj["html_url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            ReleaseUpdateInfo(
                tagName = tag,
                htmlUrl = url,
                isPrerelease = pre,
                isNewer = compareVersions(tag, currentVersion) > 0,
            )
        }
        return candidates.maxWithOrNull { x, y -> compareVersions(x.tagName, y.tagName) }
    }

    suspend fun checkLatest(
        currentVersion: String,
        includePrereleases: Boolean,
    ): Result<ReleaseUpdateInfo?> = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MYTHOS-Android/$currentVersion")
            }
            try {
                check(conn.responseCode in 200..299) { "GitHub HTTP ${conn.responseCode}" }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                Result.success(pickLatestRelease(body, currentVersion, includePrereleases))
            } finally {
                conn.disconnect()
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
