package app.mythos.core.sources.contract

import app.mythos.core.model.MediaItem
import app.mythos.core.model.SourceProviderType
import app.mythos.core.model.StreamCandidate

/**
 * Neutral, bring-your-own-source contract implemented by Local, Jellyfin,
 * WebDAV, Direct URL, and sandboxed HTTP Addon Manifest adapters.
 */
interface MythosSourceAdapter {
    val providerId: String
    val providerName: String
    val providerType: SourceProviderType

    suspend fun healthCheck(): Result<Boolean>
    suspend fun browseCatalog(category: String = "all", page: Int = 1): Result<List<MediaItem>>
    suspend fun search(query: String): Result<List<MediaItem>>
    suspend fun resolveStreams(mediaId: String, episodeId: String? = null): Result<List<StreamCandidate>>
}
