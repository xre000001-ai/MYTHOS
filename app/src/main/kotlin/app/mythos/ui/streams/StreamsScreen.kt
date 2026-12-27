package app.mythos.ui.streams

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mythos.core.designsystem.components.ImageUrlUpgrader
import app.mythos.core.designsystem.components.MythosTitleLogo
import app.mythos.core.designsystem.components.PortraitSafeLandscapeArtwork
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.ArtworkPolicy
import app.mythos.core.model.Episode
import app.mythos.core.model.HdrFormat
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.MetaBackgroundMode
import app.mythos.core.model.PlayerPreferenceMode
import app.mythos.core.model.RankedStream
import app.mythos.core.model.StreamAutoSelectMode
import app.mythos.core.model.StreamBadgePosition
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.VideoCodec
import app.mythos.core.model.VideoResolution
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.sources.remote.AddonExternalLink
import app.mythos.ui.details.DetailsUiState
import app.mythos.ui.details.DetailsViewModel
import app.mythos.ui.player.ExternalPlayerLauncher
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private data class AddonStreamGroup(
    val addonId: String,
    val addonName: String,
    val streams: List<RankedStream>,
    val isLoading: Boolean,
)

private const val CT_LOADING = "streams_loading"
private const val CT_EMPTY = "streams_empty"
private const val CT_SECTION_HEADER = "streams_section_header"
private const val CT_STREAM = "streams_stream"
private const val CT_FOOTER_LOADING = "streams_footer_loading"
private const val CT_EXTERNAL = "streams_external"
private const val CT_NOTE = "streams_note"

private data class BadgeVisualStyle(
    val style: String,
    val fillParsed: Pair<Long, Boolean>?,
    val borderParsed: Pair<Long, Boolean>?,
    val textParsed: Pair<Long, Boolean>?,
)

private data class BadgeMatchConfig(
    val exclusiveGroups: Boolean = true,
    val maxBadges: Int = 12,
)
private val LocalCustomBadgeRules = compositionLocalOf<List<app.mythos.core.sources.remote.StreamBadgeRule>> { emptyList() }
private val LocalBadgeMatchConfig = compositionLocalOf { BadgeMatchConfig() }
private val LocalPrecomputedBadges = compositionLocalOf<Map<String, List<app.mythos.core.sources.remote.StreamBadgeRule>>> { emptyMap() }

