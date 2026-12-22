package app.mythos.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
enum class CollectionSourceKind(val label: String) {
    ADDON_CATALOG("Addon Catalog"),
    TMDB_LIST("TMDB List"),
    TMDB_COLLECTION("TMDB Collection"),
    TMDB_GENRE_MOVIE("Movie Genre"),
    TMDB_GENRE_TV("Series Genre"),
}

@Serializable
data class CollectionFolderSource(
    val kind: CollectionSourceKind = CollectionSourceKind.ADDON_CATALOG,
    val addonId: String = "",
    val type: String = "",
    val catalogId: String = "",
    val genre: String? = null,
    val tmdbId: String = "",
    val label: String = "",
)

@Serializable
data class CollectionFolder(
    val id: String,
    val title: String,
    val coverImageUrl: String? = null,
    val coverEmoji: String? = null,
    val tileShape: PosterShape = PosterShape.SQUARE,
    val hideTitle: Boolean = false,
    val sources: List<CollectionFolderSource> = emptyList(),
)

@Serializable
data class HomeCollection(
    val id: String,
    val title: String,
    val pinToTop: Boolean = false,
    val folders: List<CollectionFolder> = emptyList(),
)

/**
 * Pure, deterministic helpers for Nuvio-style Home Collections and Folder Vaults.
 * Supports addon catalog sources (no API key needed) and optional BYO TMDB list/collection/genre IDs.
 */
