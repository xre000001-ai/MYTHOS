package app.mythos.core.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.extractor.text.SubtitleExtractor
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.ts.AdtsExtractor
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import app.mythos.core.model.CatalogOrganizer
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegMediaSourceFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.SubtitleRenderingMode
import okhttp3.OkHttpClient
import java.util.Locale

/**
 * Organized container/demuxer, subtitle transcoding, transport DataSource,
 * and HLS/DASH/SmoothStreaming/RTSP/Progressive/FFmpeg-libavformat MediaSource pipeline.
 *
 * Key guarantees:
 * - Single shared MPEG-TS extractor flag mask (access units, non-IDR keyframes, HDMV DTS, splice ignore)
 * - Optional tolerant malformed-container extractor mode (ignore broken edit lists / TFDT / MKV cues,
 *   merge fragmented SIDX, multi-PMT TS, always-CBR seeking for corrupt headers)
 * - Native FFmpeg `libavformat` + `libass 0.17.5` (`SubtitleRenderingMode.FFMPEG`) fallback demuxer
 *   for malformed/exotic progressive containers (AVI, WMV, ASF, FLV, RMVB, MPEG-PS/TS, broken MKV/MP4)
 * - Sidecar subtitles transcoded via SubtitleExtractor for Media3 1.11+/1.12+ (avoids legacy TextRenderer crash)
 * - Host-aware subtitle HTTP headers (video Referer/Origin/Cookie sent ONLY to same-host sidecars)
 * - Transparent PngTsUnwrapDataSource wrapper for disguised HLS segments (`tsDa`, post-`IEND`, etc.)
 */
@OptIn(UnstableApi::class)
internal object PlayerMediaSourcePipeline {

    private const val TS_EXTRACTOR_FLAGS =
        DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
            DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
            DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS or
            DefaultTsPayloadReaderFactory.FLAG_IGNORE_SPLICE_INFO_STREAM

    private const val TS_TIMESTAMP_SEARCH_PACKETS = 3000
    private const val HLS_TIMESTAMP_INIT_TIMEOUT_MS = 5_000L

    fun createExtractorsFactory(
        subtitleParserFactory: SubtitleParser.Factory,
        tolerantMalformedMode: Boolean = false,
    ): DefaultExtractorsFactory {
        val factory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setTextTrackTranscodingEnabled(true)
            .setSubtitleParserFactory(subtitleParserFactory)
            .setTsExtractorMode(TsExtractor.MODE_MULTI_PMT)
            .setTsExtractorTimestampSearchBytes(TS_TIMESTAMP_SEARCH_PACKETS * TsExtractor.TS_PACKET_SIZE)
            .setTsExtractorFlags(TS_EXTRACTOR_FLAGS)
            .setAdtsExtractorFlags(
                if (tolerantMalformedMode) {
                    AdtsExtractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING_ALWAYS
                } else {
                    AdtsExtractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING
                },
            )
            .setMp3ExtractorFlags(
                if (tolerantMalformedMode) {
                    Mp3Extractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING_ALWAYS
                } else {
                    Mp3Extractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING
                },
            )
        if (tolerantMalformedMode) {
            factory
                .setConstantBitrateSeekingAlwaysEnabled(true)
                .setMatroskaExtractorFlags(MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES)
                .setMp4ExtractorFlags(Mp4Extractor.FLAG_WORKAROUND_IGNORE_EDIT_LISTS)
                .setFragmentedMp4ExtractorFlags(
                    FragmentedMp4Extractor.FLAG_WORKAROUND_IGNORE_EDIT_LISTS or
                        FragmentedMp4Extractor.FLAG_WORKAROUND_IGNORE_TFDT_BOX or
                        FragmentedMp4Extractor.FLAG_MERGE_FRAGMENTED_SIDX,
                )
        }
        return factory
    }

