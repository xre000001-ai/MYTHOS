package app.mythos.core.model

import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(
    val id: String,
    val name: String,
    val avatarColorHex: Long,
    val isPrimary: Boolean = false,
    val pinHash: String? = null,
    val biometricEnabled: Boolean = false,
    val customBackdropUrl: String? = null,
)

@Serializable
data class WatchProgressRecord(
    val profileId: String,
    val mediaId: String,
    val episodeId: String? = null,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtEpochMs: Long,
    val isWatched: Boolean,
) {
    val fraction: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
}

@Serializable
data class TasteDnaSlice(
    val genre: String,
    val score: Float,
    val minutesWatched: Int,
)

@Serializable
data class ProfileInsights(
    val profileId: String,
    val totalMinutesWatched: Int,
    val completedTitles: Int,
    val savedCount: Int,
    val averageUserRating: Float,
    val currentStreakDays: Int,
    val tasteDna: List<TasteDnaSlice>,
)

@Serializable
enum class SourceProviderType {
    LOCAL_DEVICE,
    JELLYFIN,
    WEBDAV,
    DIRECT_URL,
    ADDON_MANIFEST,
    M3U_LIVE,
    XTREAM_LIVE,
}

@Serializable
data class SourceProviderConfig(
    val id: String,
    val type: SourceProviderType,
    val name: String,
    val baseUrl: String = "",
    val username: String? = null,
    val authTokenRef: String? = null,
    val isPinned: Boolean = false,
    val enabled: Boolean = true,
)

@Serializable
data class AddonResourceSpec(
    val name: String,
    val types: List<String> = emptyList(),
    val idPrefixes: List<String> = emptyList(),
)

@Serializable
data class AddonCatalogExtra(
    val name: String,
    val isRequired: Boolean = false,
    val options: List<String> = emptyList(),
    val defaultValue: String? = null,
)

@Serializable
data class AddonManifest(
    val id: String,
    val name: String,
    val version: String,
    val description: String = "",
    val logo: String? = null,
    val background: String? = null,
    val configurable: Boolean = false,
    val configurationRequired: Boolean = false,
    val isP2p: Boolean = false,
    val resources: List<String> = emptyList(),
    val resourceSpecs: List<AddonResourceSpec> = emptyList(),
    val types: List<String> = emptyList(),
    val idPrefixes: List<String> = emptyList(),
    val catalogs: List<AddonCatalogSpec> = emptyList(),
) {
    fun supportsResource(resourceName: String, type: String? = null, mediaId: String? = null): Boolean {
        val matchesName: (String) -> Boolean = { candidate ->
            candidate.equals(resourceName, true) ||
                (resourceName.equals("subtitles", true) && candidate.equals("subtitle", true))
        }
        if (resourceSpecs.isEmpty()) {
            if (resources.none(matchesName)) return false
            val typeOk = type == null || types.isEmpty() || types.any { it.equals(type, true) }
            val idOk = mediaId == null || idPrefixes.isEmpty() || idPrefixes.any { mediaId.startsWith(it, ignoreCase = true) }
            return typeOk && idOk
        }
        return resourceSpecs.any { spec ->
            if (!matchesName(spec.name)) return@any false
            val typeOk = type == null || spec.types.isEmpty() || spec.types.any { it.equals(type, true) }
            val prefixes = if (spec.idPrefixes.isNotEmpty()) spec.idPrefixes else idPrefixes
            val idOk = mediaId == null || prefixes.isEmpty() || prefixes.any { mediaId.startsWith(it, ignoreCase = true) }
            typeOk && idOk
        }
    }

    /**
     * True when the addon explicitly declares a matching `idPrefixes` entry for [resourceName]
     * (e.g. Cinemeta declaring `["tt"]` or TMDB declaring `["tmdb:"]`), distinguishing prefix-specific
     * metadata addons from catch-all addons that omit `idPrefixes` (e.g. Anime Kitsu).
     */
    fun hasExplicitPrefixMatch(resourceName: String, type: String? = null, mediaId: String): Boolean {
        val matchesName: (String) -> Boolean = { candidate ->
            candidate.equals(resourceName, true) ||
                (resourceName.equals("subtitles", true) && candidate.equals("subtitle", true))
        }
        if (resourceSpecs.isEmpty()) {
            if (resources.none(matchesName)) return false
            val typeOk = type == null || types.isEmpty() || types.any { it.equals(type, true) }
            return typeOk && idPrefixes.any { mediaId.startsWith(it, ignoreCase = true) }
        }
        return resourceSpecs.any { spec ->
            if (!matchesName(spec.name)) return@any false
            val typeOk = type == null || spec.types.isEmpty() || spec.types.any { it.equals(type, true) }
            val prefixes = if (spec.idPrefixes.isNotEmpty()) spec.idPrefixes else idPrefixes
            typeOk && prefixes.any { mediaId.startsWith(it, ignoreCase = true) }
        }
    }
}

