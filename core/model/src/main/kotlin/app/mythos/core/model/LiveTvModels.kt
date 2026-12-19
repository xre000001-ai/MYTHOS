package app.mythos.core.model

import kotlinx.serialization.Serializable

@Serializable
data class LiveChannel(
    val id: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val groupTitle: String = "General",
    val tvgId: String? = null,
    val tvgName: String? = null,
    val userAgent: String? = null,
    val referrer: String? = null,
    val sourceId: String,
    val number: Int = 0,
    val isFavorite: Boolean = false,
)

@Serializable
data class EpgProgram(
    val channelTvgId: String,
    val title: String,
    val description: String = "",
    val startEpochMs: Long,
    val endEpochMs: Long,
    val category: String? = null,
) {
    fun isLiveAt(nowMs: Long): Boolean = nowMs in startEpochMs until endEpochMs
    fun progressAt(nowMs: Long): Float {
        val total = (endEpochMs - startEpochMs).coerceAtLeast(1L)
        return ((nowMs - startEpochMs).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }
}

@Serializable
data class ParsedPlaylist(
    val channels: List<LiveChannel>,
    val epgUrls: List<String> = emptyList(),
)

@Serializable
sealed interface LiveSourceConfig {
    val id: String
    val label: String
    val enabled: Boolean

    @Serializable
    data class M3uPlaylist(
        override val id: String,
        override val label: String,
        val playlistUrl: String,
        val epgOverrideUrl: String? = null,
        override val enabled: Boolean = true,
    ) : LiveSourceConfig

    @Serializable
    data class XtreamServer(
        override val id: String,
        override val label: String,
        val serverUrl: String,
        val username: String,
        val password: String,
        override val enabled: Boolean = true,
    ) : LiveSourceConfig
}
