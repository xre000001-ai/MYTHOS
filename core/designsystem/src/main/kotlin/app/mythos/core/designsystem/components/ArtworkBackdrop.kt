package app.mythos.core.designsystem.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Precision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.graphics.Bitmap

/**
 * The artwork backdrop used by the Cinematic and Dominant Color background modes.
 *
 * A full-resolution backdrop blurred at draw time is the most expensive thing this app can put on
 * screen: the GPU re-blurs a 1920x1080 texture every frame, which is where the Streams screen used
 * to stutter. The picture behind a page is never seen sharp, so there is no reason to keep the
 * pixels. It is fetched at [THUMBNAIL_PX] — a 64 KB bitmap — blurred once on a background thread
 * with a box blur, and stretched over the screen by the GPU for free. That is also how Nuvio does
 * it, and it makes the difference between a blurred page and a scrolling one.
 */

/** The size the artwork is fetched and blurred at. Large enough to keep shapes, tiny enough to blur. */
private const val THUMBNAIL_PX = 128

/** How far below a billboard the page wash takes to reach full strength, as a page fraction. */
private const val WASH_FADE = 0.16f

/** How many titles keep their prepared backdrop in memory. 128² × 4 B ≈ 64 KB each. */
private const val CACHE_ENTRIES = 8

/** One prepared title: the small sharp copy, its blurred copy and its dominant colour. */
private class PreparedArtwork(
    val sharp: Bitmap,
    val blurred: Bitmap,
    val dominant: Color?,
)

/**
 * Access-ordered cache so the title the reader keeps coming back to stays warm and the ones they
 * have moved past are the first to go. Guarded by [CACHE_LOCK] because preparation runs off the
 * main thread; never iterated from the UI thread.
 */
private val cache = object : LinkedHashMap<String, PreparedArtwork>(CACHE_ENTRIES, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PreparedArtwork>?): Boolean =
        size > CACHE_ENTRIES
}
private val CACHE_LOCK = Any()

/** What one title's artwork gives the page: a blurred image and the colour it is made of. */
data class ArtworkBackdrop(
    val image: ImageBitmap? = null,
    val dominant: Color? = null,
    val ready: Boolean = false,
)

/**
 * Prepares [url] once per title and hands back the blurred bitmap and its dominant colour.
 *
 * Nothing is fetched while [enabled] is false, so Normal mode costs exactly nothing — no request,
 * no bitmap, no thread.
 */
@Composable
fun rememberArtworkBackdrop(url: String?, enabled: Boolean = true): ArtworkBackdrop {
    val context = LocalContext.current
    val key = url?.trim().orEmpty()
    var prepared by remember(key) { mutableStateOf<ArtworkBackdrop>(ArtworkBackdrop()) }

    LaunchedEffect(key, enabled) {
        if (!enabled || key.isEmpty()) {
            prepared = ArtworkBackdrop()
            return@LaunchedEffect
        }
        // A warm entry paints on the first frame, which is what stops the background from
        // popping in a moment after the page.
        val cached = synchronized(CACHE_LOCK) { cache[key] }
        if (cached != null) {
            prepared = cached.toBackdrop()
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(key)
                    // EXACT keeps the provider from handing back a 4K texture we would throw away.
                    .size(THUMBNAIL_PX)
                    .precision(Precision.EXACT)
                    .build()
                val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult
                    ?: return@runCatching null
                val source = (result.image as? BitmapImage)?.bitmap ?: return@runCatching null
                prepare(source)
            }.getOrNull()
        } ?: return@LaunchedEffect
        synchronized(CACHE_LOCK) { cache[key] = loaded }
        prepared = loaded.toBackdrop()
    }

    return prepared
}

private fun PreparedArtwork.toBackdrop() = ArtworkBackdrop(
    image = blurred.asImageBitmap(),
    dominant = dominant,
    ready = true,
)

