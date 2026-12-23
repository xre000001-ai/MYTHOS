package app.mythos.core.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.util.UUID

data class CollectionParseResult(
    val collections: List<MythosCollectionSpec>,
    val skippedTraktCount: Int = 0,
) {
    val folderCount: Int get() = collections.sumOf { it.folders.size }
    val sourceCount: Int get() = collections.sumOf { col ->
        col.folders.sumOf { f -> f.resolvedAddonSources().size + f.tmdbSources.size }
    }
}

data class NuvioTmdbPreset(
    val label: String,
    val source: MythosCollectionTmdbSource,
)

data class CollectionFolderMedia(
    val imageUrl: String? = null,
    val fallbackUrl: String? = null,
    val isAnimated: Boolean = false,
    val videoUrl: String? = null,
    val titleLogoUrl: String? = null,
)

/**
 * Pure-Kotlin 1:1 NuvioMobile-Enhanced collection codec, URL/ID parser,
 * catalog matcher, TMDB Discover query builder, and preset catalog.
 *
 * Fully unit-testable on JVM without Android dependencies.
 */
object NuvioCollectionCodec {

    private val VIDEO_EXTENSIONS = setOf(".mp4", ".webm", ".mov", ".m3u8", ".mkv")
    private val RPDB_HOSTS = setOf("ratingposterdb.com", "aioratings.com", "top-posters.com", "btttr.cc")

