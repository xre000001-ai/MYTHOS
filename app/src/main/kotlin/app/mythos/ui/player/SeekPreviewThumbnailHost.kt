package app.mythos.ui.player

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.core.player.StreamPlaybackPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Lazy, memory-safe scrubbing preview bubble implementing NuvioTV PR #3909 / Mobile-Enhanced PR #376:
 * - Zero visual footprint when [enabled] is false or user is not actively dragging the seek bar.
 * - Skips live streams, HLS/DASH playlists (`.m3u8`/`.mpd`), metered mobile data (unless
 *   [allowMobileData] is true), and low-RAM devices (< 2.5 GB total RAM).
 * - Debounces extraction (220 ms), keeps a small LRU frame cache (24 entries), and releases
 *   [MediaMetadataRetriever] cleanly on dispose.
 */
@Composable
fun SeekPreviewThumbnailBubble(
    enabled: Boolean,
    allowMobileData: Boolean,
    isScrubbing: Boolean,
    isLive: Boolean,
    streamUrl: String,
    headers: Map<String, String>,
    previewPositionMs: Long,
    formattedTime: String,
    modifier: Modifier = Modifier,
) {
    // This bubble leaves composition the moment the finger lifts, so anything remembered below an
    // early return is thrown away between two scrub gestures: the frame cache was rebuilt on every
    // gesture and not a single extracted frame was ever reused. State that has to outlive a gesture
    // belongs above the returns.
    val cache = remember(streamUrl) { LruCache<Long, Bitmap>(24) }
    var bitmap by remember(streamUrl) { mutableStateOf<Bitmap?>(null) }
    val context = LocalContext.current
    val allowed = remember(streamUrl, allowMobileData) {
        val clean = streamUrl.trim()
        val path = clean.substringBefore('?').substringBefore('#').lowercase()
        // Covers the extensionless and relay manifests too: a `/vh/<tok>` or `/proxy/hls/<id>` URL
        // has no extension, and a retriever asked for a frame there just stalls on the network once
        // per scrub tick.
        // A path whose last segment carries no extension at all is a relay or an API endpoint far
        // more often than it is a file: asking MediaMetadataRetriever for a frame there blocks the
        // scrub for a whole network timeout. Treat it like a manifest.
        val lastSegment = path.substringAfterLast('/', "")
        val extensionless = lastSegment.isNotEmpty() && !lastSegment.contains('.')
        val unsupportedContainer = extensionless || path.endsWith(".m3u8") || path.endsWith(".mpd") ||
            path.endsWith(".ism") || path.endsWith(".isml") ||
            StreamPlaybackPolicy.looksLikeManifestRelayUrl(clean) ||
            StreamPlaybackPolicy.guessContainerMimeType(clean).let {
                it == "application/x-mpegURL" || it == "application/dash+xml" ||
                    it == "application/vnd.ms-sstr+xml"
            }
        val httpOrFile = clean.startsWith("http://") || clean.startsWith("https://") || clean.startsWith("file://") || clean.startsWith("content://")
        val networkOk = if (clean.startsWith("file://") || clean.startsWith("content://")) {
            true
        } else {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val metered = runCatching { cm?.isActiveNetworkMetered ?: false }.getOrDefault(false)
            !metered || allowMobileData
        }
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val ramOk = runCatching {
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            mi.totalMem == 0L || mi.totalMem >= 2_500_000_000L
        }.getOrDefault(true)
        httpOrFile && !unsupportedContainer && networkOk && ramOk
    }
    if (!enabled || !isScrubbing || isLive || streamUrl.isBlank() || !allowed) return

    // Bucket requests to 5-second boundaries so minor finger jitter hits cache instantly
    val bucketMs = ((previewPositionMs.coerceAtLeast(0L) / 5_000L) * 5_000L)

    LaunchedEffect(streamUrl, bucketMs) {
        cache.get(bucketMs)?.let {
            bitmap = it
            return@LaunchedEffect
        }
        delay(220L)
        val extracted = withContext(Dispatchers.IO) {
            var retriever: MediaMetadataRetriever? = null
            try {
                retriever = MediaMetadataRetriever()
                if (streamUrl.startsWith("http://") || streamUrl.startsWith("https://")) {
                    retriever.setDataSource(streamUrl, headers)
                } else {
                    retriever.setDataSource(streamUrl)
                }
                val scaled = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        bucketMs * 1_000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        240,
                        135,
                    )
                } else {
                    null
                }
                scaled ?: retriever.getFrameAtTime(
                    bucketMs * 1_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                )
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever?.release() }
            }
        }
        if (extracted != null) {
            cache.put(bucketMs, extracted)
            bitmap = extracted
        }
    }

    DisposableEffect(cache) {
        onDispose { cache.evictAll() }
    }

    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Color(0xE60B0B10))
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(148.dp)
                .height(84.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color(0xFF14141C)),
            contentAlignment = Alignment.Center,
        ) {
            bitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Seek preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } ?: Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                color = Color.White,
            )
        }
        Text(
            text = formattedTime,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp),
            color = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.padding(top = 3.dp, bottom = 1.dp),
        )
    }
}