/** Downscale, blur and sample. Runs on a background thread; touches no Compose state. */
private fun prepare(source: Bitmap): PreparedArtwork? {
    if (source.width <= 0 || source.height <= 0) return null
    // Hardware bitmaps cannot be read pixel by pixel, and a request this small may still be one.
    val readable = if (source.config == Bitmap.Config.HARDWARE) {
        source.copy(Bitmap.Config.ARGB_8888, false) ?: return null
    } else {
        source
    }
    val scale = THUMBNAIL_PX.toFloat() / maxOf(readable.width, readable.height)
    val sharp = if (scale < 1f) {
        Bitmap.createScaledBitmap(
            readable,
            (readable.width * scale).toInt().coerceAtLeast(1),
            (readable.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    } else {
        readable
    }
    val width = sharp.width
    val height = sharp.height
    val pixels = IntArray(width * height)
    sharp.getPixels(pixels, 0, width, 0, 0, width, height)
    blurPixels(pixels, width, height)
    val blurred = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    return PreparedArtwork(sharp = sharp, blurred = blurred, dominant = extractAmbientArtworkColor(sharp))
}

/**
 * Three box-blur passes, horizontal and vertical, working on a sliding window: each pass is a
 * subtraction and an addition per pixel instead of a [`radius`]² kernel. Six passes over a 128²
 * image is a few milliseconds, which is why this can run per title without being felt.
 */
private fun blurPixels(pixels: IntArray, width: Int, height: Int) {
    if (width <= 0 || height <= 0 || pixels.size != width * height) return
    val scratch = IntArray(pixels.size)
    val radius = (minOf(width, height) / 12).coerceAtLeast(2)
    repeat(3) {
        blurPass(pixels, scratch, width, height, radius, horizontal = true)
        blurPass(scratch, pixels, width, height, radius, horizontal = false)
    }
}

private fun blurPass(
    source: IntArray,
    target: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    horizontal: Boolean,
) {
    val length = if (horizontal) width else height
    val lines = if (horizontal) height else width
    val stride = if (horizontal) 1 else width
    val count = radius * 2 + 1

    repeat(lines) { line ->
        val start = if (horizontal) line * width else line
        var alpha = 0
        var red = 0
        var green = 0
        var blue = 0
        for (offset in -radius..radius) {
            val pixel = source[start + offset.coerceIn(0, length - 1) * stride]
            alpha += pixel ushr 24
            red += (pixel ushr 16) and 255
            green += (pixel ushr 8) and 255
            blue += pixel and 255
        }
        repeat(length) { position ->
            target[start + position * stride] = ((alpha / count) shl 24) or
                ((red / count) shl 16) or ((green / count) shl 8) or (blue / count)
            val leaving = source[start + (position - radius).coerceAtLeast(0) * stride]
            val entering = source[start + (position + radius + 1).coerceAtMost(length - 1) * stride]
            alpha += (entering ushr 24) - (leaving ushr 24)
            red += ((entering ushr 16) and 255) - ((leaving ushr 16) and 255)
            green += ((entering ushr 8) and 255) - ((leaving ushr 8) and 255)
            blue += (entering and 255) - (leaving and 255)
        }
    }
}

/**
 * The scrim over a blurred backdrop: darker at the edges, so white text keeps its contrast at the
 * top of the page and the content at the bottom never fights the picture.
 */
private val backdropScrim = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.34f),
    0.55f to Color.Black.copy(alpha = 0.48f),
    1f to Color.Black.copy(alpha = 0.64f),
)

/**
 * Paints a prepared backdrop over the whole page, fading between titles instead of cutting.
 *
 * [extraScrim] darkens it further where a page needs more contrast than the standard scrim — the
 * Streams list, which is dense text on a picture.
 */
@Composable
fun CinematicBackdrop(
    backdrop: ArtworkBackdrop,
    modifier: Modifier = Modifier,
    extraScrim: Float = 0f,
    /**
     * Where the wash is allowed to begin, as a fraction of the page height.
     *
     * A page that puts a sharp billboard across the top is showing the same artwork twice: sharp in
     * the billboard, blurred behind the page. At the billboard's bottom edge the wash used to be at
     * full strength already, so the eye caught one straight line where a photograph turned into a
     * smear — "it suddenly goes blurry". With a start point the wash is held at zero under the
     * billboard and grows in over [WASH_FADE] of the page below it, which is a cross-fade the eye
     * reads as depth instead of as an edge. 0 keeps the whole-page wash every other screen wants.
     */
    washStartFraction: Float = 0f,
) {
    val washMask = remember(washStartFraction) {
        if (washStartFraction <= 0f) {
            null
        } else {
            // Stops have to climb: a duplicate would be a malformed gradient, and a start this far
            // down the page lands the end exactly on 1f.
            val start = washStartFraction.coerceIn(0.02f, 0.86f)
            val end = (start + WASH_FADE).coerceAtMost(1f)
            val stops = buildList {
                add(0f to Color.Transparent)
                add(start to Color.Transparent)
                if (end > start) add(end to Color.White)
                if (end < 1f) add(1f to Color.White)
            }
            Brush.verticalGradient(*stops.toTypedArray())
        }
    }
    Box(modifier.fillMaxSize()) {
        Crossfade(
            targetState = backdrop.image,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            label = "cinematicBackdrop",
        ) { image ->
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = if (washMask == null) {
                        Modifier.fillMaxSize()
                    } else {
                        // DstIn keeps the picture and multiplies its alpha by the mask, which needs
                        // its own compositing layer — without Offscreen the mask would also eat the
                        // page colour underneath.
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(brush = washMask, blendMode = BlendMode.DstIn)
                            }
                    },
                )
            }
        }
        Box(Modifier.fillMaxSize().background(backdropScrim))
        if (extraScrim > 0f) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = extraScrim.coerceIn(0f, 1f))))
        }
    }
}

/**
 * Nuvio's Dominant Color background: the surface colour pulled 42 % towards the artwork's own
 * colour. A full blend would be a flat poster-coloured page with no contrast left; a fifth of the
 * way keeps the page dark and gives it the film's cast.
 */
fun dominantBackgroundColor(dominant: Color?, surface: Color): Color {
    if (dominant == null) return surface
    val fraction = 0.42f
    return Color(
        red = surface.red + (dominant.red - surface.red) * fraction,
        green = surface.green + (dominant.green - surface.green) * fraction,
        blue = surface.blue + (dominant.blue - surface.blue) * fraction,
        alpha = 1f,
    )
}