object CollectionOrganizer {
    private val codec = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = false
    }

    private const val MAX_COLLECTIONS = 24
    private const val MAX_FOLDERS_PER_COLLECTION = 40
    private const val MAX_TITLE_LEN = 48

    fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(10)}"

    fun isValidCoverUrl(raw: String?): Boolean {
        val clean = raw?.trim().orEmpty()
        return clean.startsWith("http://", ignoreCase = true) ||
            clean.startsWith("https://", ignoreCase = true)
    }

    fun isValidSource(source: CollectionFolderSource): Boolean = when (source.kind) {
        CollectionSourceKind.ADDON_CATALOG ->
            source.addonId.isNotBlank() && source.type.isNotBlank() && source.catalogId.isNotBlank()
        CollectionSourceKind.TMDB_LIST,
        CollectionSourceKind.TMDB_COLLECTION,
        CollectionSourceKind.TMDB_GENRE_MOVIE,
        CollectionSourceKind.TMDB_GENRE_TV,
        -> source.tmdbId.isNotBlank() && source.tmdbId.all(Char::isDigit)
    }

    fun toCustomCatalogSpec(
        source: CollectionFolderSource,
        fallbackTitle: String,
    ): CustomCatalogSpec? {
        val kind = when (source.kind) {
            CollectionSourceKind.TMDB_LIST -> CustomCatalogKind.LIST
            CollectionSourceKind.TMDB_COLLECTION -> CustomCatalogKind.COLLECTION
            CollectionSourceKind.TMDB_GENRE_MOVIE -> CustomCatalogKind.GENRE_MOVIE
            CollectionSourceKind.TMDB_GENRE_TV -> CustomCatalogKind.GENRE_TV
            CollectionSourceKind.ADDON_CATALOG -> return null
        }
        val cleanId = source.tmdbId.trim()
        if (cleanId.isEmpty() || !cleanId.all(Char::isDigit)) return null
        return CustomCatalogSpec(
            id = "col_${kind.name.lowercase()}_$cleanId",
            name = source.label.trim().ifBlank { fallbackTitle.trim().ifBlank { kind.label } },
            kind = kind,
            tmdbId = cleanId,
        )
    }

    fun addCollection(
        existing: List<HomeCollection>,
        title: String,
        pinToTop: Boolean = false,
        id: String = newId("col"),
    ): List<HomeCollection> {
        val clean = title.trim().take(MAX_TITLE_LEN)
        if (clean.isEmpty() || existing.size >= MAX_COLLECTIONS) return existing
        return existing + HomeCollection(
            id = id,
            title = clean,
            pinToTop = pinToTop,
            folders = emptyList(),
        )
    }

    fun removeCollection(
        existing: List<HomeCollection>,
        collectionId: String,
    ): List<HomeCollection> = existing.filterNot { it.id == collectionId }

    fun togglePinToTop(
        existing: List<HomeCollection>,
        collectionId: String,
    ): List<HomeCollection> = existing.map { col ->
        if (col.id == collectionId) col.copy(pinToTop = !col.pinToTop) else col
    }

    fun moveCollection(
        existing: List<HomeCollection>,
        collectionId: String,
        delta: Int,
    ): List<HomeCollection> {
        val idx = existing.indexOfFirst { it.id == collectionId }
        val target = idx + delta
        if (idx < 0 || target !in existing.indices || idx == target) return existing
        return existing.toMutableList().apply {
            add(target, removeAt(idx))
        }
    }

    fun addFolder(
        existing: List<HomeCollection>,
        collectionId: String,
        folder: CollectionFolder,
    ): List<HomeCollection> {
        val cleanTitle = folder.title.trim().take(MAX_TITLE_LEN)
        val validSources = folder.sources.filter(::isValidSource).distinct()
        if (cleanTitle.isEmpty() || validSources.isEmpty()) return existing
        val normalized = folder.copy(
            id = folder.id.ifBlank { newId("fld") },
            title = cleanTitle,
            coverImageUrl = folder.coverImageUrl?.trim()?.takeIf(::isValidCoverUrl),
            coverEmoji = folder.coverEmoji?.trim()?.take(8)?.trimEnd(Char::isHighSurrogate)?.takeIf { it.isNotEmpty() },
            sources = validSources,
        )
        return existing.map { col ->
            if (col.id != collectionId || col.folders.size >= MAX_FOLDERS_PER_COLLECTION) {
                col
            } else {
                col.copy(folders = col.folders + normalized)
            }
        }
    }

    fun removeFolder(
        existing: List<HomeCollection>,
        collectionId: String,
        folderId: String,
    ): List<HomeCollection> = existing.map { col ->
        if (col.id == collectionId) col.copy(folders = col.folders.filterNot { it.id == folderId }) else col
    }

    fun moveFolder(
        existing: List<HomeCollection>,
        collectionId: String,
        folderId: String,
        delta: Int,
    ): List<HomeCollection> = existing.map { col ->
        if (col.id != collectionId) return@map col
        val idx = col.folders.indexOfFirst { it.id == folderId }
        val target = idx + delta
        if (idx < 0 || target !in col.folders.indices || idx == target) return@map col
        col.copy(
            folders = col.folders.toMutableList().apply {
                add(target, removeAt(idx))
            },
        )
    }

    fun findFolder(
        collections: List<HomeCollection>,
        collectionId: String,
        folderId: String,
    ): Pair<HomeCollection, CollectionFolder>? {
        val col = collections.firstOrNull { it.id == collectionId } ?: return null
        val folder = col.folders.firstOrNull { it.id == folderId } ?: return null
        return col to folder
    }

    fun sourceKey(source: CollectionFolderSource): String = when (source.kind) {
        CollectionSourceKind.ADDON_CATALOG ->
            "addon::${source.addonId}::${source.type}::${source.catalogId}::${source.genre.orEmpty()}"
        else -> "tmdb::${source.kind.name}::${source.tmdbId}"
    }

    fun encode(items: List<HomeCollection>): String =
        runCatching { codec.encodeToString(ListSerializer(HomeCollection.serializer()), items) }.getOrDefault("")

    fun decode(raw: String?): List<HomeCollection> {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return emptyList()
        return runCatching {
            codec.decodeFromString(ListSerializer(HomeCollection.serializer()), clean)
                .filter { it.id.isNotBlank() && it.title.isNotBlank() }
                .distinctBy { it.id }
                .map { col ->
                    col.copy(
                        folders = col.folders.filter { f ->
                            f.id.isNotBlank() && f.title.isNotBlank() && f.sources.any(::isValidSource)
                        }.distinctBy { it.id }.map { f ->
                            f.copy(sources = f.sources.filter(::isValidSource).distinct())
                        },
                    )
                }
        }.getOrDefault(emptyList())
    }
}