    fun createHlsExtractorFactory(subtitleParserFactory: SubtitleParser.Factory): DefaultHlsExtractorFactory =
        DefaultHlsExtractorFactory(
            TS_EXTRACTOR_FLAGS,
            /* exposeCea608WhenMissingDeclarations = */ true,
        )
            .setSubtitleParserFactory(subtitleParserFactory)
            .experimentalParseSubtitlesDuringExtraction(true)

    fun isCacheableVodUrl(url: String, mimeOverride: String?): Boolean {
        val clean = url.trim().lowercase(Locale.ROOT)
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) return false
        if (StreamPlaybackPolicy.looksLikeManifestRelayUrl(url)) return false
        val path = clean.substringBefore('#').substringBefore('?')
        if (path.endsWith(".m3u8") || path.endsWith(".mpd") || path.endsWith(".ism") || path.endsWith(".isml")) {
            return false
        }
        val mime = mimeOverride ?: StreamPlaybackPolicy.guessContainerMimeType(url)
        return mime != MimeTypes.APPLICATION_M3U8 &&
            mime != MimeTypes.APPLICATION_MPD &&
            mime != MimeTypes.APPLICATION_SS
    }

    fun buildDataSourceFactory(
        context: Context,
        requestUrl: String,
        userAgent: String,
        headers: Map<String, String>,
        useFallbackHttp: Boolean,
        okHttpClient: OkHttpClient,
        cache: SimpleCache? = null,
    ): DataSource.Factory {
        val httpFactory: HttpDataSource.Factory = if (useFallbackHttp) {
            val host = runCatching { requestUrl.toUri().host?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
            val readTimeoutMs = if (StreamPlaybackPolicy.isLoopbackHost(host)) 65_000 else 25_000
            DefaultHttpDataSource.Factory()
                .setUserAgent(userAgent)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(readTimeoutMs)
                .setAllowCrossProtocolRedirects(true)
                .setKeepPostFor302Redirects(true)
                .setDefaultRequestProperties(headers)
        } else {
            OkHttpDataSource.Factory(okHttpClient)
                .setUserAgent(userAgent)
                .setDefaultRequestProperties(headers)
        }
        val baseFactory: DataSource.Factory = DefaultDataSource.Factory(context, httpFactory)
        return if (cache != null) {
            CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(baseFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        } else {
            baseFactory
        }
    }

    fun buildMediaItem(
        url: String,
        mimeOverride: String?,
        subtitles: List<ExternalSubtitleInput>,
    ): Pair<MediaItem, String?> {
        val mime = mimeOverride ?: StreamPlaybackPolicy.guessContainerMimeType(url)
        val subConfigs = subtitles.mapNotNull { sub ->
            val clean = sub.url.trim()
            if (
                !CatalogOrganizer.isHttpUrl(clean) &&
                !clean.startsWith("file://", ignoreCase = true) &&
                !clean.startsWith("content://", ignoreCase = true)
            ) {
                return@mapNotNull null
            }
            MediaItem.SubtitleConfiguration.Builder(clean.toUri())
                .setMimeType(StreamPlaybackPolicy.guessSubtitleMimeType(clean, sub.label))
                .setLanguage(sub.language)
                .setLabel(sub.label.ifBlank { sub.language.uppercase(Locale.ROOT) })
                .build()
        }
        val item = MediaItem.Builder()
            .setUri(url)
            .apply { if (mime != null) setMimeType(mime) }
            .setSubtitleConfigurations(subConfigs)
            .build()
        return item to mime
    }

    fun buildDefaultMediaSourceFactory(
        dataSourceFactory: DataSource.Factory,
        extractorsFactory: DefaultExtractorsFactory,
        subtitleParserFactory: SubtitleParser.Factory,
        loadErrorHandlingPolicy: LoadErrorHandlingPolicy,
    ): DefaultMediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
        .setSubtitleParserFactory(subtitleParserFactory)
        .experimentalParseSubtitlesDuringExtraction(true)
        .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)

    fun buildMediaSource(
        context: Context,
        mediaItem: MediaItem,
        videoUrl: String,
        headers: Map<String, String>,
        userAgentResolver: (url: String, sanitized: SanitizedHeaders) -> String,
        useFallbackHttp: Boolean,
        okHttpClient: OkHttpClient,
        cache: SimpleCache?,
        useChunklessHls: Boolean,
        extractorsFactory: DefaultExtractorsFactory,
        hlsExtractorFactory: DefaultHlsExtractorFactory,
        subtitleParserFactory: SubtitleParser.Factory,
        loadErrorHandlingPolicy: LoadErrorHandlingPolicy,
        useFfmpegDemuxer: Boolean = false,
    ): MediaSource {
        val sanitized = StreamPlaybackPolicy.sanitizeHeaders(headers)
        val videoUa = userAgentResolver(videoUrl, sanitized)
        val local = mediaItem.localConfiguration
        val mimeLower = local?.mimeType?.lowercase(Locale.ROOT).orEmpty()
        val isHls = mimeLower == MimeTypes.APPLICATION_M3U8.lowercase(Locale.ROOT) ||
            mimeLower == "application/vnd.apple.mpegurl"
        val isDash = mimeLower == MimeTypes.APPLICATION_MPD.lowercase(Locale.ROOT)
        val isSs = mimeLower == MimeTypes.APPLICATION_SS.lowercase(Locale.ROOT)
        if (!isHls || local == null) {
            // Native FFmpeg libavformat + libass 0.17.5 demuxer for malformed/exotic progressive containers.
            // Strip subtitleConfigurations before calling FfmpegMediaSourceFactory so cross-host sidecar
            // subtitles (OpenSubtitles/SubDL) never inherit video Referer/Origin/Cookie headers.
            if (useFfmpegDemuxer && local != null && !isDash && !isSs && local.drmConfiguration == null) {
                val rawVideoDataSourceFactory = buildDataSourceFactory(
                    context = context,
                    requestUrl = videoUrl,
                    userAgent = videoUa,
                    headers = sanitized.headers,
                    useFallbackHttp = useFallbackHttp,
                    okHttpClient = okHttpClient,
                    cache = null,
                )
                val primaryItem = if (local.subtitleConfigurations.isEmpty()) {
                    mediaItem
                } else {
                    mediaItem.buildUpon().setSubtitleConfigurations(emptyList()).build()
                }
                val ffSource = FfmpegMediaSourceFactory(rawVideoDataSourceFactory)
                    .createMediaSource(primaryItem, SubtitleRenderingMode.FFMPEG)
                return mergeExternalSubtitles(
                    context = context,
                    primarySource = ffSource,
                    subtitleConfigs = local.subtitleConfigurations,
                    videoUrl = videoUrl,
                    rawVideoDataSourceFactory = rawVideoDataSourceFactory,
                    useFallbackHttp = useFallbackHttp,
                    okHttpClient = okHttpClient,
                    subtitleParserFactory = subtitleParserFactory,
                    loadErrorHandlingPolicy = loadErrorHandlingPolicy,
                )
            }
            val dataSourceFactory = buildDataSourceFactory(
                context = context,
                requestUrl = videoUrl,
                userAgent = videoUa,
                headers = sanitized.headers,
                useFallbackHttp = useFallbackHttp,
                okHttpClient = okHttpClient,
                cache = cache,
            )
            return buildDefaultMediaSourceFactory(
                dataSourceFactory = dataSourceFactory,
                extractorsFactory = extractorsFactory,
                subtitleParserFactory = subtitleParserFactory,
                loadErrorHandlingPolicy = loadErrorHandlingPolicy,
            ).createMediaSource(mediaItem)
        }

        val rawVideoDataSourceFactory = buildDataSourceFactory(
            context = context,
            requestUrl = videoUrl,
            userAgent = videoUa,
            headers = sanitized.headers,
            useFallbackHttp = useFallbackHttp,
            okHttpClient = okHttpClient,
            cache = null,
        )
        val hlsDataSourceFactory = PngTsUnwrapDataSource.Factory(rawVideoDataSourceFactory)
        val hlsMediaItem = if (local.subtitleConfigurations.isEmpty()) {
            mediaItem
        } else {
            mediaItem.buildUpon().setSubtitleConfigurations(emptyList()).build()
        }
        val hlsSource = HlsMediaSource.Factory(hlsDataSourceFactory)
            .setAllowChunklessPreparation(useChunklessHls)
            .setExtractorFactory(hlsExtractorFactory)
            .setSubtitleParserFactory(subtitleParserFactory)
            .experimentalParseSubtitlesDuringExtraction(true)
            .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
            .setTimestampAdjusterInitializationTimeoutMs(HLS_TIMESTAMP_INIT_TIMEOUT_MS)
            .createMediaSource(hlsMediaItem)

        return mergeExternalSubtitles(
            context = context,
            primarySource = hlsSource,
            subtitleConfigs = local.subtitleConfigurations,
            videoUrl = videoUrl,
            rawVideoDataSourceFactory = rawVideoDataSourceFactory,
            useFallbackHttp = useFallbackHttp,
            okHttpClient = okHttpClient,
            subtitleParserFactory = subtitleParserFactory,
            loadErrorHandlingPolicy = loadErrorHandlingPolicy,
        )
    }

    private fun mergeExternalSubtitles(
        context: Context,
        primarySource: MediaSource,
        subtitleConfigs: List<MediaItem.SubtitleConfiguration>,
        videoUrl: String,
        rawVideoDataSourceFactory: DataSource.Factory,
        useFallbackHttp: Boolean,
        okHttpClient: OkHttpClient,
        subtitleParserFactory: SubtitleParser.Factory,
        loadErrorHandlingPolicy: LoadErrorHandlingPolicy,
    ): MediaSource {
        if (subtitleConfigs.isEmpty()) return primarySource

        // Clean header-free DataSource for cross-host sidecar subtitles (e.g. OpenSubtitles/SubDL),
        // preventing video host Referer/Origin/Cookie headers from triggering HTTP 403.
        val crossHostSubDataSourceFactory by lazy {
            buildDataSourceFactory(
                context = context,
                requestUrl = videoUrl,
                userAgent = StreamPlaybackPolicy.BROWSER_USER_AGENT,
                headers = emptyMap(),
                useFallbackHttp = useFallbackHttp,
                okHttpClient = okHttpClient,
                cache = null,
            )
        }

        // Media3 1.11+/1.12+ disables legacy TextRenderer decoding by default: transcode sidecar subtitles
        // via SubtitleExtractor inside ProgressiveMediaSource to avoid raw text/vtt crashes.
        val subSources = ArrayList<MediaSource>(subtitleConfigs.size)
        for (subCfg in subtitleConfigs) {
            val resolvedMime = subCfg.mimeType?.takeIf { it.isNotBlank() }
                ?: StreamPlaybackPolicy.guessSubtitleMimeType(subCfg.uri.toString(), subCfg.label)
            val format = Format.Builder()
                .setSampleMimeType(resolvedMime)
                .setLanguage(subCfg.language)
                .setSelectionFlags(subCfg.selectionFlags)
                .setRoleFlags(subCfg.roleFlags)
                .setLabel(subCfg.label)
                .setId(subCfg.id)
                .build()
            if (!subtitleParserFactory.supportsFormat(format)) continue
            val subExtractorFactory = ExtractorsFactory {
                arrayOf(SubtitleExtractor(subtitleParserFactory.create(format), format))
            }
            val subUrl = subCfg.uri.toString()
            val subFactory = if (StreamPlaybackPolicy.shouldUseVideoHeadersForSubtitle(videoUrl, subUrl)) {
                rawVideoDataSourceFactory
            } else {
                crossHostSubDataSourceFactory
            }
            runCatching {
                val subMediaItem = MediaItem.Builder().setUri(subCfg.uri).build()
                ProgressiveMediaSource.Factory(subFactory, subExtractorFactory)
                    .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                    .createMediaSource(subMediaItem)
            }.getOrNull()?.let { subSources += it }
        }
        return if (subSources.isEmpty()) primarySource else MergingMediaSource(primarySource, *subSources.toTypedArray())
    }
}
