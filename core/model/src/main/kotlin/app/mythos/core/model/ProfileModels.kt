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
data class AddonManifest(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val resources: List<String>,
    val types: List<String>,
    val catalogs: List<AddonCatalogSpec> = emptyList(),
)

@Serializable
data class AddonCatalogSpec(
    val id: String,
    val type: String,
    val name: String,
)