@Serializable
data class AddonCatalogSpec(
    val id: String,
    val type: String,
    val name: String = id,
    val extra: List<AddonCatalogExtra> = emptyList(),
    val showInHome: Boolean? = null,
) {
    fun requiresExtra(): Boolean = extra.any { it.isRequired }
    fun requiresNonGenreExtra(): Boolean = extra.any { it.isRequired && !it.name.equals("genre", true) }
    fun requiresGenreOnly(): Boolean = requiresExtra() && !requiresNonGenreExtra()
    /** Matches official NuvioTV `isSearchOnlyCatalog()`: search-required catalogs never appear on Home. */
    fun isSearchOnlyCatalog(): Boolean = extra.any { it.name.trim().equals("search", true) && it.isRequired }
    /** Matches official NuvioTV `hasRequiredExtraWithoutDefault()`. */
    fun hasRequiredExtraWithoutDefault(): Boolean = extra.any { ex ->
        if (!ex.isRequired) return@any false
        val name = ex.name.trim().lowercase()
        if (name == "search" || name == "skip") return@any true
        ex.defaultValue.isNullOrBlank()
    }
    /** Matches official NuvioMobile `requiredGenreDefault()`: allows required-genre catalogs with a manifest default onto Home. */
    fun requiredGenreDefault(): String? {
        if (!requiresGenreOnly()) return null
        val candidates = extra.filter {
            it.name.equals("genre", true) && !it.defaultValue.isNullOrBlank()
        }
        return (candidates.firstOrNull { it.isRequired } ?: candidates.firstOrNull())
            ?.defaultValue
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }
    /** Matches official NuvioTV `requiredExtraDefaults()`: returns manifest defaults for all required extras except `search`/`skip`. */
    fun requiredExtraDefaults(): Map<String, String> = extra
        .mapNotNull { ex ->
            val name = ex.name.trim()
            val value = ex.defaultValue?.trim()
            if (
                ex.isRequired &&
                !name.equals("search", true) &&
                !name.equals("skip", true) &&
                !value.isNullOrEmpty()
            ) {
                name to value
            } else {
                null
            }
        }
        .toMap()
    /** Matches official NuvioTV `isHomeRequestEligible()`. */
    fun canShowInHome(): Boolean {
        if (isSearchOnlyCatalog()) return false
        if (showInHome == true) return true
        if (showInHome == false) return false
        return !hasRequiredExtraWithoutDefault()
    }
    fun supportsSearch(): Boolean = extra.any { it.name.equals("search", true) }
    fun genreExtra(): AddonCatalogExtra? = extra.firstOrNull { it.name.equals("genre", true) }
    fun supportsGenre(): Boolean = genreExtra() != null
    fun genreOptions(): List<String> = genreExtra()?.options
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?.distinctBy { it.lowercase() }
        .orEmpty()
}