    /**
     * Exact NuvioMobile-Enhanced `.gifv` -> `.gif` normalization preserving query/fragment.
     */
    fun normalizePlayableGifUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val path = trimmed.substringBefore('?').substringBefore('#')
        return if (path.endsWith(".gifv", ignoreCase = true)) {
            path.dropLast(1) + trimmed.removePrefix(path)
        } else {
            trimmed
        }
    }

    fun isVideoArtworkUrl(raw: String?): Boolean {
        val path = raw?.trim()?.substringBefore('?')?.substringBefore('#')?.lowercase().orEmpty()
        if (path.isEmpty()) return false
        return VIDEO_EXTENSIONS.any { path.endsWith(it) }
    }

    fun isAnimatedArtworkUrl(raw: String?): Boolean {
        val clean = raw?.trim()?.lowercase().orEmpty()
        if (clean.isEmpty() || isVideoArtworkUrl(clean)) return false
        val path = clean.substringBefore('?').substringBefore('#')
        if (path.endsWith(".gif") || path.endsWith(".gifv") || path.endsWith(".apng")) return true
        if (path.endsWith(".webp") && ("giphy" in clean || "tenor" in clean || "animated" in clean)) return true
        return "media.giphy.com" in clean || "media.tenor.com" in clean || "c.tenor.com" in clean
    }

    /**
     * Resolves the card artwork for a collection folder on Home:
     * 1. `folder.focusGifUrl` (when `focusGifEnabled`, normalized `.gifv` -> `.gif`)
     * 2. `collection.coverGifUrl` (when `showGifWhenConfigured`, normalized `.gifv` -> `.gif`)
     * 3. `folder.coverImageUrl`
     * 4. `collection.coverImageUrl`
     * Video URLs (`.mp4`/`.webm`/`.m3u8`) are returned via `videoUrl` so Home cards never spawn
     * dozens of ExoPlayers inside a LazyRow while still exposing fallback cover artwork cleanly.
     */
    fun resolveFolderCardMedia(
        collection: MythosCollectionSpec,
        folder: MythosCollectionFolder,
    ): CollectionFolderMedia {
        val staticFallback = listOf(
            folder.coverImageUrl,
            folder.heroBackdropUrl,
            collection.coverImageUrl,
            collection.backdropImageUrl,
        ).firstOrNull { it.isNotBlank() && !isVideoArtworkUrl(it) }?.trim()

        val rawMotion = when {
            folder.focusGifEnabled && folder.focusGifUrl.isNotBlank() -> folder.focusGifUrl.trim()
            collection.showGifWhenConfigured && collection.coverGifUrl.isNotBlank() -> collection.coverGifUrl.trim()
            else -> ""
        }
        val explicitVideo = folder.heroVideoUrl.trim().takeIf { it.isNotBlank() && isVideoArtworkUrl(it) }
        val motionVideo = rawMotion.takeIf { it.isNotBlank() && isVideoArtworkUrl(it) }
        val motionNormalized = if (rawMotion.isNotBlank() && motionVideo == null) {
            normalizePlayableGifUrl(rawMotion)
        } else {
            ""
        }
        val chosenImage = motionNormalized.takeIf { it.isNotBlank() } ?: staticFallback
        val isAnim = motionNormalized.isNotBlank() || isAnimatedArtworkUrl(chosenImage)
        return CollectionFolderMedia(
            imageUrl = chosenImage,
            fallbackUrl = staticFallback?.takeIf { it != chosenImage },
            isAnimated = isAnim,
            videoUrl = explicitVideo ?: motionVideo,
            titleLogoUrl = folder.titleLogoUrl.trim().takeIf { it.isNotBlank() },
        )
    }

    /**
     * Resolves hero header artwork for `CollectionFolderScreen`:
     * Matches NuvioMobile-Enhanced (`FolderDetailScreen.kt`):
     * - Home card plays `focusGifUrl` (animated GIF/WebP), while clicking into the folder
     *   shows the crisp static top image (`heroBackdropUrl` -> `coverImageUrl` -> collection backdrop/cover).
     * - `heroVideoUrl` (MP4/WebM/M3U8) plays looping muted video when explicitly configured.
     * - `focusGifUrl` is only used on the folder hero as a last resort when no static image exists.
     */
    fun resolveFolderHeroMedia(
        collection: MythosCollectionSpec,
        folder: MythosCollectionFolder,
    ): CollectionFolderMedia {
        val staticBackdrop = listOf(
            folder.heroBackdropUrl,
            folder.coverImageUrl,
            collection.backdropImageUrl,
            collection.coverImageUrl,
        ).firstOrNull { it.isNotBlank() && !isVideoArtworkUrl(it) }?.trim()

        val cardMedia = resolveFolderCardMedia(collection, folder)
        val explicitHeroVideo = folder.heroVideoUrl.trim().takeIf { it.isNotBlank() && isVideoArtworkUrl(it) }
            ?: folder.heroBackdropUrl.trim().takeIf { isVideoArtworkUrl(it) }
            ?: collection.backdropImageUrl.trim().takeIf { isVideoArtworkUrl(it) }
        val explicitAnimatedHero = folder.heroBackdropUrl.trim().takeIf {
            it.isNotBlank() && isAnimatedArtworkUrl(it)
        }?.let(::normalizePlayableGifUrl)
        val lastResortGif = if (staticBackdrop == null && cardMedia.isAnimated) cardMedia.imageUrl else null
        val chosenImage = explicitAnimatedHero ?: staticBackdrop ?: lastResortGif
        val chosenAnimated = explicitAnimatedHero != null || (staticBackdrop == null && lastResortGif != null)
        return CollectionFolderMedia(
            imageUrl = chosenImage,
            fallbackUrl = staticBackdrop?.takeIf { it != chosenImage },
            isAnimated = chosenAnimated,
            videoUrl = explicitHeroVideo,
            titleLogoUrl = folder.titleLogoUrl.trim().takeIf { it.isNotBlank() },
        )
    }

    /**
     * Resolves custom poster templates (e.g. RPDB) with placeholder substitution matching
     * NuvioMobile-Enhanced `CustomPosterUrlResolver`.
     */
    fun resolveCustomPosterUrl(
        template: String,
        mediaId: String,
        imdbId: String? = null,
        kind: MediaKind = MediaKind.MOVIE,
        isLandscape: Boolean = false,
        isSquare: Boolean = false,
    ): String? {
        val raw = template.trim()
        if (raw.isEmpty() || (!raw.startsWith("https://", true) && !raw.startsWith("http://", true))) {
            return null
        }
        val cleanId = mediaId.trim()
        val cleanImdb = imdbId?.trim()?.takeIf { it.startsWith("tt", true) }
            ?: cleanId.takeIf { it.startsWith("tt", true) }
        val tmdbNum = when {
            cleanId.startsWith("tmdb:", true) -> cleanId.substringAfter(":").substringBefore(":").takeIf { it.all(Char::isDigit) && it.isNotEmpty() }
            cleanId.all(Char::isDigit) && cleanId.isNotEmpty() -> cleanId
            else -> null
        }
        val tvdbNum = cleanId.takeIf { it.startsWith("tvdb:", true) }?.substringAfter(":")?.substringBefore(":")
        val kitsuNum = cleanId.takeIf { it.startsWith("kitsu:", true) }?.substringAfter(":")?.substringBefore(":")
        val anilistNum = cleanId.takeIf { it.startsWith("anilist:", true) }?.substringAfter(":")?.substringBefore(":")
        val malNum = cleanId.takeIf { it.startsWith("mal:", true) }?.substringAfter(":")?.substringBefore(":")
        val typeStr = if (kind == MediaKind.SERIES || kind == MediaKind.ANIME) "series" else "movie"
        val shapeStr = when {
            isLandscape -> "landscape"
            isSquare -> "square"
            else -> "poster"
        }
        val idType = when {
            cleanImdb != null -> "imdb"
            tmdbNum != null -> "tmdb"
            tvdbNum != null -> "tvdb"
            kitsuNum != null -> "kitsu"
            anilistNum != null -> "anilist"
            malNum != null -> "mal"
            else -> "imdb"
        }
        val typedId = when {
            cleanImdb != null -> cleanImdb
            tmdbNum != null -> "$typeStr-$tmdbNum"
            tvdbNum != null -> "$typeStr-$tvdbNum"
            else -> cleanId
        }
        val lowerTemplate = raw.lowercase()
        val isRpdbFamily = RPDB_HOSTS.any { it in lowerTemplate }
        val primaryId = when {
            "{imdb_id}" in lowerTemplate && cleanImdb != null -> cleanImdb
            isRpdbFamily -> cleanImdb ?: tmdbNum?.let { "$typeStr-$it" } ?: tvdbNum?.let { "$typeStr-$it" }
            else -> cleanImdb ?: tmdbNum ?: cleanId.takeIf { it.isNotEmpty() }
        }
        val map = mapOf(
            "id" to (if (isRpdbFamily) (cleanImdb ?: typedId) else cleanId.ifBlank { cleanImdb }),
            "imdb_id" to cleanImdb,
            "tmdb_id" to tmdbNum,
            "tvdb_id" to tvdbNum,
            "kitsu_id" to kitsuNum,
            "anilist_id" to anilistNum,
            "mal_id" to malNum,
            "id_type" to idType,
            "typed_id" to typedId,
            "type" to typeStr,
            "shape" to shapeStr,
        )
        var unresolved = false
        val placeholderRegex = Regex("""\{([a-z0-9_|]+)(\?)?\}""", RegexOption.IGNORE_CASE)
        val result = placeholderRegex.replace(raw) { match ->
            val names = match.groupValues[1].lowercase().split('|')
            val optional = match.groupValues[2] == "?"
            val found = names.firstNotNullOfOrNull { key ->
                map[key]?.takeIf { it.isNotBlank() }
            }
            if (found != null) {
                found
            } else if (optional) {
                ""
            } else {
                unresolved = true
                ""
            }
        }
        if (unresolved) return null
        if (!result.contains('{') && result != raw) {
            // Avoid returning malformed URLs like "/imdb/poster-default/.jpg"
            return result.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
        }
        return if (primaryId.isNullOrBlank()) null else raw.takeIf { it != raw }
    }

    private val prettyJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val compactJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        prettyPrint = false
        encodeDefaults = true
    }

    /**
     * Exact NuvioMobile-Enhanced TMDB ID parser supporting numeric IDs and full TMDB URLs.
     */
    fun parseTmdbId(input: String): Int? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        trimmed.toIntOrNull()?.let { return it }
        return Regex("""(?:list|collection|company|network|person)/(\d+)""")
            .find(trimmed)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
            ?: Regex("""[?&]id=(\d+)""")
                .find(trimmed)
                ?.groupValues
                ?.getOrNull(1)
                ?.toIntOrNull()
    }

    /**
     * Exact NuvioMobile-Enhanced `TmdbCollectionSourceType` string name.
     */
    fun CollectionTmdbSourceType.toNuvioName(): String = when (this) {
        CollectionTmdbSourceType.PUBLIC_LIST -> "LIST"
        CollectionTmdbSourceType.COLLECTION -> "COLLECTION"
        CollectionTmdbSourceType.PRODUCTION -> "COMPANY"
        CollectionTmdbSourceType.NETWORK -> "NETWORK"
        CollectionTmdbSourceType.CUSTOM -> "DISCOVER"
        CollectionTmdbSourceType.PERSON -> "PERSON"
        CollectionTmdbSourceType.DIRECTOR -> "DIRECTOR"
    }

    fun CollectionTileShape.toNuvioShape(): String = when (this) {
        CollectionTileShape.POSTER -> "poster"
        CollectionTileShape.SQUARE -> "square"
        CollectionTileShape.WIDE -> "landscape"
    }

    fun CollectionViewMode.toNuvioViewMode(): String = when (this) {
        CollectionViewMode.TABS -> "TABBED_GRID"
        CollectionViewMode.ROWS -> "ROWS"
        CollectionViewMode.FOLLOW_LAYOUT -> "FOLLOW_LAYOUT"
    }

    fun parseTmdbSourceType(raw: String?): CollectionTmdbSourceType {
        val norm = raw.orEmpty().trim().uppercase().replace("-", "_").replace(" ", "_")
        return CollectionTmdbSourceType.entries.firstOrNull { it.name == norm }
            ?: when (norm) {
                "LIST", "PUBLIC_LIST" -> CollectionTmdbSourceType.PUBLIC_LIST
                "COLLECTION" -> CollectionTmdbSourceType.COLLECTION
                "COMPANY", "PRODUCTION" -> CollectionTmdbSourceType.PRODUCTION
                "NETWORK" -> CollectionTmdbSourceType.NETWORK
                "DISCOVER", "CUSTOM" -> CollectionTmdbSourceType.CUSTOM
                "DIRECTOR" -> CollectionTmdbSourceType.DIRECTOR
                "PERSON", "ACTOR" -> CollectionTmdbSourceType.PERSON
                else -> when {
                    "LIST" in norm -> CollectionTmdbSourceType.PUBLIC_LIST
                    "COMP" in norm || "PROD" in norm -> CollectionTmdbSourceType.PRODUCTION
                    "NET" in norm -> CollectionTmdbSourceType.NETWORK
                    "COL" in norm -> CollectionTmdbSourceType.COLLECTION
                    "DIR" in norm -> CollectionTmdbSourceType.DIRECTOR
                    "PERS" in norm || "ACTOR" in norm -> CollectionTmdbSourceType.PERSON
                    else -> CollectionTmdbSourceType.CUSTOM
                }
            }
    }

    /**
     * Parses NuvioMobile-Enhanced JSON arrays, single collection objects,
     * `{ "collections": [...] }` wrappers, AND legacy MYTHOS collection JSON.
     */
    fun parseWithStats(raw: String): Result<CollectionParseResult> = runCatching {
        val trimmed = raw.trim().removePrefix("\uFEFF")
        require(trimmed.isNotEmpty()) { "JSON text is empty." }

        val element = compactJson.parseToJsonElement(trimmed)
        val rawObjects: List<JsonObject> = when (element) {
            is JsonArray -> element.mapNotNull { it as? JsonObject }
            is JsonObject -> {
                val wrapped = element["collections"]
                when (wrapped) {
                    is JsonArray -> wrapped.mapNotNull { it as? JsonObject }
                    is JsonObject -> listOf(wrapped)
                    else -> listOf(element)
                }
            }
            else -> error("Expected a JSON array or object of collections.")
        }
        require(rawObjects.isNotEmpty()) { "No collection objects found in JSON." }

        var skippedTrakt = 0
        val seenColIds = mutableSetOf<String>()
        val collections = rawObjects.mapIndexedNotNull { colIdx, obj ->
            val name = obj.str("title", "name").orEmpty().trim()
            val vMode = parseViewMode(obj.str("viewMode"))
            val cShape = parseTileShape(obj.str("tileShape", "shape", "posterShape"))
            val pinTop = obj.bool("pinToTop") ?: obj.bool("pinAboveCatalogs") ?: false
            val seenFolderIds = mutableSetOf<String>()
            val foldersArr = obj["folders"] as? JsonArray
            val parsedFolders = foldersArr?.mapIndexedNotNull { fIdx, fEl ->
                val fObj = fEl as? JsonObject ?: return@mapIndexedNotNull null
                val fTitle = fObj.str("title", "name").orEmpty().trim().ifBlank { "Folder ${fIdx + 1}" }
                val addonSources = mutableListOf<MythosCollectionAddonSource>()
                val tmdbSources = mutableListOf<MythosCollectionTmdbSource>()

                // 1. NuvioMobile-Enhanced unified `sources` array
                (fObj["sources"] as? JsonArray)?.forEach { sEl ->
                    val sObj = sEl as? JsonObject ?: return@forEach
                    val provider = sObj.str("provider").orEmpty().trim().lowercase()
                    when {
                        provider == "trakt" || sObj.hasNonNull("traktListId") -> {
                            skippedTrakt++
                        }
                        provider == "tmdb" || sObj.hasNonNull("tmdbSourceType") || sObj.hasNonNull("tmdbId") -> {
                            parseTmdbSourceObject(sObj)?.let { tmdbSources += it }
                        }
                        else -> {
                            parseAddonSourceObject(sObj)?.let { addonSources += it }
                        }
                    }
                }

                // 2. NuvioMobile-Enhanced legacy `catalogSources` array
                (fObj["catalogSources"] as? JsonArray)?.forEach { e ->
                    when (e) {
                        is JsonPrimitive -> e.contentOrNull?.let(::parseCatalogKeyString)?.let { addonSources += it }
                        is JsonObject -> parseAddonSourceObject(e)?.let { addonSources += it }
                        else -> Unit
                    }
                }

                // 3. MYTHOS legacy `catalogKeys` array
                (fObj["catalogKeys"] as? JsonArray)?.forEach { e ->
                    (e as? JsonPrimitive)?.contentOrNull?.let(::parseCatalogKeyString)?.let { addonSources += it }
                }

                // 4. MYTHOS legacy `tmdbSources` array
                (fObj["tmdbSources"] as? JsonArray)?.forEach { tEl ->
                    val tObj = tEl as? JsonObject ?: return@forEach
                    parseTmdbSourceObject(tObj)?.let { tmdbSources += it }
                }

                val mergedAddon = LinkedHashMap<String, MythosCollectionAddonSource>()
                addonSources.forEach { src ->
                    val key = "${src.addonId.lowercase()}|${src.type.lowercase()}|${src.catalogId.lowercase()}"
                    val existing = mergedAddon[key]
                    if (existing == null) {
                        mergedAddon[key] = src
                    } else if (existing.genre.isNullOrBlank() && !src.genre.isNullOrBlank()) {
                        mergedAddon[key] = existing.copy(genre = src.genre)
                    }
                }
                val dedupAddon = mergedAddon.values.toList()
                val dedupTmdb = tmdbSources.distinctBy { "${it.type.name}|${it.value}|${it.mediaType}|${it.sortBy}|${it.filters.hashCode()}" }

                var fid = fObj.str("id").orEmpty().trim().ifBlank { UUID.randomUUID().toString() }
                if (!seenFolderIds.add(fid)) fid = "${fid}_$fIdx"

                val rawFShape = fObj.str("tileShape", "shape", "posterShape")
                val fShape = if (rawFShape.isNullOrBlank()) cShape else parseTileShape(rawFShape)
                MythosCollectionFolder(
                    id = fid,
                    name = fTitle,
                    tileShape = fShape,
                    hideTitle = fObj.bool("hideTitle") ?: false,
                    coverEmoji = fObj.str("coverEmoji", "emoji").orEmpty().trim(),
                    coverImageUrl = fObj.str("coverImageUrl", "coverImage", "imageUrl", "backdropUrl").orEmpty().trim(),
                    focusGifUrl = fObj.str("focusGifUrl", "gifUrl").orEmpty().trim(),
                    focusGifEnabled = fObj.bool("focusGifEnabled") ?: true,
                    heroBackdropUrl = fObj.str("heroBackdropUrl").orEmpty().trim(),
                    heroVideoUrl = fObj.str("heroVideoUrl", "videoUrl", "hero_video_url").orEmpty().trim(),
                    titleLogoUrl = fObj.str("titleLogoUrl").orEmpty().trim(),
                    catalogKeys = dedupAddon.map {
                        if (it.addonId.isNotBlank() && it.type.isNotBlank()) {
                            "${it.addonId}::${it.type.lowercase()}::${it.catalogId}"
                        } else {
                            it.catalogId
                        }
                    }.distinct(),
                    addonSources = dedupAddon,
                    tmdbSources = dedupTmdb,
                )
            }.orEmpty()

            if (name.isBlank() && parsedFolders.isEmpty()) return@mapIndexedNotNull null

            var cid = obj.str("id").orEmpty().trim().ifBlank { UUID.randomUUID().toString() }
            if (!seenColIds.add(cid)) cid = "${cid}_$colIdx"

            MythosCollectionSpec(
                id = cid,
                name = name.ifBlank { "Imported Collection" },
                viewMode = vMode,
                tileShape = cShape,
                showAllTab = obj.bool("showAllTab") ?: true,
                pinAboveCatalogs = pinTop,
                hideTitle = obj.bool("hideTitle") ?: false,
                focusGlowEnabled = obj.bool("focusGlowEnabled") ?: true,
                coverEmoji = obj.str("coverEmoji", "emoji").orEmpty().trim(),
                coverImageUrl = obj.str("coverImageUrl", "coverImage", "imageUrl").orEmpty().trim(),
                backdropImageUrl = obj.str("backdropImageUrl", "backdropUrl").orEmpty().trim(),
                coverGifUrl = obj.str("coverGifUrl", "gifUrl").orEmpty().trim(),
                showGifWhenConfigured = obj.bool("showGifWhenConfigured") ?: false,
                genreFilter = obj.str("genreFilter", "genre").orEmpty().trim(),
                folders = parsedFolders,
            )
        }

        require(collections.isNotEmpty()) {
            "No valid collections found (expected \"title\" or \"name\" and optional \"folders\")."
        }
        CollectionParseResult(collections = collections, skippedTraktCount = skippedTrakt)
    }

    fun parse(raw: String): Result<List<MythosCollectionSpec>> =
        parseWithStats(raw).map { it.collections }

    /**
     * Exports collections in exact NuvioMobile-Enhanced JSON format (100% round-trip compatible).
     */
    fun exportToNuvioJson(
        collections: List<MythosCollectionSpec>,
        pretty: Boolean = true,
    ): String {
        val arr = buildJsonArray {
            collections.forEach { col ->
                add(
                    buildJsonObject {
                        put("id", col.id)
                        put("title", col.name)
                        if (col.backdropImageUrl.isNotBlank()) {
                            put("backdropImageUrl", col.backdropImageUrl)
                        }
                        if (col.coverImageUrl.isNotBlank()) put("coverImageUrl", col.coverImageUrl)
                        if (col.coverGifUrl.isNotBlank()) put("coverGifUrl", col.coverGifUrl)
                        if (col.showGifWhenConfigured) put("showGifWhenConfigured", true)
                        if (col.coverEmoji.isNotBlank()) put("coverEmoji", col.coverEmoji)
                        if (col.hideTitle) put("hideTitle", true)
                        if (col.tileShape != CollectionTileShape.POSTER) put("tileShape", col.tileShape.toNuvioShape())
                        if (col.genreFilter.isNotBlank()) put("genreFilter", col.genreFilter)
                        put("pinToTop", col.pinAboveCatalogs)
                        put("viewMode", col.viewMode.toNuvioViewMode())
                        put("showAllTab", col.showAllTab)
                        put("focusGlowEnabled", col.focusGlowEnabled)
                        put(
                            "folders",
                            buildJsonArray {
                                col.folders.forEach { folder ->
                                    val addonList = folder.resolvedAddonSources()
                                    add(
                                        buildJsonObject {
                                            put("id", folder.id)
                                            put("title", folder.name)
                                            if (folder.coverImageUrl.isNotBlank()) put("coverImageUrl", folder.coverImageUrl)
                                            if (folder.focusGifUrl.isNotBlank()) put("focusGifUrl", folder.focusGifUrl)
                                            put("focusGifEnabled", folder.focusGifEnabled)
                                            if (folder.coverEmoji.isNotBlank()) put("coverEmoji", folder.coverEmoji)
                                            put("tileShape", folder.tileShape.toNuvioShape())
                                            put("hideTitle", folder.hideTitle)
                                            if (folder.heroBackdropUrl.isNotBlank()) put("heroBackdropUrl", folder.heroBackdropUrl)
                                            if (folder.heroVideoUrl.isNotBlank()) put("heroVideoUrl", folder.heroVideoUrl)
                                            if (folder.titleLogoUrl.isNotBlank()) put("titleLogoUrl", folder.titleLogoUrl)
                                            put(
                                                "sources",
                                                buildJsonArray {
                                                    addonList.forEach { src ->
                                                        add(
                                                            buildJsonObject {
                                                                put("provider", "addon")
                                                                put("addonId", src.addonId)
                                                                put("type", src.type)
                                                                put("catalogId", src.catalogId)
                                                                src.genre?.takeIf { it.isNotBlank() }?.let { put("genre", it) }
                                                            },
                                                        )
                                                    }
                                                    folder.tmdbSources.forEach { src ->
                                                        add(
                                                            buildJsonObject {
                                                                put("provider", "tmdb")
                                                                put("tmdbSourceType", src.type.toNuvioName())
                                                                if (src.title.isNotBlank()) put("title", src.title)
                                                                parseTmdbId(src.value)?.let { put("tmdbId", it) }
                                                                if (src.mediaType.isNotBlank()) put("mediaType", src.mediaType)
                                                                if (src.sortBy.isNotBlank()) put("sortBy", src.sortBy)
                                                                if (src.sortHow.isNotBlank()) put("sortHow", src.sortHow)
                                                                src.filters?.let { f ->
                                                                    val fObj = encodeFilters(f)
                                                                    if (fObj.isNotEmpty()) put("filters", fObj)
                                                                }
                                                            },
                                                        )
                                                    }
                                                },
                                            )
                                            put(
                                                "catalogSources",
                                                buildJsonArray {
                                                    addonList.forEach { src ->
                                                        add(
                                                            buildJsonObject {
                                                                put("addonId", src.addonId)
                                                                put("type", src.type)
                                                                put("catalogId", src.catalogId)
                                                                src.genre?.takeIf { it.isNotBlank() }?.let { put("genre", it) }
                                                            },
                                                        )
                                                    }
                                                },
                                            )
                                        },
                                    )
                                }
                            },
                        )
                    },
                )
            }
        }
        val codec = if (pretty) prettyJson else compactJson
        return codec.encodeToString(JsonArray.serializer(), arr)
    }

    /**
     * Exact NuvioMobile-Enhanced `CollectionCatalogResolver`:
     * matches `manifestId` first, then `addonId`, then `catalogId` (including `substringBefore(",")`) + `type`.
     */
    fun matchCatalogRef(source: MythosCollectionAddonSource, refs: List<CatalogRef>): CatalogRef? {
        val wantAddon = source.addonId.trim()
        val wantType = source.type.trim()
        val wantCat = source.catalogId.trim()
        if (wantCat.isEmpty()) return null
        val wantCatBase = wantCat.substringBefore(",")

        fun List<CatalogRef>.findCat(): CatalogRef? {
            if (wantType.isNotEmpty()) {
                firstOrNull { it.catalogId.equals(wantCat, true) && it.type.equals(wantType, true) }?.let { return it }
                firstOrNull { it.catalogId.equals(wantCatBase, true) && it.type.equals(wantType, true) }?.let { return it }
            }
            return firstOrNull { it.catalogId.equals(wantCat, true) }
                ?: firstOrNull { it.catalogId.equals(wantCatBase, true) }
        }

        if (wantAddon.isNotEmpty()) {
            val byManifest = refs.filter { it.manifestId.isNotBlank() && it.manifestId.equals(wantAddon, true) }
            byManifest.findCat()?.let { return it }
            val byInstance = refs.filter { it.addonId.equals(wantAddon, true) }
            byInstance.findCat()?.let { return it }
        }

        return refs.findCat()
    }

    /**
     * Exact NuvioMobile-Enhanced `TmdbCollectionSourceResolver.buildDiscoverQuery`.
     */
    fun buildDiscoverParams(
        source: MythosCollectionTmdbSource,
        mediaType: String,
        language: String = "en-US",
        page: Int = 1,
    ): Map<String, String> {
        val isTv = source.type == CollectionTmdbSourceType.NETWORK ||
            mediaType.equals("tv", true) ||
            mediaType.equals("series", true)
        val sort = normalizeDiscoverSort(source.sortBy, isTv)
        val f = source.filters ?: TmdbCollectionFilters()
        val parsedId = parseTmdbId(source.value)?.toString()
        val companyId = parsedId.takeIf { source.type == CollectionTmdbSourceType.PRODUCTION }
        val networkId = parsedId.takeIf { source.type == CollectionTmdbSourceType.NETWORK }
        val customGenreId = source.value.trim().takeIf {
            source.type == CollectionTmdbSourceType.CUSTOM && it.isNotBlank() && it.all { c -> c.isDigit() || c == ',' }
        }

        return buildMap {
            if (language.isNotBlank()) put("language", language)
            put("page", page.coerceAtLeast(1).toString())
            put("sort_by", sort)
            fun putIf(k: String, v: String?) {
                if (!v.isNullOrBlank()) put(k, v.trim())
            }
            putIf("with_companies", companyId ?: f.withCompanies)
            putIf("without_companies", f.withoutCompanies)
            putIf("with_networks", networkId ?: f.withNetworks)
            putIf("with_genres", f.withGenres ?: customGenreId)
            putIf("without_genres", f.withoutGenres)
            putIf("vote_count.gte", f.voteCountGte?.toString())
            putIf("vote_average.gte", f.voteAverageGte?.toString())
            putIf("vote_average.lte", f.voteAverageLte?.toString())
            putIf("with_original_language", f.withOriginalLanguage)
            putIf("with_origin_country", f.withOriginCountry)
            putIf("with_keywords", f.withKeywords)
            putIf("without_keywords", f.withoutKeywords)
            val withWp = f.withWatchProviders?.takeIf { it.isNotBlank() }
            val withoutWp = f.withoutWatchProviders?.takeIf { it.isNotBlank() }
            if (withWp != null || withoutWp != null) {
                putIf("with_watch_providers", withWp)
                putIf("without_watch_providers", withoutWp)
                put("watch_region", f.watchRegion?.takeIf { it.isNotBlank() } ?: "US")
                if (withWp != null) {
                    put("with_watch_monetization_types", "flatrate|free|ads|rent|buy")
                }
            }
            if (isTv) {
                putIf("first_air_date_year", f.year?.toString())
                putIf("first_air_date.gte", f.releaseDateGte)
                putIf("first_air_date.lte", f.releaseDateLte)
            } else {
                putIf("year", f.year?.toString())
                putIf("primary_release_date.gte", f.releaseDateGte)
                putIf("primary_release_date.lte", f.releaseDateLte)
            }
        }
    }

    /**
     * Exact 11 NuvioMobile-Enhanced TMDB presets (`TmdbCollectionSourceResolver.presets()`).
     */
    fun tmdbPresets(): List<NuvioTmdbPreset> = listOf(
        NuvioTmdbPreset("Marvel Studios", MythosCollectionTmdbSource("preset_company_420", CollectionTmdbSourceType.PRODUCTION, "420", "Marvel Studios", mediaType = "movie", sortBy = "popularity.desc")),
        NuvioTmdbPreset("Walt Disney Pictures", MythosCollectionTmdbSource("preset_company_2", CollectionTmdbSourceType.PRODUCTION, "2", "Walt Disney Pictures", mediaType = "movie", sortBy = "popularity.desc")),
        NuvioTmdbPreset("Pixar", MythosCollectionTmdbSource("preset_company_3", CollectionTmdbSourceType.PRODUCTION, "3", "Pixar", mediaType = "movie", sortBy = "popularity.desc")),
        NuvioTmdbPreset("Lucasfilm", MythosCollectionTmdbSource("preset_company_1", CollectionTmdbSourceType.PRODUCTION, "1", "Lucasfilm", mediaType = "movie", sortBy = "popularity.desc")),
        NuvioTmdbPreset("Warner Bros.", MythosCollectionTmdbSource("preset_company_174", CollectionTmdbSourceType.PRODUCTION, "174", "Warner Bros.", mediaType = "movie", sortBy = "popularity.desc")),
        NuvioTmdbPreset("Netflix", MythosCollectionTmdbSource("preset_network_213", CollectionTmdbSourceType.NETWORK, "213", "Netflix", mediaType = "tv", sortBy = "popularity.desc")),
        NuvioTmdbPreset("HBO", MythosCollectionTmdbSource("preset_network_49", CollectionTmdbSourceType.NETWORK, "49", "HBO", mediaType = "tv", sortBy = "popularity.desc")),
        NuvioTmdbPreset("Disney+", MythosCollectionTmdbSource("preset_network_2739", CollectionTmdbSourceType.NETWORK, "2739", "Disney+", mediaType = "tv", sortBy = "popularity.desc")),
        NuvioTmdbPreset("Prime Video", MythosCollectionTmdbSource("preset_network_1024", CollectionTmdbSourceType.NETWORK, "1024", "Prime Video", mediaType = "tv", sortBy = "popularity.desc")),
        NuvioTmdbPreset("Hulu", MythosCollectionTmdbSource("preset_network_453", CollectionTmdbSourceType.NETWORK, "453", "Hulu", mediaType = "tv", sortBy = "popularity.desc")),
        NuvioTmdbPreset("Apple TV+", MythosCollectionTmdbSource("preset_network_2552", CollectionTmdbSourceType.NETWORK, "2552", "Apple TV+", mediaType = "tv", sortBy = "popularity.desc")),
    )

    /**
     * Builds a ready-to-use Nuvio-style starter collection using official TMDB Network & Studio presets.
     */
    fun buildStarterPresetCollection(): MythosCollectionSpec {
        val presets = tmdbPresets()
        return MythosCollectionSpec(
            id = "nuvio_starter_hub",
            name = "Streaming & Studios",
            viewMode = CollectionViewMode.TABS,
            tileShape = CollectionTileShape.WIDE,
            showAllTab = true,
            pinAboveCatalogs = true,
            folders = presets.map { p ->
                MythosCollectionFolder(
                    id = "folder_${p.source.id}",
                    name = p.label,
                    tileShape = CollectionTileShape.WIDE,
                    coverEmoji = "",
                    tmdbSources = listOf(p.source.copy(id = UUID.randomUUID().toString())),
                )
            },
        )
    }

    private fun normalizeDiscoverSort(raw: String, isTv: Boolean): String {
        val s = raw.trim()
        if (s.isBlank() || s.equals("original", true)) return "popularity.desc"
        if (isTv && s == "primary_release_date.desc") return "first_air_date.desc"
        if (!isTv && s == "first_air_date.desc") return "primary_release_date.desc"
        return s
    }

    private fun parseViewMode(raw: String?): CollectionViewMode = when (raw.orEmpty().trim().uppercase()) {
        "ROWS" -> CollectionViewMode.ROWS
        "FOLLOW_LAYOUT" -> CollectionViewMode.FOLLOW_LAYOUT
        "TABBED_GRID", "TABS", "GRID" -> CollectionViewMode.TABS
        else -> CollectionViewMode.TABS
    }

    private fun parseTileShape(raw: String?): CollectionTileShape = when (raw.orEmpty().trim().uppercase()) {
        "LANDSCAPE", "WIDE" -> CollectionTileShape.WIDE
        "SQUARE" -> CollectionTileShape.SQUARE
        else -> CollectionTileShape.POSTER
    }

    private fun parseCatalogKeyString(raw: String): MythosCollectionAddonSource? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        val norm = clean.replace("::", ":")
        val parts = norm.split(":")
        return if (parts.size >= 3) {
            MythosCollectionAddonSource(
                addonId = parts[0].trim(),
                type = parts[1].trim(),
                catalogId = parts.drop(2).joinToString(":").trim(),
            )
        } else {
            MythosCollectionAddonSource(addonId = "", type = "", catalogId = clean)
        }
    }

    private fun parseAddonSourceObject(obj: JsonObject): MythosCollectionAddonSource? {
        val keyStr = obj.str("key", "catalogKey")
        if (!keyStr.isNullOrBlank() && !obj.hasNonNull("catalogId")) {
            return parseCatalogKeyString(keyStr)?.copy(genre = obj.str("genre").normalizedGenre())
        }
        val catId = obj.str("catalogId", "id")?.trim().orEmpty()
        if (catId.isEmpty()) return null
        return MythosCollectionAddonSource(
            addonId = obj.str("addonId").orEmpty().trim(),
            type = obj.str("type").orEmpty().trim(),
            catalogId = catId,
            genre = obj.str("genre").normalizedGenre(),
        )
    }

    private fun parseTmdbSourceObject(obj: JsonObject): MythosCollectionTmdbSource? {
        val mappedType = parseTmdbSourceType(obj.str("tmdbSourceType", "type", "mode", "sourceType"))
        val value = obj.str("tmdbId", "value", "id", "listId", "networkId", "collectionId", "companyId", "personId", "url").orEmpty().trim()
        val filters = (obj["filters"] as? JsonObject)?.let(::parseFilters)
        // Crucial fix: NuvioMobile-Enhanced DISCOVER sources have NO tmdbId — only filters/mediaType/sortBy!
        if (value.isBlank() && mappedType != CollectionTmdbSourceType.CUSTOM) return null
        return MythosCollectionTmdbSource(
            id = obj.str("sourceId").orEmpty().ifBlank { UUID.randomUUID().toString() },
            type = mappedType,
            value = value,
            title = obj.str("title", "name", "displayTitle").orEmpty().trim(),
            mediaType = obj.str("mediaType").orEmpty().trim().lowercase(),
            sortBy = obj.str("sortBy").orEmpty().trim(),
            sortHow = obj.str("sortHow").orEmpty().trim(),
            filters = filters,
        )
    }

    private fun parseFilters(obj: JsonObject): TmdbCollectionFilters = TmdbCollectionFilters(
        withGenres = obj.str("withGenres", "with_genres"),
        withoutGenres = obj.str("withoutGenres", "without_genres"),
        releaseDateGte = obj.str("releaseDateGte", "primary_release_date.gte", "first_air_date.gte"),
        releaseDateLte = obj.str("releaseDateLte", "primary_release_date.lte", "first_air_date.lte"),
        voteAverageGte = obj.dbl("voteAverageGte", "vote_average.gte"),
        voteAverageLte = obj.dbl("voteAverageLte", "vote_average.lte"),
        voteCountGte = obj.intVal("voteCountGte", "vote_count.gte"),
        withOriginalLanguage = obj.str("withOriginalLanguage", "with_original_language"),
        withOriginCountry = obj.str("withOriginCountry", "with_origin_country"),
        withKeywords = obj.str("withKeywords", "with_keywords"),
        withoutKeywords = obj.str("withoutKeywords", "without_keywords"),
        withCompanies = obj.str("withCompanies", "with_companies"),
        withoutCompanies = obj.str("withoutCompanies", "without_companies"),
        withNetworks = obj.str("withNetworks", "with_networks"),
        year = obj.intVal("year", "first_air_date_year"),
        watchRegion = obj.str("watchRegion", "watch_region"),
        withWatchProviders = obj.str("withWatchProviders", "with_watch_providers"),
        withoutWatchProviders = obj.str("withoutWatchProviders", "without_watch_providers"),
    )

    private fun encodeFilters(f: TmdbCollectionFilters): JsonObject = buildJsonObject {
        f.withGenres?.takeIf { it.isNotBlank() }?.let { put("withGenres", it) }
        f.withoutGenres?.takeIf { it.isNotBlank() }?.let { put("withoutGenres", it) }
        f.releaseDateGte?.takeIf { it.isNotBlank() }?.let { put("releaseDateGte", it) }
        f.releaseDateLte?.takeIf { it.isNotBlank() }?.let { put("releaseDateLte", it) }
        f.voteAverageGte?.let { put("voteAverageGte", it) }
        f.voteAverageLte?.let { put("voteAverageLte", it) }
        f.voteCountGte?.let { put("voteCountGte", it) }
        f.withOriginalLanguage?.takeIf { it.isNotBlank() }?.let { put("withOriginalLanguage", it) }
        f.withOriginCountry?.takeIf { it.isNotBlank() }?.let { put("withOriginCountry", it) }
        f.withKeywords?.takeIf { it.isNotBlank() }?.let { put("withKeywords", it) }
        f.withoutKeywords?.takeIf { it.isNotBlank() }?.let { put("withoutKeywords", it) }
        f.withCompanies?.takeIf { it.isNotBlank() }?.let { put("withCompanies", it) }
        f.withoutCompanies?.takeIf { it.isNotBlank() }?.let { put("withoutCompanies", it) }
        f.withNetworks?.takeIf { it.isNotBlank() }?.let { put("withNetworks", it) }
        f.year?.let { put("year", it) }
        f.watchRegion?.takeIf { it.isNotBlank() }?.let { put("watchRegion", it) }
        f.withWatchProviders?.takeIf { it.isNotBlank() }?.let { put("withWatchProviders", it) }
        f.withoutWatchProviders?.takeIf { it.isNotBlank() }?.let { put("withoutWatchProviders", it) }
    }

    private fun String?.normalizedGenre(): String? =
        this?.trim()?.takeIf { it.isNotEmpty() && !it.equals("none", ignoreCase = true) }

    private fun JsonObject.hasNonNull(key: String): Boolean {
        val el = this[key] ?: return false
        if (el is kotlinx.serialization.json.JsonNull) return false
        if (el is JsonPrimitive) {
            val txt = el.contentOrNull
            if (txt != null && txt.isBlank()) return false
        }
        return true
    }

    private fun JsonObject.str(vararg keys: String): String? {
        for (k in keys) {
            val v = (this[k] as? JsonPrimitive)?.contentOrNull
            if (!v.isNullOrBlank()) return v
        }
        return null
    }

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.dbl(vararg keys: String): Double? {
        for (k in keys) {
            val v = (this[k] as? JsonPrimitive)?.doubleOrNull
            if (v != null) return v
        }
        return null
    }

    private fun JsonObject.intVal(vararg keys: String): Int? {
        for (k in keys) {
            val v = (this[k] as? JsonPrimitive)?.intOrNull
            if (v != null) return v
        }
        return null
    }
}