private fun streamBadgeKey(s: StreamCandidate): String =
    "${s.url}|${s.filename.hashCode()}|${s.bingeGroup.hashCode()}|${s.addonDisplayName.hashCode()}|${s.title.hashCode()}|${s.rawDescription.hashCode()}|${s.providerName.hashCode()}"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamsScreen(
    mediaId: String,
    mediaType: String,
    streamId: String,
    label: String,
    seasonNumber: Int,
    episodeNumber: Int,
    startFromBeginning: Boolean,
    autoPlay: Boolean,
    prefs: MythosAppPreferences,
    viewModel: DetailsViewModel,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val tokens = LocalMythosTokens.current
    val ui by viewModel.state.collectAsStateWithLifecycle()

    var showDeviceCapsDialog by remember { mutableStateOf(false) }
    var streamActionsTarget by remember { mutableStateOf<RankedStream?>(null) }
    var autoPlayCancelled by rememberSaveable(streamId) { mutableStateOf(false) }
    var returnedFromPlayer by rememberSaveable(streamId) { mutableStateOf(false) }
    var startFreshOverride by rememberSaveable(streamId) { mutableStateOf(false) }
    var scrollTrigger by remember { mutableIntStateOf(0) }

    val item = ui.item
    val isEpisode = (seasonNumber >= 0 && episodeNumber >= 0) || (
        item != null && item.kind != MediaKind.MOVIE && (
            mediaType.equals("series", true) ||
                mediaType.equals("anime", true) ||
                mediaType.equals("tv", true) ||
                item.kind == MediaKind.SERIES ||
                item.kind == MediaKind.ANIME
            ) && label.isNotBlank() && label != item.title
        )

    val matchedEpisode: Episode? = remember(item, streamId, seasonNumber, episodeNumber) {
        item?.seasons?.asSequence()
            ?.flatMap { it.episodes.asSequence() }
            ?.firstOrNull { ep ->
                (streamId.isNotBlank() && ep.id == streamId) ||
                    (seasonNumber >= 0 && episodeNumber >= 0 && ep.seasonNumber == seasonNumber && ep.episodeNumber == episodeNumber)
            }
    }

    val effectiveSeason = matchedEpisode?.seasonNumber ?: seasonNumber.takeIf { it >= 0 }
    val effectiveEpisode = matchedEpisode?.episodeNumber ?: episodeNumber.takeIf { it >= 0 }
    val showTitle = item?.title.orEmpty().ifBlank { label.ifBlank { "Streams" } }
    val episodeTitle = matchedEpisode?.title?.takeIf { it.isNotBlank() } ?: label.ifBlank { showTitle }
    val resolvedEpisodeKey = remember(isEpisode, item?.title, effectiveSeason, effectiveEpisode, label) {
        when {
            !isEpisode -> "main"
            item != null && effectiveSeason != null && effectiveEpisode != null ->
                "${item.title} S${effectiveSeason}E${effectiveEpisode}"
            label.isNotBlank() -> label
            else -> "main"
        }
    }

    val targetStreamId = remember(streamId, matchedEpisode, item, mediaId) {
        streamId.ifBlank {
            matchedEpisode?.let { ep ->
                ep.id.takeIf { it.isNotBlank() } ?: "${item?.id ?: mediaId}:${ep.seasonNumber}:${ep.episodeNumber}"
            } ?: item?.defaultVideoId?.takeIf { it.isNotBlank() }
                ?: item?.imdbId?.takeIf { it.isNotBlank() }
                ?: item?.id
                ?: mediaId
        }
    }

    // Idempotent: reuses in-flight request or instant cache hit when arriving from DetailsScreen,
    // and recovers cleanly after process death.
    LaunchedEffect(targetStreamId, mediaType) {
        viewModel.loadStreams(targetStreamId, mediaType, prefs, forceRefresh = false)
    }

    LaunchedEffect(
        prefs.hideLowQualityStreams,
        prefs.defaultStreamSortMode,
        prefs.smartSortingEnabled,
        prefs.maxResolutionCap,
        prefs.saveDataOnCellular,
    ) {
        viewModel.syncStreamPreferences(prefs)
    }

    LaunchedEffect(ui.downloadNotice) {
        ui.downloadNotice?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearDownloadNotice()
        }
    }

    // Consume pending Smart Downloads auto-next episode intent once streams resolve
    LaunchedEffect(
        ui.rankedStreams.size,
        ui.streamsLoading,
        prefs.smartDownloads,
        prefs.extended.smartDownloadsAutoNext,
    ) {
        if (!ui.streamsLoading && ui.rankedStreams.isNotEmpty() && prefs.smartDownloads && prefs.extended.smartDownloadsAutoNext) {
            viewModel.consumePendingSmartDownloadIfAny(
                mediaId = mediaId,
                episodeStreamId = streamId,
                episodeLabel = label.ifBlank { item?.title ?: "episode" },
                wifiOnly = prefs.wifiOnlyDownloads,
                subfolder = prefs.downloadSubfolder,
                preferredResolution = prefs.extended.downloadPreferredResolution,
                backgroundMode = prefs.extended.downloadsBackgroundMode,
            )
        }
    }

    // Exact Nuvio ON_RESUME behavior: refresh local Room progress & LAST highlight + auto-scroll!
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (returnedFromPlayer) {
            viewModel.refreshPlaybackProgress(prefs.activeProfileId, mediaId, resolvedEpisodeKey)
            scrollTrigger++
        }
    }

    val streamMemoryPrefs = remember(context) {
        context.getSharedPreferences("mythos_stream_memory", android.content.Context.MODE_PRIVATE)
    }
    val inlineCustomRules = remember(prefs.extended.customBadgeRulesJson) {
        app.mythos.core.sources.remote.CustomStreamBadgeRules.decodeUserRules(prefs.extended.customBadgeRulesJson)
    }
    val badgePackUrls = remember(prefs.extended.streamBadgeRuleUrl, prefs.extended.streamBadgeRuleUrls) {
        app.mythos.core.sources.remote.CustomStreamBadgeRules.effectivePackUrls(
            prefs.extended.streamBadgeRuleUrl,
            prefs.extended.streamBadgeRuleUrls,
        )
    }
    // Frame-0 RAM lookup so cached/pre-warmed badge packs render immediately without waiting for IO.
    var remoteCustomRules by remember(badgePackUrls) {
        mutableStateOf(
            if (badgePackUrls.isEmpty()) emptyList()
            else app.mythos.data.BadgePackCache.peekMemoryCachedRules(badgePackUrls),
        )
    }
    LaunchedEffect(badgePackUrls) {
        if (badgePackUrls.isEmpty()) {
            remoteCustomRules = emptyList()
            return@LaunchedEffect
        }
        val cachedEntries = withContext(Dispatchers.Default) {
            badgePackUrls.map { url ->
                url to app.mythos.data.BadgePackCache.loadCachedPack(context, url)
            }
        }
        val collected = ArrayList<app.mythos.core.sources.remote.StreamBadgeRule>()
        cachedEntries.forEach { (_, entry) -> if (entry != null) collected.addAll(entry.pack.rules) }
        // Only emit if RAM peek wasn't already holding the exact same rule count / content.
        if (collected.size != remoteCustomRules.size || collected != remoteCustomRules) {
            remoteCustomRules = collected.toList()
        }
        // Stale packs are refreshed concurrently, each with its own hard timeout: a slow or dead
        // badge pack must never hold back the badges of the streams already on screen (the old
        // sequential loop could stall every badge behind one slow remote fetch).
        val staleUrls = cachedEntries
            .filter { (_, entry) -> app.mythos.data.BadgePackCache.isStale(entry) }
            .map { (url, _) -> url }
        if (staleUrls.isNotEmpty()) {
            val refreshed = coroutineScope {
                staleUrls.map { url ->
                    async {
                        withTimeoutOrNull(8_000L) {
                            val fetched = app.mythos.core.sources.remote.CustomStreamBadgeRules
                                .fetchRulesWithDiagnostics(url)
                            val freshJson = fetched.rawJson
                            if (fetched.errorMessage == null && !freshJson.isNullOrBlank()) {
                                withContext(Dispatchers.Default) {
                                    app.mythos.data.BadgePackCache.savePack(
                                        context,
                                        fetched.resolvedUrl ?: url,
                                        freshJson,
                                    )
                                }
                                url to fetched.rules
                            } else {
                                null
                            }
                        }
                    }
                }.awaitAll()
            }
            val refreshedByUrl = refreshed.filterNotNull().toMap()
            if (refreshedByUrl.isNotEmpty()) {
                val merged = ArrayList<app.mythos.core.sources.remote.StreamBadgeRule>()
                for ((url, entry) in cachedEntries) {
                    val fresh = refreshedByUrl[url]
                    if (fresh != null) merged.addAll(fresh)
                    else if (entry != null) merged.addAll(entry.pack.rules)
                }
                remoteCustomRules = merged
            }
        }
    }
    val disabledRemoteBadgeIds = remember(prefs.extended.streamBadgeDisabledRemoteIds) {
        prefs.extended.streamBadgeDisabledRemoteIds.toSet()
    }
    val customBadgeRules = remember(inlineCustomRules, remoteCustomRules, disabledRemoteBadgeIds) {
        app.mythos.core.sources.remote.CustomStreamBadgeRules.mergeRules(
            inlineCustomRules,
            remoteCustomRules,
            disabledRemoteBadgeIds,
        )
    }
    val compiledBadgePack = remember(customBadgeRules) {
        app.mythos.core.sources.remote.CustomStreamBadgeRules.precompileRules(customBadgeRules)
    }
    val badgeMatchConfig = remember(prefs.extended.streamBadgeExclusiveGroups, prefs.extended.streamBadgeMaxPerStream) {
        BadgeMatchConfig(
            exclusiveGroups = prefs.extended.streamBadgeExclusiveGroups,
            maxBadges = prefs.extended.streamBadgeMaxPerStream.coerceIn(1, 24),
        )
    }
    val density = LocalDensity.current
    val badgeDecodeWidth = remember(density) { with(density) { 92.dp.roundToPx() } * 2 }
    val badgeDecodeHeight = remember(density) { with(density) { 16.dp.roundToPx() } * 2 }
    val prefetchedBadgeUrls = remember(badgeDecodeWidth, badgeDecodeHeight) { HashSet<String>() }
    val latestRankedStreams by rememberUpdatedState(ui.rankedStreams)
    val latestCompiledPack by rememberUpdatedState(compiledBadgePack)
    val latestBadgeConfig by rememberUpdatedState(badgeMatchConfig)
    // Non-cancelling progressive off-main badge matcher:
    // - Previously LaunchedEffect(ui.rankedStreams, ...) cancelled in-flight regex work on every
    //   arriving addon response, delaying badges 2–5 seconds and dumping them all at once.
    // - Now commits the first 8 visible cards immediately (~10 ms), then batches of 16, never
    //   cancelling in-flight chunks and prefetching matched icon URLs into Coil MemoryCache.
    var precomputedBadges by remember(compiledBadgePack, badgeMatchConfig) {
        mutableStateOf<Map<String, List<app.mythos.core.sources.remote.StreamBadgeRule>>>(emptyMap())
    }
    LaunchedEffect(compiledBadgePack, badgeMatchConfig) {
        val pack = latestCompiledPack
        if (pack.rules.isEmpty()) {
            if (precomputedBadges.isNotEmpty()) precomputedBadges = emptyMap()
            return@LaunchedEffect
        }
        val imageLoader = SingletonImageLoader.get(context)
        val appContext = context.applicationContext
        val cfg = latestBadgeConfig
        val working = HashMap<String, List<app.mythos.core.sources.remote.StreamBadgeRule>>()
        snapshotFlow { latestRankedStreams }.collect { streamsSnapshot ->
            if (streamsSnapshot.isEmpty()) return@collect
            val missing = streamsSnapshot.filter { streamBadgeKey(it.candidate) !in working }
            if (missing.isEmpty()) return@collect
            var offset = 0
            while (offset < missing.size) {
                val batchSize = if (working.isEmpty()) 8 else 16
                val end = (offset + batchSize).coerceAtMost(missing.size)
                val slice = missing.subList(offset, end)
                val (batchMap, newImageUrls) = withContext(Dispatchers.Default) {
                    val map = HashMap<String, List<app.mythos.core.sources.remote.StreamBadgeRule>>(slice.size)
                    val urls = ArrayList<String>()
                    for (ranked in slice) {
                        val s = ranked.candidate
                        val matched = app.mythos.core.sources.remote.CustomStreamBadgeRules.matchCompiledFields(
                            fields = listOf(s.filename, s.bingeGroup, s.addonDisplayName, s.title, s.rawDescription, s.providerName),
                            pack = pack,
                            maxMatches = cfg.maxBadges,
                            exclusiveGroups = cfg.exclusiveGroups,
                        )
                        map[streamBadgeKey(s)] = matched
                        for (rule in matched) {
                            val imgUrl = rule.imageUrl
                            if (imgUrl.isNotBlank()) urls.add(imgUrl)
                        }
                    }
                    map to urls
                }
                working.putAll(batchMap)
                precomputedBadges = HashMap(working)
                for (imgUrl in newImageUrls) {
                    if (prefetchedBadgeUrls.add(imgUrl)) {
                        val req = obtainBadgeImageRequest(appContext, imgUrl, badgeDecodeWidth, badgeDecodeHeight)
                        imageLoader.enqueue(req)
                    }
                }
                offset = end
            }
        }
    }

    fun rememberChosenStream(safeMediaId: String, candidate: StreamCandidate) {
        val now = System.currentTimeMillis()
        streamMemoryPrefs.edit().apply {
            if (prefs.extended.reuseLastLink) {
                putString("last_url_${safeMediaId}_$resolvedEpisodeKey", candidate.url)
                putLong("last_ts_${safeMediaId}_$resolvedEpisodeKey", now)
            }
            if (prefs.extended.preferBingeGroup || prefs.extended.reuseBingeGroup) {
                putString("binge_provider_$safeMediaId", candidate.providerId)
            }
        }.apply()
    }

    val compiledAutoStreamRegex = remember(prefs.extended.streamRegexPattern) {
        val raw = prefs.extended.streamRegexPattern.trim()
        if (raw.isBlank()) null else runCatching { Regex(raw, RegexOption.IGNORE_CASE) }.getOrNull()
    }

    fun pickBestAutoCandidate(list: List<RankedStream>, safeMediaId: String): RankedStream {
        if (prefs.extended.reuseLastLink) {
            val savedUrl = streamMemoryPrefs.getString("last_url_${safeMediaId}_$resolvedEpisodeKey", null)
            val savedTs = streamMemoryPrefs.getLong("last_ts_${safeMediaId}_$resolvedEpisodeKey", 0L)
            val maxAgeMs = prefs.extended.lastLinkCacheHours.coerceIn(1, 168) * 3_600_000L
            if (!savedUrl.isNullOrBlank() && (System.currentTimeMillis() - savedTs) in 0L..maxAgeMs) {
                list.firstOrNull { it.candidate.url == savedUrl }?.let { return it }
            }
        }
        val autoMode = prefs.extended.autoStreamSelectionMode
        if (autoMode == StreamAutoSelectMode.REGEX && compiledAutoStreamRegex != null) {
            list.firstOrNull { r ->
                compiledAutoStreamRegex.containsMatchIn("${r.candidate.title} ${r.candidate.rawDescription} ${r.candidate.providerName}")
            }?.let { return it }
        }
        if (prefs.extended.preferBingeGroup || prefs.extended.reuseBingeGroup) {
            val savedProv = streamMemoryPrefs.getString("binge_provider_$safeMediaId", null)
            if (!savedProv.isNullOrBlank()) {
                list.firstOrNull { it.candidate.providerId == savedProv }?.let { return it }
            }
        }
        return list.first()
    }

    val openExternally: (StreamCandidate) -> Unit = { candidate ->
        val safeTitle = label.ifBlank { item?.title ?: "Stream" }
        val ok = ExternalPlayerLauncher.launch(
            context = context,
            streamUrl = candidate.url,
            title = safeTitle,
            headers = candidate.headers,
            subtitles = emptyList(),
            positionMs = 0L,
            externalPackage = prefs.player.externalPlayerPackage,
            forwardSubtitles = prefs.extended.externalForwardSubtitles,
            sendSkipSegments = prefs.extended.externalSendSkipSegments,
        )
        if (!ok) {
            Toast.makeText(context, "No external video player found", Toast.LENGTH_SHORT).show()
        }
    }

    // Smart auto-play guard when launched with autoPlay=true (e.g. Next Episode / Continue Watching).
    LaunchedEffect(autoPlay, autoPlayCancelled, returnedFromPlayer, prefs.smartAutoPlay, prefs.extended.autoStreamSelectionMode, prefs.extended.streamRegexPattern, ui.streamsLoading, ui.rankedStreams, ui.smartAutoPlayTriggered, item) {
        val autoMode = prefs.extended.autoStreamSelectionMode
        val shouldAuto = (autoPlay && prefs.smartAutoPlay) || (autoPlay && autoMode != StreamAutoSelectMode.MANUAL)
        if (shouldAuto && !autoPlayCancelled && !returnedFromPlayer && !ui.streamsLoading && ui.rankedStreams.isNotEmpty() && !ui.smartAutoPlayTriggered && item != null) {
            val best = pickBestAutoCandidate(ui.rankedStreams, item.id)
            viewModel.markSmartAutoPlayDone()
            returnedFromPlayer = true
            rememberChosenStream(item.id, best.candidate)
            if (prefs.extended.playerPreference == PlayerPreferenceMode.EXTERNAL) {
                openExternally(best.candidate)
            } else {
                viewModel.preparePlaybackSession(
                    title = label.ifBlank { item.title },
                    stream = best.candidate,
                    mediaId = item.id,
                    mediaType = mediaType,
                    episodeKey = resolvedEpisodeKey,
                    forceStartFromBeginning = startFromBeginning || startFreshOverride,
                )
                onOpenPlayer()
            }
        }
    }

    // Stream selection timeout guard: if addons are still loading past streamSelectionTimeoutSec and we already have streams, auto-pick best match.
    LaunchedEffect(autoPlay, autoPlayCancelled, returnedFromPlayer, ui.streamsLoading, prefs.extended.streamSelectionTimeoutSec, item) {
        val autoMode = prefs.extended.autoStreamSelectionMode
        val shouldAuto = (autoPlay && prefs.smartAutoPlay) || (autoPlay && autoMode != StreamAutoSelectMode.MANUAL)
        if (shouldAuto && !autoPlayCancelled && !returnedFromPlayer && ui.streamsLoading && !ui.smartAutoPlayTriggered && item != null) {
            delay(prefs.extended.streamSelectionTimeoutSec.coerceIn(5, 60) * 1_000L)
            if (!autoPlayCancelled && !returnedFromPlayer && !ui.smartAutoPlayTriggered && ui.rankedStreams.isNotEmpty()) {
                val best = pickBestAutoCandidate(ui.rankedStreams, item.id)
                viewModel.markSmartAutoPlayDone()
                returnedFromPlayer = true
                rememberChosenStream(item.id, best.candidate)
                if (prefs.extended.playerPreference == PlayerPreferenceMode.EXTERNAL) {
                    openExternally(best.candidate)
                } else {
                    viewModel.preparePlaybackSession(
                        title = label.ifBlank { item.title },
                        stream = best.candidate,
                        mediaId = item.id,
                        mediaType = mediaType,
                        episodeKey = resolvedEpisodeKey,
                        forceStartFromBeginning = startFromBeginning || startFreshOverride,
                    )
                    onOpenPlayer()
                }
            }
        }
    }

    BackHandler {
        if (ui.streamsLoading) {
            autoPlayCancelled = true
            viewModel.markSmartAutoPlayDone()
        }
        onBack()
    }

    val effectiveRestart = (startFromBeginning && !returnedFromPlayer) || startFreshOverride
    val isEpWatched = resolvedEpisodeKey in ui.watchedEpisodeKeys
    val resumePositionMs = remember(effectiveRestart, isEpWatched, ui.episodePositionMsMap, resolvedEpisodeKey, ui.lastEpisodeKey, ui.resumePositionMs) {
        if (effectiveRestart || isEpWatched) null
        else ui.episodePositionMsMap[resolvedEpisodeKey]
            ?: ui.resumePositionMs.takeIf { resolvedEpisodeKey == ui.lastEpisodeKey && it > 15_000L }
    }
    val resumeProgressFraction = remember(effectiveRestart, isEpWatched, ui.episodeProgressMap, resolvedEpisodeKey) {
        if (effectiveRestart || isEpWatched) null
        else ui.episodeProgressMap[resolvedEpisodeKey]?.takeIf { it > 0.01f && it < 0.99f }
    }

    val distinctProviders = remember(ui.queriedAddons, ui.allRawStreams) {
        val map = LinkedHashMap<String, String>()
        ui.queriedAddons.forEach { (id, name) -> if (id.isNotBlank()) map[id] = name }
        ui.allRawStreams.forEach { s -> if (s.providerId.isNotBlank() && s.providerId !in map) map[s.providerId] = s.providerName }
        map.entries.map { it.key to it.value }
    }

    val rawCountsByProvider = remember(ui.allRawStreams) {
        ui.allRawStreams.groupingBy { it.providerId }.eachCount()
    }

    // Exact Nuvio ProviderFilterRow behavior: pinned addons sorted FIRST, keeping only active/loading/non-empty tabs.
    val visibleAddonTabs = remember(distinctProviders, ui.loadingAddonIds, rawCountsByProvider, ui.pinnedSourceIds) {
        val active = distinctProviders.filter { (id, _) ->
            id in ui.loadingAddonIds || (rawCountsByProvider[id] ?: 0) > 0
        }
        active.withPinnedPairsFirst(ui.pinnedSourceIds)
    }

    LaunchedEffect(visibleAddonTabs, ui.selectedProviderId) {
        if (ui.selectedProviderId != null && visibleAddonTabs.none { it.first == ui.selectedProviderId }) {
            viewModel.setProviderFilter(null, prefs)
        }
    }

    val groupedStreams = remember(ui.rankedStreams, distinctProviders, ui.loadingAddonIds, ui.pinnedSourceIds, ui.selectedProviderId) {
        val providerNames = distinctProviders.toMap()
        val byAddon = ui.rankedStreams.groupBy { it.candidate.providerId }
        val orderedIds = buildList {
            distinctProviders.forEach { (id, _) ->
                if (id in byAddon || id in ui.loadingAddonIds) add(id)
            }
            byAddon.keys.forEach { id -> if (id !in this) add(id) }
        }
        val groups = orderedIds.map { id ->
            AddonStreamGroup(
                addonId = id,
                addonName = providerNames[id] ?: byAddon[id]?.firstOrNull()?.candidate?.providerName ?: id,
                streams = byAddon[id].orEmpty(),
                isLoading = id in ui.loadingAddonIds,
            )
        }
        groups.withPinnedGroupsFirst(ui.pinnedSourceIds)
    }

    var streamSearchQuery by rememberSaveable(targetStreamId) { mutableStateOf("") }
    val activeStreamQuery = if (prefs.showStreamSearchBar) streamSearchQuery.trim() else ""

    val filteredGroups = remember(groupedStreams, ui.selectedProviderId, activeStreamQuery) {
        val filter = ui.selectedProviderId
        val byProvider = if (filter == null) groupedStreams else groupedStreams.filter { it.addonId == filter }
        if (activeStreamQuery.isEmpty()) {
            byProvider
        } else {
            val needle = activeStreamQuery.lowercase()
            byProvider.mapNotNull { group ->
                val matching = group.streams.filter { ranked ->
                    val c = ranked.candidate
                    c.title.lowercase().contains(needle) ||
                        c.rawDescription.lowercase().contains(needle) ||
                        c.filename.lowercase().contains(needle) ||
                        c.providerName.lowercase().contains(needle) ||
                        c.resolution.name.lowercase().contains(needle) ||
                        c.codec.name.lowercase().contains(needle) ||
                        c.hdr.name.lowercase().contains(needle) ||
                        c.audioLayout.lowercase().contains(needle) ||
                        c.audioLanguages.any { it.lowercase().contains(needle) }
                }
                if (matching.isEmpty() && !group.isLoading) null else group.copy(streams = matching)
            }
        }
    }

    val streamCountsByProvider = remember(ui.rankedStreams) {
        ui.rankedStreams.groupingBy { it.candidate.providerId }.eachCount()
    }

    val showSectionHeaders = ui.selectedProviderId == null &&
        (filteredGroups.size > 1 || (distinctProviders.size > 1 && ui.loadingAddonIds.isNotEmpty()))

    val listState = rememberLazyListState()
    var lastShownFilter by remember(targetStreamId) { mutableStateOf(ui.selectedProviderId) }
    LaunchedEffect(ui.selectedProviderId) {
        if (ui.selectedProviderId != lastShownFilter) {
            lastShownFilter = ui.selectedProviderId
            listState.scrollToItem(0)
        }
    }

    // Hero artwork: Episode still (if real/non-blank) -> title backdrop -> title poster.
    val episodeThumbUrl = remember(matchedEpisode?.stillUrl, item?.backdropUrl, item?.posterUrl) {
        matchedEpisode?.stillUrl?.takeIf { it.isNotBlank() }
            ?: item?.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) }
            ?: item?.posterUrl?.takeIf { it.isNotBlank() }
    }
    val backdropBgUrl = remember(isEpisode, episodeThumbUrl, item?.backdropUrl, item?.posterUrl) {
        if (isEpisode) {
            episodeThumbUrl
                ?: item?.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) }
                ?: item?.posterUrl?.takeIf { it.isNotBlank() }
        } else {
            item?.backdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, item.posterUrl) }
                ?: item?.posterUrl?.takeIf { it.isNotBlank() }
        }
    }
    val backdropBgRequest = remember(backdropBgUrl) {
        val targetUrl = if (ArtworkPolicy.isMetahubMediumBackdrop(backdropBgUrl)) {
            backdropBgUrl
        } else {
            ImageUrlUpgrader.upgrade(
                backdropBgUrl,
                preferHighResBackdrop = true,
                preferOriginalBackdrop = false,
            )
        }
        targetUrl?.let { url ->
            // Heavily blurred (24.dp) + darkened (80-88%) scrim backdrop — decoding 640x360 cuts memory
            // ~9x and avoids stalling mid-range GPUs during 120 Hz LazyColumn scrolling.
            ImageRequest.Builder(context)
                .data(url)
                .size(640, 360)
                .scale(Scale.FILL)
                .precision(Precision.INEXACT)
                .build()
        }
    }

    val playStream: (StreamCandidate) -> Unit = { candidate ->
        val safeTitle = label.ifBlank { item?.title ?: "Stream" }
        val safeMediaId = item?.id ?: mediaId
        returnedFromPlayer = true
        rememberChosenStream(safeMediaId, candidate)
        if (prefs.extended.playerPreference == PlayerPreferenceMode.EXTERNAL) {
            openExternally(candidate)
        } else {
            viewModel.preparePlaybackSession(
                title = safeTitle,
                stream = candidate,
                mediaId = safeMediaId,
                mediaType = mediaType,
                episodeKey = resolvedEpisodeKey,
                forceStartFromBeginning = effectiveRestart,
            )
            onOpenPlayer()
        }
    }

    if (showDeviceCapsDialog) {
        val c = ui.deviceCaps
        val top = ui.rankedStreams.firstOrNull()
        AlertDialog(
            onDismissRequest = { showDeviceCapsDialog = false },
            containerColor = MythosColors.Abyss,
            title = { Text("Device Capability & Best Match") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Screen: ${c.screenWidthPx}×${c.screenHeightPx} · Cap: ${c.maxResolutionCap.label}", style = MaterialTheme.typography.labelMedium)
                    Text("RAM: ${c.totalRamMb} MB · Network: ${c.networkType.name}", style = MaterialTheme.typography.labelMedium)
                    Text("HW HEVC: ${if (c.supportsHevcMain10) "Yes" else "No"} · HW AV1: ${if (c.supportsAv1Hardware) "Yes" else "No"}", style = MaterialTheme.typography.labelMedium)
                    Text("HDR: ${c.supportedHdrFormats.joinToString(", ").ifBlank { "SDR only" }}", style = MaterialTheme.typography.labelMedium)
                    Text("Preferred Audio: ${c.preferredAudioLanguages.joinToString(", ").uppercase(Locale.US)}", style = MaterialTheme.typography.labelMedium)
                    top?.let { r ->
                        Spacer(Modifier.height(6.dp))
                        Text("Top Score (${r.totalScore}) — ${r.candidate.title}", style = MaterialTheme.typography.titleMedium, color = tokens.accent)
                        r.factors.forEach { f ->
                            Text("• ${f.label}: ${if (f.delta >= 0) "+" else ""}${f.delta} (${f.reason})", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDeviceCapsDialog = false }) { Text("Close") } },
        )
    }

    streamActionsTarget?.let { target ->
        val isPinned = target.candidate.providerId in ui.pinnedSourceIds
        StreamActionsBottomSheet(
            ranked = target,
            isPinned = isPinned,
            onDismiss = { streamActionsTarget = null },
            onCopyLink = {
                clipboard.setText(AnnotatedString(target.candidate.url))
                Toast.makeText(context, "Stream link copied", Toast.LENGTH_SHORT).show()
            },
            onDownload = {
                val chosen = if (prefs.extended.downloadPreferredResolution != app.mythos.core.model.DownloadResolutionOption.AUTO) {
                    viewModel.pickBestDownloadStream(ui.rankedStreams, prefs.extended.downloadPreferredResolution) ?: target.candidate
                } else {
                    target.candidate
                }
                viewModel.enqueueDownload(
                    title = label.ifBlank { item?.title ?: "video" },
                    stream = chosen,
                    wifiOnly = prefs.wifiOnlyDownloads,
                    subfolder = prefs.downloadSubfolder,
                    mediaId = item?.id.orEmpty(),
                    episodeKey = ui.lastEpisodeKey ?: "main",
                    backgroundMode = prefs.extended.downloadsBackgroundMode,
                )
            },
            onTogglePin = {
                viewModel.togglePinSource(target.candidate.providerId, prefs)
                Toast.makeText(
                    context,
                    if (isPinned) "Unpinned ${target.candidate.providerName}" else "Pinned ${target.candidate.providerName}",
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onOpenExternal = { openExternally(target.candidate) },
            onShowDeviceInfo = { showDeviceCapsDialog = true },
        )
    }

    // Auto-scroll smoothly to the last-used stream when returning from PlayerScreen.
    val lastUsedStream = remember(filteredGroups) {
        filteredGroups.asSequence().flatMap { it.streams.asSequence() }.firstOrNull { it.candidate.isLastUsed }
    }
    val targetIndex = remember(filteredGroups, showSectionHeaders, lastUsedStream) {
        if (lastUsedStream == null) null
        else findLastUsedItemIndex(filteredGroups, showSectionHeaders) { it.candidate.url == lastUsedStream.candidate.url }
    }
    var lastAutoScrolledTrigger by remember(targetStreamId) { mutableIntStateOf(0) }
    LaunchedEffect(targetIndex, scrollTrigger) {
        val idx = targetIndex ?: return@LaunchedEffect
        if (scrollTrigger <= 0 || scrollTrigger == lastAutoScrolledTrigger) return@LaunchedEffect
        lastAutoScrolledTrigger = scrollTrigger
        delay(220L)
        val firstVisible = listState.firstVisibleItemIndex
        if (abs(firstVisible - idx) > 12) {
            listState.scrollToItem((if (idx > firstVisible) idx - 6 else idx + 6).coerceAtLeast(0))
        }
        listState.animateScrollToItem(idx)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvasColor),
    ) {
        val isTabletLayout = maxWidth >= 768.dp

        // Full-screen blurred backdrop (respects Settings -> Streams -> Background Style: Cinematic vs Normal).
        if (prefs.extended.streamBackgroundMode == MetaBackgroundMode.CINEMATIC && backdropBgRequest != null) {
            AsyncImage(
                model = backdropBgRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { }
                    .blur(24.dp),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (isEpisode) 0.88f else 0.80f)),
            )
        }

        val onRefreshClick: () -> Unit = {
            if (!ui.streamsLoading) {
                viewModel.loadStreams(targetStreamId, mediaType, prefs, forceRefresh = true)
            }
        }
        val onTogglePinAddon: (String, String) -> Unit = { id, name ->
            val wasPinned = id in ui.pinnedSourceIds
            viewModel.togglePinSource(id, prefs)
            Toast.makeText(
                context,
                if (wasPinned) "Unpinned $name" else "Pinned $name",
                Toast.LENGTH_SHORT,
            ).show()
        }

        CompositionLocalProvider(
            LocalCustomBadgeRules provides customBadgeRules,
            LocalBadgeMatchConfig provides badgeMatchConfig,
            LocalPrecomputedBadges provides precomputedBadges,
        ) {
        if (isTabletLayout) {
            TabletStreamsLayout(
                isEpisode = isEpisode,
                item = item,
                showTitle = showTitle,
                episodeTitle = episodeTitle,
                episodeOverview = matchedEpisode?.overview.orEmpty(),
                seasonNumber = effectiveSeason,
                episodeNumber = effectiveEpisode,
                resumePositionMs = resumePositionMs,
                resumeProgressFraction = resumeProgressFraction,
                onStartOver = { startFreshOverride = true },
                ui = ui,
                visibleAddonTabs = visibleAddonTabs,
                streamCountsByProvider = streamCountsByProvider,
                rawCountsByProvider = rawCountsByProvider,
                filteredGroups = filteredGroups,
                showSectionHeaders = showSectionHeaders,
                showStreamSearchBar = prefs.showStreamSearchBar,
                streamSearchQuery = streamSearchQuery,
                onStreamSearchQueryChange = { streamSearchQuery = it },
                showAddonLogo = prefs.extended.streamShowAddonLogo,
                accent = tokens.accent,
                listState = listState,
                showSizeBadges = prefs.extended.streamSizeBadges,
                badgePosition = prefs.extended.streamBadgePosition,
                onFilterSelected = { viewModel.setProviderFilter(it, prefs) },
                onTogglePinAddon = onTogglePinAddon,
                onStreamClick = playStream,
                onStreamActionsClick = { streamActionsTarget = it },
                onCancelFetch = {
                    autoPlayCancelled = true
                    viewModel.cancelStreamFetch()
                },
                onRefresh = onRefreshClick,
                onResetProvider = { viewModel.setProviderFilter(null, prefs) },
                onClearFilters = {
                    streamSearchQuery = ""
                    viewModel.clearStreamFilters(prefs)
                },
                onOpenExternalLink = { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                },
            )
        } else {
            MobileStreamsLayout(
                isEpisode = isEpisode,
                item = item,
                showTitle = showTitle,
                episodeTitle = episodeTitle,
                episodeThumbUrl = episodeThumbUrl,
                seasonNumber = effectiveSeason,
                episodeNumber = effectiveEpisode,
                resumePositionMs = resumePositionMs,
                resumeProgressFraction = resumeProgressFraction,
                onStartOver = { startFreshOverride = true },
                ui = ui,
                visibleAddonTabs = visibleAddonTabs,
                streamCountsByProvider = streamCountsByProvider,
                rawCountsByProvider = rawCountsByProvider,
                filteredGroups = filteredGroups,
                showSectionHeaders = showSectionHeaders,
                showStreamSearchBar = prefs.showStreamSearchBar,
                streamSearchQuery = streamSearchQuery,
                onStreamSearchQueryChange = { streamSearchQuery = it },
                showAddonLogo = prefs.extended.streamShowAddonLogo,
                accent = tokens.accent,
                listState = listState,
                showSizeBadges = prefs.extended.streamSizeBadges,
                badgePosition = prefs.extended.streamBadgePosition,
                onFilterSelected = { viewModel.setProviderFilter(it, prefs) },
                onTogglePinAddon = onTogglePinAddon,
                onStreamClick = playStream,
                onStreamActionsClick = { streamActionsTarget = it },
                onCancelFetch = {
                    autoPlayCancelled = true
                    viewModel.cancelStreamFetch()
                },
                onRefresh = onRefreshClick,
                onResetProvider = { viewModel.setProviderFilter(null, prefs) },
                onClearFilters = {
                    streamSearchQuery = ""
                    viewModel.clearStreamFilters(prefs)
                },
                onOpenExternalLink = { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                },
            )
        }
        }

        // Floating top bar: Nuvio-style circular Back button on left + subtle Refresh & Device Info on right.
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleOverlayButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = {
                    if (ui.streamsLoading) {
                        autoPlayCancelled = true
                        viewModel.markSmartAutoPlayDone()
                    }
                    onBack()
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleOverlayButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Refresh streams",
                    tint = if (ui.streamsLoading) MythosColors.TextMuted else Color.White,
                    enabled = !ui.streamsLoading,
                    onClick = onRefreshClick,
                )
                CircleOverlayButton(
                    icon = Icons.Rounded.Info,
                    contentDescription = "Device capabilities",
                    onClick = { showDeviceCapsDialog = true },
                )
            }
        }
    }
}

