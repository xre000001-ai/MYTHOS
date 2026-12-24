package app.mythos.core.sources.remote

import app.mythos.core.model.AddonStreamRetryConfig
import app.mythos.core.model.AddonStreamRetryMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Per-addon stream pre-warm / auto-retry executor for addons (such as Phoenix) whose first
 * request warms upstream caches and returns incomplete results, requiring a retry to fetch
 * the full stream list on the user's first tap.
 */
object AddonStreamRetryExecutor {

    suspend fun <T> execute(
        config: AddonStreamRetryConfig?,
        fetch: suspend (isRetry: Boolean) -> Result<T>,
    ): Result<T> {
        val active = config?.takeIf { it.isEnabled } ?: return fetch(false)
        return when (active.mode) {
            AddonStreamRetryMode.OFF -> fetch(false)

            AddonStreamRetryMode.AFTER_FIRST_RESPONSE -> {
                try {
                    fetch(false)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // Attempt #1 only warms the addon; discard its error and proceed to the retry.
                }
                fetch(true)
            }

            AddonStreamRetryMode.AFTER_DELAY -> coroutineScope {
                val delayMs = active.clampedDelaySeconds * 1_000L
                val firstJob = launch {
                    try {
                        fetch(false)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        // Attempt #1 only warms the addon; never cancel the scheduled retry.
                    }
                }
                val retryDeferred = async {
                    delay(delayMs)
                    fetch(true)
                }
                val retryResult = retryDeferred.await()
                firstJob.cancel()
                retryResult
            }
        }
    }
}
