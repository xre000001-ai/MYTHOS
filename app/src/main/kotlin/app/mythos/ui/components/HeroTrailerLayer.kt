package app.mythos.ui.components

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.mythos.core.model.NuvioBehaviorPolicies
import kotlinx.coroutines.delay

/**
 * Reusable Nuvio-style hero background trailer layer for Home and Details screens.
 * - Supports both direct video streams (`.mp4`/`.m3u8`) via Media3 ExoPlayer and YouTube links
 *   via a cookie-less `youtube-nocookie.com` embed.
 * - Waits [startDelaySec] before starting so artwork stays crisp during rapid scrolling/swiping.
 * - Pauses/disposes immediately when offscreen or when the Activity stops.
 */
@OptIn(UnstableApi::class)
@Composable
fun HeroTrailerLayer(
    trailerUrl: String?,
    enabled: Boolean,
    isVisible: Boolean,
    startUnmuted: Boolean,
    startDelaySec: Int,
    mutedOverride: Boolean? = null,
    modifier: Modifier = Modifier,
    onActiveChanged: (Boolean) -> Unit = {},
) {
    val cleanUrl = remember(trailerUrl) { trailerUrl?.trim()?.takeIf { it.isNotEmpty() } }
    val directVideo = remember(cleanUrl) { NuvioBehaviorPolicies.isDirectVideoUrl(cleanUrl) }
    val youtubeId = remember(cleanUrl, directVideo) {
        if (directVideo) null else NuvioBehaviorPolicies.extractYouTubeVideoId(cleanUrl)
    }
    val canPlay = enabled && isVisible && cleanUrl != null && (directVideo || youtubeId != null)

    var delayedReady by remember(cleanUrl, canPlay, startDelaySec) { mutableStateOf(false) }
    val effectiveMuted = mutedOverride ?: !startUnmuted
    val lifecycleOwner = LocalLifecycleOwner.current
    var lifecycleResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            lifecycleResumed = when (event) {
                Lifecycle.Event.ON_RESUME -> true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> false
                else -> lifecycleResumed
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(canPlay, lifecycleResumed, cleanUrl, startDelaySec) {
        if (!canPlay || !lifecycleResumed) {
            delayedReady = false
            onActiveChanged(false)
            return@LaunchedEffect
        }
        delayedReady = false
        val waitMs = startDelaySec.coerceIn(0, 30) * 1_000L
        if (waitMs > 0L) delay(waitMs)
        delayedReady = true
        onActiveChanged(true)
    }

    DisposableEffect(Unit) {
        onDispose { onActiveChanged(false) }
    }

    AnimatedVisibility(
        visible = canPlay && lifecycleResumed && delayedReady,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (directVideo && cleanUrl != null) {
                DirectTrailerPlayer(
                    videoUrl = cleanUrl,
                    muted = effectiveMuted,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (youtubeId != null) {
                YouTubeEmbedTrailer(
                    videoId = youtubeId,
                    muted = effectiveMuted,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * Compact circular mute/unmute button rendered alongside hero overlay controls while a trailer plays.
 */
@Composable
fun HeroTrailerMuteChip(
    muted: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.56f))
            .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = if (muted) "Unmute trailer" else "Mute trailer",
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun DirectTrailerPlayer(
    videoUrl: String,
    muted: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val player = remember(videoUrl) {
        runCatching {
            ExoPlayer.Builder(context.applicationContext).build().apply {
                repeatMode = Player.REPEAT_MODE_ALL
                volume = if (muted) 0f else 1f
                setMediaItem(ExoMediaItem.fromUri(videoUrl))
                prepare()
                playWhenReady = true
            }
        }.getOrNull()
    }
    LaunchedEffect(player, muted) {
        player?.volume = if (muted) 0f else 1f
    }
    DisposableEffect(player) {
        onDispose { runCatching { player?.release() } }
    }
    if (player != null) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
            },
            update = { view -> if (view.player !== player) view.player = player },
            modifier = modifier,
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubeEmbedTrailer(
    videoId: String,
    muted: Boolean,
    modifier: Modifier = Modifier,
) {
    val embedUrl = remember(videoId, muted) {
        val m = if (muted) 1 else 0
        "https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&mute=$m&controls=0&loop=1&playlist=$videoId&playsinline=1&rel=0&modestbranding=1&iv_load_policy=3"
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                runCatching {
                    wv.onPause()
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                    wv.clearHistory()
                    wv.removeAllViews()
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                runCatching { CookieManager.getInstance().setAcceptCookie(false) }
                settings.apply {
                    javaScriptEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    mediaPlaybackRequiresUserGesture = false
                    domStorageEnabled = false
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    loadWithOverviewMode = true
                    useWideViewPort = true
                }
                tag = embedUrl
                loadUrl(embedUrl)
                webViewRef = this
            }
        },
        update = { wv ->
            if (wv.tag != embedUrl) {
                wv.tag = embedUrl
                wv.loadUrl(embedUrl)
            }
        },
        modifier = modifier,
    )
}