@Composable
private fun CircleOverlayButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color = Color.White,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.48f))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun MobileStreamsLayout(
    isEpisode: Boolean,
    item: MediaItem?,
    showTitle: String,
    episodeTitle: String,
    episodeThumbUrl: String?,
    seasonNumber: Int?,
    episodeNumber: Int?,
    resumePositionMs: Long?,
    resumeProgressFraction: Float?,
    onStartOver: () -> Unit,
    ui: DetailsUiState,
    visibleAddonTabs: List<Pair<String, String>>,
    streamCountsByProvider: Map<String, Int>,
    rawCountsByProvider: Map<String, Int>,
    filteredGroups: List<AddonStreamGroup>,
    showSectionHeaders: Boolean,
    showStreamSearchBar: Boolean = false,
    streamSearchQuery: String = "",
    onStreamSearchQueryChange: (String) -> Unit = {},
    showAddonLogo: Boolean = true,
    accent: Color,
    listState: LazyListState,
    showSizeBadges: Boolean = true,
    badgePosition: StreamBadgePosition = StreamBadgePosition.TOP,
    onFilterSelected: (String?) -> Unit,
    onTogglePinAddon: (String, String) -> Unit,
    onStreamClick: (StreamCandidate) -> Unit,
    onStreamActionsClick: (RankedStream) -> Unit,
    onCancelFetch: () -> Unit,
    onRefresh: () -> Unit,
    onResetProvider: () -> Unit,
    onClearFilters: () -> Unit,
    onOpenExternalLink: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (isEpisode && seasonNumber != null && episodeNumber != null) {
            EpisodeHeroBlock(
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                episodeTitle = episodeTitle,
                showTitle = showTitle,
                thumbnailUrl = episodeThumbUrl,
                fallbackBackdropUrl = item?.backdropUrl,
                fallbackPosterUrl = item?.posterUrl,
                accent = accent,
            )
        } else {
            MovieHeroBlock(
                title = showTitle,
                logoUrl = item?.logoUrl,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (resumePositionMs != null || resumeProgressFraction != null) {
                ResumeBanner(
                    positionMs = resumePositionMs,
                    progressFraction = resumeProgressFraction,
                    onStartOver = onStartOver,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }

            if (ui.addonStreamErrors.isNotEmpty()) {
                Text(
                    text = "Some addon(s) failed: ${ui.addonStreamErrors.joinToString(" · ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFF8A8A),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                )
            }

            if (showStreamSearchBar) {
                StreamSearchFilterBar(
                    query = streamSearchQuery,
                    accent = accent,
                    onQueryChange = onStreamSearchQueryChange,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }

            if (visibleAddonTabs.isNotEmpty()) {
                ProviderFilterRow(
                    tabs = visibleAddonTabs,
                    totalCount = ui.totalAvailableStreamCount,
                    streamCountsByProvider = streamCountsByProvider,
                    rawCountsByProvider = rawCountsByProvider,
                    loadingAddonIds = ui.loadingAddonIds,
                    pinnedSourceIds = ui.pinnedSourceIds,
                    selectedProviderId = ui.selectedProviderId,
                    accent = accent,
                    onFilterSelected = onFilterSelected,
                    onTogglePinAddon = onTogglePinAddon,
                )
            }

            StreamList(
                ui = ui,
                filteredGroups = filteredGroups,
                showSectionHeaders = showSectionHeaders,
                activeStreamQuery = if (showStreamSearchBar) streamSearchQuery.trim() else "",
                onClearStreamQuery = { onStreamSearchQueryChange("") },
                showAddonLogo = showAddonLogo,
                accent = accent,
                listState = listState,
                showSizeBadges = showSizeBadges,
                badgePosition = badgePosition,
                onStreamClick = onStreamClick,
                onStreamActionsClick = onStreamActionsClick,
                onCancelFetch = onCancelFetch,
                onRefresh = onRefresh,
                onResetProvider = onResetProvider,
                onClearFilters = onClearFilters,
                onOpenExternalLink = onOpenExternalLink,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TabletStreamsLayout(
    isEpisode: Boolean,
    item: MediaItem?,
    showTitle: String,
    episodeTitle: String,
    episodeOverview: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    resumePositionMs: Long?,
    resumeProgressFraction: Float?,
    onStartOver: () -> Unit,
    ui: DetailsUiState,
    visibleAddonTabs: List<Pair<String, String>>,
    streamCountsByProvider: Map<String, Int>,
    rawCountsByProvider: Map<String, Int>,
    filteredGroups: List<AddonStreamGroup>,
    showSectionHeaders: Boolean,
    showStreamSearchBar: Boolean = false,
    streamSearchQuery: String = "",
    onStreamSearchQueryChange: (String) -> Unit = {},
    showAddonLogo: Boolean = true,
    accent: Color,
    listState: LazyListState,
    showSizeBadges: Boolean = true,
    badgePosition: StreamBadgePosition = StreamBadgePosition.TOP,
    onFilterSelected: (String?) -> Unit,
    onTogglePinAddon: (String, String) -> Unit,
    onStreamClick: (StreamCandidate) -> Unit,
    onStreamActionsClick: (RankedStream) -> Unit,
    onCancelFetch: () -> Unit,
    onRefresh: () -> Unit,
    onResetProvider: () -> Unit,
    onClearFilters: () -> Unit,
    onOpenExternalLink: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = 56.dp, start = 20.dp, end = 20.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Left pane: episode preview (series) or clean title/logo block (movies) + resume banner.
        Column(
            modifier = Modifier
                .weight(0.38f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isEpisode && seasonNumber != null && episodeNumber != null) {
                // Match movies cleanly: show title logo instead of episode thumbnail on landscape left pane.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                ) {
                    MythosTitleLogo(
                        title = showTitle,
                        logoUrl = item?.logoUrl,
                        alignment = Alignment.CenterStart,
                        textAlign = TextAlign.Start,
                        maxLogoHeight = 84.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = if (seasonNumber == 0) "SPECIALS · EPISODE $episodeNumber" else "SEASON $seasonNumber · EPISODE $episodeNumber",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                    )
                    Text(
                        text = episodeTitle,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (episodeOverview.isNotBlank()) {
                        Text(
                            text = episodeOverview,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                            color = MythosColors.TextSecondary.copy(alpha = 0.85f),
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                // Match portrait MovieHeroBlock cleanly: title/logo + concise metadata instead of a tall 2:3 poster.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                ) {
                    MythosTitleLogo(
                        title = showTitle,
                        logoUrl = item?.logoUrl,
                        alignment = Alignment.CenterStart,
                        textAlign = TextAlign.Start,
                        maxLogoHeight = 84.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val metaLine = remember(item?.year, item?.runtimeMinutes, item?.rating) {
                        buildList {
                            item?.year?.takeIf { it > 0 }?.let { add(it.toString()) }
                            item?.runtimeMinutes?.takeIf { it > 0 }?.let { mins ->
                                val h = mins / 60
                                val m = mins % 60
                                add(if (h > 0 && m > 0) "${h}h ${m}m" else if (h > 0) "${h}h" else "${m}m")
                            }
                            item?.rating?.takeIf { it > 0f }?.let {
                                add("★ ${String.format(Locale.US, "%.1f", it)}")
                            }
                        }.joinToString("  ·  ")
                    }
                    if (metaLine.isNotEmpty()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelMedium,
                            color = MythosColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val movieGenres = remember(item?.genres) {
                        item?.genres.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }.take(3)
                    }
                    if (movieGenres.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            movieGenres.forEach { genre ->
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MythosColors.Elevated.copy(alpha = 0.7f))
                                        .border(0.75.dp, MythosColors.HairlineSubtle, CircleShape)
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = genre,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MythosColors.TextSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    val movieOverview = item?.overview?.trim().orEmpty()
                    if (movieOverview.isNotEmpty()) {
                        Text(
                            text = movieOverview,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                            color = MythosColors.TextSecondary.copy(alpha = 0.85f),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (resumePositionMs != null || resumeProgressFraction != null) {
                ResumeBanner(
                    positionMs = resumePositionMs,
                    progressFraction = resumeProgressFraction,
                    onStartOver = onStartOver,
                )
            }
        }

        // Right pane: addon filter row + full-height Nuvio stream list.
        Column(
            modifier = Modifier
                .weight(0.62f)
                .fillMaxHeight(),
        ) {
            if (ui.addonStreamErrors.isNotEmpty()) {
                Text(
                    text = "Some addon(s) failed: ${ui.addonStreamErrors.joinToString(" · ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFF8A8A),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            if (showStreamSearchBar) {
                StreamSearchFilterBar(
                    query = streamSearchQuery,
                    accent = accent,
                    onQueryChange = onStreamSearchQueryChange,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
            if (visibleAddonTabs.isNotEmpty()) {
                ProviderFilterRow(
                    tabs = visibleAddonTabs,
                    totalCount = ui.totalAvailableStreamCount,
                    streamCountsByProvider = streamCountsByProvider,
                    rawCountsByProvider = rawCountsByProvider,
                    loadingAddonIds = ui.loadingAddonIds,
                    pinnedSourceIds = ui.pinnedSourceIds,
                    selectedProviderId = ui.selectedProviderId,
                    accent = accent,
                    onFilterSelected = onFilterSelected,
                    onTogglePinAddon = onTogglePinAddon,
                )
            }
            StreamList(
                ui = ui,
                filteredGroups = filteredGroups,
                showSectionHeaders = showSectionHeaders,
                activeStreamQuery = if (showStreamSearchBar) streamSearchQuery.trim() else "",
                onClearStreamQuery = { onStreamSearchQueryChange("") },
                showAddonLogo = showAddonLogo,
                accent = accent,
                listState = listState,
                showSizeBadges = showSizeBadges,
                badgePosition = badgePosition,
                onStreamClick = onStreamClick,
                onStreamActionsClick = onStreamActionsClick,
                onCancelFetch = onCancelFetch,
                onRefresh = onRefresh,
                onResetProvider = onResetProvider,
                onClearFilters = onClearFilters,
                onOpenExternalLink = onOpenExternalLink,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MovieHeroBlock(
    title: String,
    logoUrl: String?,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .heightIn(min = 132.dp)
            .padding(top = 50.dp, start = 20.dp, end = 20.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        MythosTitleLogo(
            title = title,
            logoUrl = logoUrl,
            alignment = Alignment.Center,
            textAlign = TextAlign.Center,
            maxLogoHeight = 76.dp,
            modifier = Modifier.fillMaxWidth(0.84f),
        )
    }
}

@Composable
private fun EpisodeHeroBlock(
    seasonNumber: Int,
    episodeNumber: Int,
    episodeTitle: String,
    showTitle: String,
    thumbnailUrl: String?,
    fallbackBackdropUrl: String?,
    fallbackPosterUrl: String?,
    accent: Color,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(226.dp),
    ) {
        PortraitSafeLandscapeArtwork(
            landscapeUrl = thumbnailUrl,
            fallbackBackdropUrl = fallbackBackdropUrl?.takeIf { ArtworkPolicy.hasRealBackdrop(it, fallbackPosterUrl) },
            fallbackPosterUrl = fallbackPosterUrl,
            contentDescription = episodeTitle,
            decodeWidthPx = 1280,
            decodeHeightPx = 720,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.25f),
                        0.45f to Color.Transparent,
                        0.76f to Color.Black.copy(alpha = 0.56f),
                        0.92f to MythosColors.Void.copy(alpha = 0.88f),
                        1.0f to MythosColors.Void,
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Text(
                text = "S$seasonNumber E$episodeNumber",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = accent,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = episodeTitle,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = showTitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = MythosColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ResumeBanner(
    positionMs: Long?,
    progressFraction: Float?,
    onStartOver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resumeText = when {
        progressFraction != null && progressFraction > 0.01f -> "Resume from ${(progressFraction * 100f).roundToInt()}%"
        positionMs != null && positionMs > 15_000L -> "Resume from ${positionMs.toPlaybackClock()}"
        else -> null
    } ?: return

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.09f))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = resumeText,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
        )
        TextButton(
            onClick = onStartOver,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            modifier = Modifier.height(30.dp),
        ) {
            Icon(Icons.Rounded.Replay, contentDescription = null, tint = MythosColors.TextSecondary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("Start over", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
        }
    }
}

@Composable
private fun StreamSearchFilterBar(
    query: String,
    accent: Color,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.75.dp, if (query.isNotBlank()) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = if (query.isNotBlank()) accent else MythosColors.TextSecondary,
            modifier = Modifier.size(18.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = "Filter streams (4K, HDR, HEVC, addon, language…)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MythosColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(color = Color.White),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Clear stream filter",
                tint = MythosColors.TextSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .clickable { onQueryChange("") },
            )
        }
    }
}

@Composable
private fun ProviderFilterRow(
    tabs: List<Pair<String, String>>,
    totalCount: Int,
    streamCountsByProvider: Map<String, Int>,
    rawCountsByProvider: Map<String, Int>,
    loadingAddonIds: Set<String>,
    pinnedSourceIds: Set<String>,
    selectedProviderId: String?,
    accent: Color,
    onFilterSelected: (String?) -> Unit,
    onTogglePinAddon: (String, String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val allLabel = if (totalCount > 0) "All ($totalCount)" else "All"
        NuvioFilterChip(
            label = allLabel,
            isSelected = selectedProviderId == null,
            isPinned = false,
            accent = accent,
            onClick = { onFilterSelected(null) },
            onLongClick = null,
        )
        tabs.forEach { (addonId, addonName) ->
            val isPinned = addonId in pinnedSourceIds
            val isLoading = addonId in loadingAddonIds
            val count = streamCountsByProvider[addonId] ?: rawCountsByProvider[addonId] ?: 0
            val label = when {
                isLoading && count == 0 -> "$addonName · …"
                isLoading -> "$addonName ($count)…"
                count > 0 -> "$addonName ($count)"
                else -> addonName
            }
            NuvioFilterChip(
                label = label,
                isSelected = selectedProviderId == addonId,
                isPinned = isPinned,
                accent = accent,
                onClick = { onFilterSelected(addonId) },
                onLongClick = { onTogglePinAddon(addonId, addonName) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NuvioFilterChip(
    label: String,
    isSelected: Boolean,
    isPinned: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = tween(durationMillis = 140),
        label = "nuvio_chip_scale",
    )
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                if (isSelected) accent.copy(alpha = 0.22f)
                else Color.White.copy(alpha = 0.08f),
            )
            .border(
                width = if (isSelected) 1.5.dp else 0.75.dp,
                color = if (isSelected) accent else Color.White.copy(alpha = 0.12f),
                shape = shape,
            )
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (isPinned) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = "Pinned",
                    tint = if (isSelected) accent else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = if (isSelected || isPinned) FontWeight.Bold else FontWeight.SemiBold,
                    textDecoration = if (isPinned) TextDecoration.Underline else TextDecoration.None,
                ),
                color = Color.White,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun StreamList(
    ui: DetailsUiState,
    filteredGroups: List<AddonStreamGroup>,
    showSectionHeaders: Boolean,
    activeStreamQuery: String = "",
    onClearStreamQuery: () -> Unit = {},
    showAddonLogo: Boolean = true,
    accent: Color,
    listState: LazyListState,
    showSizeBadges: Boolean = true,
    badgePosition: StreamBadgePosition = StreamBadgePosition.TOP,
    onStreamClick: (StreamCandidate) -> Unit,
    onStreamActionsClick: (RankedStream) -> Unit,
    onCancelFetch: () -> Unit,
    onRefresh: () -> Unit,
    onResetProvider: () -> Unit,
    onClearFilters: () -> Unit,
    onOpenExternalLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasAnyStreams = filteredGroups.any { it.streams.isNotEmpty() }
    val anyLoading = ui.streamsLoading || filteredGroups.any { it.isLoading }
    val bestRanked = if (ui.rankedStreams.size > 1) ui.rankedStreams.firstOrNull() else null

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        when {
            anyLoading && !hasAnyStreams && ui.legalLinks.isEmpty() -> {
                item(key = "streams_loading", contentType = CT_LOADING) {
                    LoadingStateBlock(accent = accent, onCancel = onCancelFetch)
                }
            }

            !anyLoading && ui.streamsError != null && !hasAnyStreams && ui.legalLinks.isEmpty() -> {
                item(key = "streams_error", contentType = CT_EMPTY) {
                    EmptyStateBlock(
                        title = "Unable to load streams",
                        message = ui.streamsError.orEmpty(),
                        actionLabel = "Refresh Streams",
                        accent = accent,
                        onAction = onRefresh,
                    )
                }
            }

            !anyLoading && ui.allRawStreams.isNotEmpty() && !hasAnyStreams -> {
                item(key = "streams_filtered_empty", contentType = CT_EMPTY) {
                    val isQueryFiltered = activeStreamQuery.isNotEmpty()
                    val isProviderFiltered = ui.selectedProviderId != null
                    EmptyStateBlock(
                        title = "No matching streams",
                        message = when {
                            isQueryFiltered -> "No streams match \"$activeStreamQuery\"."
                            isProviderFiltered -> "No streams from this addon match your Settings."
                            else -> "No streams match your current quality/resolution Settings."
                        },
                        actionLabel = when {
                            isQueryFiltered -> "Clear Search"
                            isProviderFiltered -> "Show All Addons"
                            ui.hideLowQuality -> "Show All (incl. CAM/TS)"
                            else -> "Refresh Streams"
                        },
                        accent = accent,
                        onAction = when {
                            isQueryFiltered -> onClearStreamQuery
                            isProviderFiltered -> onResetProvider
                            ui.hideLowQuality -> onClearFilters
                            else -> onRefresh
                        },
                    )
                }
            }

            !anyLoading && !hasAnyStreams && ui.legalLinks.isEmpty() -> {
                item(key = "streams_empty", contentType = CT_EMPTY) {
                    EmptyStateBlock(
                        title = "No streams found",
                        message = "No installed addon returned playable HTTP/HLS streams for this title.",
                        actionLabel = "Refresh Streams",
                        accent = accent,
                        onAction = onRefresh,
                    )
                }
            }

            else -> {
                filteredGroups.forEach { group ->
                    streamSection(
                        group = group,
                        showHeader = showSectionHeaders,
                        addonLogoUrl = if (showAddonLogo) ui.addonLogos[group.addonId] else null,
                        bestRanked = bestRanked,
                        accent = accent,
                        showSizeBadges = showSizeBadges,
                        badgePosition = badgePosition,
                        onStreamClick = onStreamClick,
                        onStreamActionsClick = onStreamActionsClick,
                    )
                }

                if (ui.streamsLoading && ui.loadingAddonIds.isNotEmpty() && ui.allRawStreams.isNotEmpty()) {
                    item(key = "streams_footer_loading", contentType = CT_FOOTER_LOADING) {
                        FooterLoadingBlock(remainingCount = ui.loadingAddonIds.size, accent = accent)
                    }
                }

                if (ui.legalLinks.isNotEmpty()) {
                    item(key = "external_links_hdr", contentType = CT_SECTION_HEADER) {
                        Text(
                            text = "External Links",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        )
                    }
                    val distinctLinks = ui.legalLinks.distinctBy { it.externalUrl }
                    itemsIndexed(
                        items = distinctLinks,
                        key = { idx, link -> "ext_${idx}_${link.externalUrl}" },
                        contentType = { _, _ -> CT_EXTERNAL },
                    ) { _, link ->
                        ExternalLinkRow(link = link, accent = accent, onClick = { onOpenExternalLink(link.externalUrl) })
                        Spacer(Modifier.height(10.dp))
                    }
                }

                if (ui.skippedP2pCount > 0) {
                    item(key = "p2p_note", contentType = CT_NOTE) {
                        Text(
                            text = "${ui.skippedP2pCount} P2P/torrent source(s) skipped (HTTP/HLS only).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MythosColors.TextMuted,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        )
                    }
                }

                item(key = "streams_bottom_spacer") {
                    Spacer(Modifier.height(48.dp))
                }
            }
        }
    }
}

private fun LazyListScope.streamSection(
    group: AddonStreamGroup,
    showHeader: Boolean,
    addonLogoUrl: String?,
    bestRanked: RankedStream?,
    accent: Color,
    showSizeBadges: Boolean = true,
    badgePosition: StreamBadgePosition = StreamBadgePosition.TOP,
    onStreamClick: (StreamCandidate) -> Unit,
    onStreamActionsClick: (RankedStream) -> Unit,
) {
    if (group.streams.isEmpty() && !group.isLoading) return

    if (showHeader) {
        item(key = "hdr_${group.addonId}", contentType = CT_SECTION_HEADER) {
            StreamSectionHeader(
                addonName = if (group.streams.isNotEmpty()) "${group.addonName} · ${group.streams.size}" else group.addonName,
                isLoading = group.isLoading,
                accent = accent,
            )
        }
    }

    itemsIndexed(
        items = group.streams,
        key = { idx, ranked -> "${group.addonId}|${ranked.candidate.id}|${ranked.candidate.url.hashCode()}#$idx" },
        contentType = { _, _ -> CT_STREAM },
    ) { _, ranked ->
        val isBest = bestRanked !== null && bestRanked === ranked
        NuvioStreamCard(
            ranked = ranked,
            addonLogoUrl = addonLogoUrl,
            isBest = isBest,
            accent = accent,
            showSizeBadges = showSizeBadges,
            badgePosition = badgePosition,
            onClick = { onStreamClick(ranked.candidate) },
            onMoreClick = { onStreamActionsClick(ranked) },
        )
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun StreamSectionHeader(
    addonName: String,
    isLoading: Boolean,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = addonName,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = Color.White.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        AnimatedVisibility(visible = isLoading, enter = fadeIn(), exit = fadeOut()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    color = accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Fetching…",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                    color = accent,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun NuvioStreamCard(
    ranked: RankedStream,
    addonLogoUrl: String?,
    isBest: Boolean,
    accent: Color,
    showSizeBadges: Boolean = true,
    badgePosition: StreamBadgePosition = StreamBadgePosition.TOP,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val s = ranked.candidate
    val isCurrent = s.isLastUsed
    val cardShape = RoundedCornerShape(12.dp)
    val customRules = LocalCustomBadgeRules.current
    val precomputedBadges = LocalPrecomputedBadges.current
    // MYTHOS never emits automatic stream badges — only user-configured custom badge rules match here.
    // All regex matching runs off the Main thread in StreamsScreen (O(1) lookup here = locked 120 FPS scroll).
    val badgeKey = remember(s.url, s.filename, s.bingeGroup, s.addonDisplayName, s.title, s.rawDescription, s.providerName) {
        streamBadgeKey(s)
    }
    val matchedBadges = if (customRules.isEmpty()) emptyList() else precomputedBadges[badgeKey].orEmpty()
    val sizeBytes = s.fileSizeBytes?.takeIf { showSizeBadges && it > 0L }
    val titleText = s.addonDisplayName.ifBlank { s.providerName }.ifBlank { "Stream" }
    val subtitleText = s.rawDescription.ifBlank { s.title }.takeIf { it.isNotBlank() && it != titleText }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clip(cardShape)
            .background(
                when {
                    isCurrent -> accent.copy(alpha = 0.14f)
                    else -> Color.White.copy(alpha = 0.055f)
                },
            )
            .border(
                width = if (isCurrent) 1.1.dp else 0.75.dp,
                color = when {
                    isCurrent -> accent.copy(alpha = 0.65f)
                    else -> Color.White.copy(alpha = 0.08f)
                },
                shape = cardShape,
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onMoreClick,
            )
            .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (badgePosition == StreamBadgePosition.TOP && (matchedBadges.isNotEmpty() || sizeBytes != null)) {
                StreamBadgeStrip(badges = matchedBadges, sizeBytes = sizeBytes)
                Spacer(Modifier.height(6.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // `isBest` was computed for every row and never drawn, so the top-ranked stream
                // looked exactly like the rest.
                if (isBest) {
                    Text(
                        text = "BEST",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                        ),
                        color = accent,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(accent.copy(alpha = 0.16f))
                            .border(0.6.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 19.sp,
                    ),
                    color = Color.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            if (subtitleText != null) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    ),
                    color = MythosColors.TextSecondary,
                    maxLines = 10,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (badgePosition == StreamBadgePosition.BOTTOM && (matchedBadges.isNotEmpty() || sizeBytes != null)) {
                Spacer(Modifier.height(7.dp))
                StreamBadgeStrip(badges = matchedBadges, sizeBytes = sizeBytes)
            }
        }

        Spacer(Modifier.width(8.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.widthIn(min = 44.dp, max = 66.dp),
        ) {
            if (!addonLogoUrl.isNullOrBlank()) {
                val context = LocalContext.current
                var logoFailed by remember(addonLogoUrl) { mutableStateOf(false) }
                if (!logoFailed) {
                    val logoReq = remember(context, addonLogoUrl) {
                        ImageRequest.Builder(context)
                            .data(addonLogoUrl)
                            .size(96, 96)
                            .precision(Precision.INEXACT)
                            .build()
                    }
                    AsyncImage(
                        model = logoReq,
                        contentDescription = s.providerName,
                        contentScale = ContentScale.Fit,
                        onError = { logoFailed = true },
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                    Spacer(Modifier.height(2.dp))
                }
            }
            if (s.providerName.isNotBlank()) {
                Text(
                    text = s.providerName,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = MythosColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// Exact NuvioTV StreamBadgeChips geometry & shared request/style caches (20dp chip, 16dp image, 34..92dp width, 6dp radius).
private val NuvioBadgeChipShape = RoundedCornerShape(6.dp)
private val NuvioBadgeDefaultBg = Color(0xFF0A0C0C)
private val nuvioBadgeRequestCache = object : LinkedHashMap<String, ImageRequest>(128, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageRequest>?): Boolean = size > 256
}
private val nuvioBadgeStyleCache = object : LinkedHashMap<String, BadgeVisualStyle>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BadgeVisualStyle>?): Boolean = size > 128
}

private fun obtainBadgeImageRequest(
    appContext: android.content.Context,
    imageUrl: String,
    decodeWidth: Int,
    decodeHeight: Int,
): ImageRequest {
    val cacheKey = "${imageUrl}_${decodeWidth}x${decodeHeight}"
    return synchronized(nuvioBadgeRequestCache) {
        nuvioBadgeRequestCache.getOrPut(cacheKey) {
            ImageRequest.Builder(appContext)
                .data(imageUrl)
                .size(width = decodeWidth, height = decodeHeight)
                .precision(Precision.INEXACT)
                .memoryCacheKey(cacheKey)
                .diskCacheKey(imageUrl)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .crossfade(false)
                .build()
        }
    }
}

private fun obtainBadgeVisualStyle(rule: app.mythos.core.sources.remote.StreamBadgeRule): BadgeVisualStyle {
    val key = "${rule.tagStyle}|${rule.colorHex}|${rule.borderColorHex}|${rule.textColorHex}"
    return synchronized(nuvioBadgeStyleCache) {
        nuvioBadgeStyleCache.getOrPut(key) {
            val st = app.mythos.core.sources.remote.CustomStreamBadgeRules.normalizeTagStyle(rule.tagStyle)
            val fp = app.mythos.core.sources.remote.CustomStreamBadgeRules.parseArgb(rule.colorHex)
            val bp = app.mythos.core.sources.remote.CustomStreamBadgeRules.parseArgb(rule.borderColorHex)
            val tp = app.mythos.core.sources.remote.CustomStreamBadgeRules.parseArgb(rule.textColorHex)
            BadgeVisualStyle(st, fp, bp, tp)
        }
    }
}

@Composable
private fun StreamFileSizeBadge(bytes: Long) {
    val label = remember(bytes) {
        val gib = bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        if (gib >= 1.0) {
            val rounded = (kotlin.math.round(gib * 10.0) / 10.0)
            "SIZE ${String.format(Locale.US, "%.1f GB", rounded)}"
        } else {
            val mib = kotlin.math.round(bytes.toDouble() / (1024.0 * 1024.0)).toInt().coerceAtLeast(1)
            "SIZE $mib MB"
        }
    }
    Box(
        modifier = Modifier
            .height(20.dp)
            .background(NuvioBadgeDefaultBg, NuvioBadgeChipShape)
            .border(0.5.dp, NuvioBadgeDefaultBg, NuvioBadgeChipShape)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 12.sp,
            ),
            color = Color.White,
            maxLines = 1,
        )
    }
}

/**
 * Nuvio-style badge strip: every badge stays on a single line and the line scrolls sideways when
 * it runs out of room (drag the row to reveal the rest) instead of wrapping onto a second line and
 * pushing the stream title down. Touch slop on the horizontal axis leaves vertical list scrolling
 * untouched.
 */
@Composable
private fun StreamBadgeStrip(
    badges: List<app.mythos.core.sources.remote.StreamBadgeRule>,
    sizeBytes: Long?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        badges.forEach { rule -> CustomStreamBadgeChip(rule = rule) }
        if (sizeBytes != null) StreamFileSizeBadge(bytes = sizeBytes)
    }
}

@Composable
private fun CustomStreamBadgeChip(
    rule: app.mythos.core.sources.remote.StreamBadgeRule,
) {
    val (style, fillParsed, borderParsed, textParsed) = remember(
        rule.tagStyle,
        rule.colorHex,
        rule.borderColorHex,
        rule.textColorHex,
    ) {
        obtainBadgeVisualStyle(rule)
    }
    val wantsFill = style == "filled" || style == "filled and bordered"
    val backgroundColor = fillParsed?.takeIf { wantsFill }?.let { Color(it.first) }
    val outlineColor = borderParsed?.let { Color(it.first) }

    if (rule.imageUrl.isNotBlank()) {
        val context = LocalContext.current
        val density = LocalDensity.current
        var imgFailed by remember(rule.imageUrl) { mutableStateOf(false) }
        // Reserve the chip footprint while the bitmap is still in flight so badges appear in one
        // go instead of trickling in as each icon finishes downloading.
        var imgLoaded by remember(rule.imageUrl) { mutableStateOf(false) }
        if (!imgFailed) {
            val decodeHeight = remember(density) { with(density) { 16.dp.roundToPx() } * 2 }
            val decodeWidth = remember(density) { with(density) { 92.dp.roundToPx() } * 2 }
            val req = remember(rule.imageUrl, decodeWidth, decodeHeight) {
                obtainBadgeImageRequest(context.applicationContext, rule.imageUrl, decodeWidth, decodeHeight)
            }
            val needsBoxClip = backgroundColor != null || outlineColor != null
            val chipModifier = Modifier
                .height(20.dp)
                .then(if (backgroundColor != null) Modifier.background(backgroundColor, NuvioBadgeChipShape) else Modifier)
                .then(if (outlineColor != null) Modifier.border(0.5.dp, outlineColor, NuvioBadgeChipShape) else Modifier)
                .then(if (needsBoxClip) Modifier.padding(horizontal = 3.dp, vertical = 2.dp) else Modifier.padding(vertical = 2.dp))
            Box(modifier = chipModifier, contentAlignment = Alignment.Center) {
                if (!imgLoaded) {
                    Box(
                        modifier = Modifier
                            .height(16.dp)
                            .width(34.dp)
                            .background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(3.dp)),
                    )
                }
                AsyncImage(
                    model = req,
                    contentDescription = rule.label,
                    contentScale = ContentScale.Fit,
                    onSuccess = { imgLoaded = true },
                    onError = { imgFailed = true },
                    modifier = Modifier
                        .height(16.dp)
                        .widthIn(min = 34.dp, max = 92.dp),
                )
            }
            return
        }
    }

    val minimal = style == "none"
    val bg = when {
        minimal -> Color.Transparent
        backgroundColor != null -> backgroundColor
        fillParsed != null && style.isEmpty() -> Color(fillParsed.first)
        else -> NuvioBadgeDefaultBg
    }
    val border = when {
        minimal -> Color.Transparent
        outlineColor != null -> outlineColor
        else -> bg
    }
    val lum = bg.red * 0.299f + bg.green * 0.587f + bg.blue * 0.114f
    val fg = textParsed?.let { Color(it.first) }
        ?: if (!minimal && fillParsed != null && bg != NuvioBadgeDefaultBg && fillParsed.second.not() && lum > 0.62f) {
            Color(0xFF0A0B0E)
        } else {
            Color.White
        }
    StreamTagPill(
        label = rule.label,
        bg = bg,
        border = border,
        textColor = fg,
        minimal = minimal,
    )
}

@Composable
private fun StreamTagPill(
    label: String,
    bg: Color,
    border: Color,
    textColor: Color,
    minimal: Boolean = false,
) {
    Box(
        modifier = Modifier
            .height(20.dp)
            .background(bg, NuvioBadgeChipShape)
            .then(if (!minimal && border != Color.Transparent) Modifier.border(0.5.dp, border, NuvioBadgeChipShape) else Modifier)
            .padding(horizontal = if (minimal) 2.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 12.sp,
            ),
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun ExternalLinkRow(
    link: AddonExternalLink,
    accent: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.055f))
            .border(0.75.dp, Color.White.copy(alpha = 0.08f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${link.name} · ${link.label}",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 10.dp),
        )
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StreamActionsBottomSheet(
    ranked: RankedStream,
    isPinned: Boolean,
    onDismiss: () -> Unit,
    onCopyLink: () -> Unit,
    onDownload: () -> Unit,
    onTogglePin: () -> Unit,
    onOpenExternal: () -> Unit,
    onShowDeviceInfo: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val s = ranked.candidate
    val title = s.addonDisplayName.ifBlank { s.providerName }.ifBlank { "Stream" }
    val subtitle = s.rawDescription.ifBlank { s.title }.takeIf { it.isNotBlank() && it != title }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MythosColors.Abyss,
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MythosColors.TextSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            SheetActionRow(Icons.Rounded.ContentCopy, "Copy link") {
                onCopyLink()
                onDismiss()
            }
            SheetActionRow(Icons.Rounded.Download, "Download file") {
                onDownload()
                onDismiss()
            }
            SheetActionRow(
                icon = Icons.Rounded.PushPin,
                label = if (isPinned) "Unpin ${s.providerName.ifBlank { "addon" }}" else "Pin ${s.providerName.ifBlank { "addon" }}",
            ) {
                onTogglePin()
                onDismiss()
            }
            SheetActionRow(Icons.AutoMirrored.Rounded.OpenInNew, "Open in external player") {
                onOpenExternal()
                onDismiss()
            }
            SheetActionRow(Icons.Rounded.Info, "Stream & device info (Score ${ranked.totalScore})") {
                onShowDeviceInfo()
                onDismiss()
            }
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White)
    }
}

@Composable
private fun LoadingStateBlock(
    accent: Color,
    onCancel: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "stream_skel")
    val shimmerAlpha by transition.animateFloat(
        initialValue = 0.04f,
        targetValue = 0.11f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "stream_skel_alpha",
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                Text(
                    text = "Finding streams…",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                    color = accent,
                )
            }
            TextButton(onClick = onCancel, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) {
                Text("Cancel", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
            }
        }
        repeat(5) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = shimmerAlpha)),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.55f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = shimmerAlpha * 1.4f)),
                    )
                    Box(
                        Modifier
                            .fillMaxWidth(0.85f)
                            .height(11.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = shimmerAlpha * 1.1f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyStateBlock(
    title: String,
    message: String,
    actionLabel: String,
    accent: Color,
    onAction: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.SearchOff,
            contentDescription = null,
            tint = MythosColors.TextMuted.copy(alpha = 0.6f),
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MythosColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MythosColors.TextMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Button(
            onClick = onAction,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
            shape = RoundedCornerShape(10.dp),
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(actionLabel)
        }
    }
}

@Composable
private fun FooterLoadingBlock(
    remainingCount: Int,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            color = accent,
            strokeWidth = 2.dp,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "Checking $remainingCount more addon${if (remainingCount == 1) "" else "s"}…",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
            color = accent,
        )
    }
}

private fun List<Pair<String, String>>.withPinnedPairsFirst(pinnedSourceIds: Set<String>): List<Pair<String, String>> {
    if (pinnedSourceIds.isEmpty()) return this
    return sortedBy { if (it.first in pinnedSourceIds) 0 else 1 }
}

private fun List<AddonStreamGroup>.withPinnedGroupsFirst(pinnedSourceIds: Set<String>): List<AddonStreamGroup> {
    if (pinnedSourceIds.isEmpty()) return this
    return sortedBy { if (it.addonId in pinnedSourceIds) 0 else 1 }
}

private fun findLastUsedItemIndex(
    groups: List<AddonStreamGroup>,
    showHeader: Boolean,
    isTarget: (RankedStream) -> Boolean,
): Int? {
    var index = 0
    for (group in groups) {
        if (group.streams.isEmpty() && !group.isLoading) continue
        if (showHeader) index++
        for (stream in group.streams) {
            if (isTarget(stream)) return index
            index++
        }
    }
    return null
}

private fun parseBadgeColor(colorHex: String, fallback: Color): Color {
    val clean = colorHex.trim()
    if (clean.isEmpty()) return fallback
    return runCatching {
        Color(android.graphics.Color.parseColor(if (clean.startsWith("#")) clean else "#$clean"))
    }.getOrDefault(fallback)
}

private fun Long.toPlaybackClock(): String {
    val totalSeconds = (this / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
