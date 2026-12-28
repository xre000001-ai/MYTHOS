package app.mythos.core.player.mpv

import android.content.Context
import android.util.AttributeSet
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import `is`.xyz.mpv.MPV
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Thread-safe, zero-ANR port of NuvioTV's NuvioBaseMpvView (GPL-3.0) backed by
 * `io.github.abdallahmehiz:mpv-android-lib:0.2.2` (`is.xyz.mpv.MPV`).
 *
 * All blocking `libmpv` calls (asset copy, init, option setup, property reads/writes,
 * `loadfile`, `close`) run off the Android Main thread so the UI never freezes or drops frames.
 */
abstract class MythosBaseMpvView(context: Context, attrs: AttributeSet?) : SurfaceView(context, attrs),
    SurfaceHolder.Callback {

    protected val mpvLock = Any()

    @Volatile
    private var mpvInstance: MPV? = null

    @Volatile
    protected var isClosing: Boolean = false
        private set

    @Volatile
    private var isDestroyed: Boolean = false

    @Volatile
    private var surfaceAttached: Boolean = false

    @Volatile
    private var attachedSurface: Surface? = null

    @Volatile
    private var filePath: String? = null

    @Volatile
    private var voInUse: String = "gpu"

    /** Dedicated single-thread executor per active MPV view (stops surface callbacks from blocking UI). */
    private val surfaceExecutor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "mythos-mpv-surface").apply { isDaemon = true }
    }

    val mpv: MPV
        get() = synchronized(mpvLock) {
            mpvInstance ?: MPV(context.applicationContext).also { mpvInstance = it }
        }

    protected fun activeMpvOrNull(): MPV? = if (isClosing || isDestroyed) null else mpvInstance

    fun markClosing() {
        isClosing = true
    }

    fun initialize(configDir: String, cacheDir: String) {
        synchronized(mpvLock) {
            if (isClosing || isDestroyed) return
            val instance = mpv
            instance.setConfigDir(configDir)
            instance.setCacheDir(cacheDir)
            initOptions()
            postInitOptions()
            instance.setOptionString("force-window", "no")
            instance.setOptionString("idle", "once")
            observeProperties()
        }
        post {
            if (!isClosing && !isDestroyed) {
                holder.addCallback(this)
                val existing = holder.surface
                val w = width
                val h = height
                if (existing?.isValid == true) {
                    runCatching {
                        surfaceExecutor.execute {
                            attachSurfaceSafely(existing, w, h)
                            onSurfaceAttachedAsync(existing)
                        }
                    }
                }
            }
        }
    }

    fun destroy() {
        isClosing = true
        post { runCatching { holder.removeCallback(this) } }
        synchronized(mpvLock) {
            if (isDestroyed) return
            isDestroyed = true
            val instance = mpvInstance
            mpvInstance = null
            surfaceAttached = false
            attachedSurface = null
            if (instance != null) {
                runCatching {
                    instance.setPropertyString("vo", "null")
                    instance.setPropertyString("force-window", "no")
                    instance.detachSurface()
                }
                runCatching { instance.close() }
            }
        }
        surfaceExecutor.shutdownNow()
    }

    protected abstract fun initOptions()
    protected abstract fun postInitOptions()
    protected abstract fun observeProperties()

    fun playFile(filePath: String) {
        this.filePath = filePath
    }

    protected fun consumePendingFilePath(): String? {
        val pending = filePath
        filePath = null
        return pending
    }

    fun setVo(vo: String) {
        voInUse = vo
        activeMpvOrNull()?.setOptionString("vo", vo)
    }

    protected fun attachSurfaceSafely(surface: Surface, w: Int, h: Int): Boolean {
        if (isClosing || isDestroyed || !surface.isValid) return false
        synchronized(mpvLock) {
            if (isClosing || isDestroyed || !surface.isValid) return false
            val instance = mpvInstance ?: return false
            if (surfaceAttached && attachedSurface === surface) {
                if (w > 0 && h > 0) {
                    runCatching { instance.setPropertyString("android-surface-size", "${w}x$h") }
                }
                val pendingFile = consumePendingFilePath()
                if (pendingFile != null) {
                    runCatching {
                        instance.setPropertyString("force-window", "yes")
                        instance.setPropertyString("vo", voInUse)
                        instance.command("loadfile", pendingFile, "replace")
                    }
                }
                return true
            }
            Log.w(TAG, "attaching surface (${w}x$h)")
            runCatching {
                instance.attachSurface(surface)
                surfaceAttached = true
                attachedSurface = surface
                instance.setPropertyString("force-window", "yes")
                if (w > 0 && h > 0) {
                    instance.setPropertyString("android-surface-size", "${w}x$h")
                }
                instance.setPropertyString("vo", voInUse)
                val pendingFile = consumePendingFilePath()
                if (pendingFile != null) {
                    instance.command("loadfile", pendingFile, "replace")
                }
            }
            return surfaceAttached && attachedSurface === surface
        }
    }

    protected fun attachedValidSurfaceLocked(): Surface? =
        if (surfaceAttached) attachedSurface?.takeIf { it.isValid } else null

    protected open fun onSurfaceAttachedAsync(surface: Surface) = Unit

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (isClosing || isDestroyed || width <= 0 || height <= 0) return
        runCatching {
            surfaceExecutor.execute {
                synchronized(mpvLock) {
                    if (isClosing || isDestroyed) return@execute
                    val instance = mpvInstance ?: return@execute
                    runCatching { instance.setPropertyString("android-surface-size", "${width}x$height") }
                }
            }
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        if (isClosing || isDestroyed) return
        val surface = holder.surface ?: return
        val w = width
        val h = height
        runCatching {
            surfaceExecutor.execute {
                attachSurfaceSafely(surface, w, h)
                onSurfaceAttachedAsync(surface)
            }
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        // Return immediately if stopAndRelease() is already closing libmpv off-thread.
        if (isClosing || isDestroyed) return
        // Never take mpvLock on the Android Main thread. `surfaceDestroyed` is called on Main and
        // libmpv can hold that lock while it renders a frame, so detaching inline stalled the UI
        // thread on every PiP resize and screen-off. The surface executor is single-threaded and
        // shares its queue with attachSurface, so the ordering of attach/detach is unchanged.
        runCatching {
            surfaceExecutor.execute {
                synchronized(mpvLock) {
                    if (isClosing || isDestroyed) return@synchronized
                    val instance = mpvInstance ?: return@synchronized
                    Log.w(TAG, "detaching surface")
                    runCatching {
                        instance.setPropertyString("vo", "null")
                        instance.setPropertyString("force-window", "no")
                        instance.detachSurface()
                    }
                    surfaceAttached = false
                    attachedSurface = null
                }
            }
        }
    }

    companion object {
        private const val TAG = "mpv"
    }
}
