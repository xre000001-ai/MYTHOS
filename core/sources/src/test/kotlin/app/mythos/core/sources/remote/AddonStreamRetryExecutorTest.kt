package app.mythos.core.sources.remote

import app.mythos.core.model.AddonStreamRetryConfig
import app.mythos.core.model.AddonStreamRetryMode
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AddonStreamRetryExecutorTest {

    @Test
    fun disabledOrNullConfigRunsSingleFetchWithoutRetry() = runTest {
        val calls = mutableListOf<Boolean>()
        val resultNull = AddonStreamRetryExecutor.execute(null) { isRetry ->
            calls += isRetry
            Result.success("single-null")
        }
        val resultOff = AddonStreamRetryExecutor.execute(
            AddonStreamRetryConfig(mode = AddonStreamRetryMode.OFF, delaySeconds = 5),
        ) { isRetry ->
            calls += isRetry
            Result.success("single-off")
        }
        assertThat(resultNull.getOrNull()).isEqualTo("single-null")
        assertThat(resultOff.getOrNull()).isEqualTo("single-off")
        assertThat(calls).containsExactly(false, false).inOrder()
    }

    @Test
    fun afterFirstResponseWaitsDiscardsFirstAndReturnsRetryOnly() = runTest {
        val events = mutableListOf<String>()
        val cfg = AddonStreamRetryConfig(mode = AddonStreamRetryMode.AFTER_FIRST_RESPONSE)
        val result = AddonStreamRetryExecutor.execute(cfg) { isRetry ->
            if (!isRetry) {
                events += "first-start@${testScheduler.currentTime}"
                delay(7_000L)
                events += "first-done@${testScheduler.currentTime}"
                Result.success("partial-first-response")
            } else {
                events += "retry-start@${testScheduler.currentTime}"
                delay(1_500L)
                events += "retry-done@${testScheduler.currentTime}"
                Result.success("full-retry-response")
            }
        }
        assertThat(result.getOrNull()).isEqualTo("full-retry-response")
        assertThat(events).containsExactly(
            "first-start@0",
            "first-done@7000",
            "retry-start@7000",
            "retry-done@8500",
        ).inOrder()
    }

    @Test
    fun afterFirstResponseStillRetriesWhenFirstFails() = runTest {
        var attempts = 0
        val cfg = AddonStreamRetryConfig(mode = AddonStreamRetryMode.AFTER_FIRST_RESPONSE)
        val result = AddonStreamRetryExecutor.execute(cfg) { isRetry ->
            attempts++
            if (!isRetry) {
                delay(3_000L)
                Result.failure(IllegalStateException("warmup failure"))
            } else {
                Result.success("recovered-on-retry")
            }
        }
        assertThat(attempts).isEqualTo(2)
        assertThat(result.getOrNull()).isEqualTo("recovered-on-retry")
    }

    @Test
    fun afterDelayFiresRetryWhileFirstRequestIsStillInFlight() = runTest {
        val events = mutableListOf<String>()
        var firstCancelled = false
        val cfg = AddonStreamRetryConfig(mode = AddonStreamRetryMode.AFTER_DELAY, delaySeconds = 5)
        val result = AddonStreamRetryExecutor.execute(cfg) { isRetry ->
            if (!isRetry) {
                events += "first-start@${testScheduler.currentTime}"
                try {
                    delay(12_000L)
                    events += "first-done@${testScheduler.currentTime}"
                    Result.success("partial-first-response")
                } catch (ce: CancellationException) {
                    firstCancelled = true
                    throw ce
                }
            } else {
                events += "retry-start@${testScheduler.currentTime}"
                delay(1_000L)
                events += "retry-done@${testScheduler.currentTime}"
                Result.success("full-retry-response")
            }
        }
        assertThat(result.getOrNull()).isEqualTo("full-retry-response")
        assertThat(firstCancelled).isTrue()
        assertThat(events).containsExactly(
            "first-start@0",
            "retry-start@5000",
            "retry-done@6000",
        ).inOrder()
    }

    @Test
    fun afterDelayWaitsFullDelayWhenFirstFinishesEarlyAndDiscardsFirst() = runTest {
        val events = mutableListOf<String>()
        val cfg = AddonStreamRetryConfig(mode = AddonStreamRetryMode.AFTER_DELAY, delaySeconds = 5)
        val result = AddonStreamRetryExecutor.execute(cfg) { isRetry ->
            if (!isRetry) {
                events += "first-start@${testScheduler.currentTime}"
                delay(2_000L)
                events += "first-done@${testScheduler.currentTime}"
                Result.success("partial-first-response")
            } else {
                events += "retry-start@${testScheduler.currentTime}"
                delay(500L)
                events += "retry-done@${testScheduler.currentTime}"
                Result.success("full-retry-response")
            }
        }
        assertThat(result.getOrNull()).isEqualTo("full-retry-response")
        assertThat(events).containsExactly(
            "first-start@0",
            "first-done@2000",
            "retry-start@5000",
            "retry-done@5500",
        ).inOrder()
    }

    @Test
    fun afterDelayContinuesToRetryWhenFirstThrowsNonCancellationException() = runTest {
        val cfg = AddonStreamRetryConfig(mode = AddonStreamRetryMode.AFTER_DELAY, delaySeconds = 4)
        val result = AddonStreamRetryExecutor.execute(cfg) { isRetry ->
            if (!isRetry) {
                delay(1_000L)
                throw RuntimeException("boom")
            } else {
                Result.success("retry-ok")
            }
        }
        assertThat(result.getOrNull()).isEqualTo("retry-ok")
    }

    @Test
    fun afterDelayPropagatesOuterCancellationCleanly() = runTest {
        var firstCancelled = false
        var retryCalled = false
        val cfg = AddonStreamRetryConfig(mode = AddonStreamRetryMode.AFTER_DELAY, delaySeconds = 5)
        val job = async {
            AddonStreamRetryExecutor.execute(cfg) { isRetry ->
                if (!isRetry) {
                    try {
                        delay(10_000L)
                        Result.success("first")
                    } catch (ce: CancellationException) {
                        firstCancelled = true
                        throw ce
                    }
                } else {
                    retryCalled = true
                    Result.success("retry")
                }
            }
        }
        advanceTimeBy(2_000L)
        runCurrent()
        job.cancel()
        runCurrent()
        assertThat(firstCancelled).isTrue()
        assertThat(retryCalled).isFalse()
        assertThat(job.isCancelled).isTrue()
    }

    @Test
    fun configClampsDelayAndFormatsBadgeLabels() {
        assertThat(
            AddonStreamRetryConfig(AddonStreamRetryMode.OFF, delaySeconds = 5).badgeLabel(),
        ).isEmpty()
        assertThat(
            AddonStreamRetryConfig(AddonStreamRetryMode.AFTER_DELAY, delaySeconds = 0).clampedDelaySeconds,
        ).isEqualTo(AddonStreamRetryConfig.MIN_DELAY_SECONDS)
        assertThat(
            AddonStreamRetryConfig(AddonStreamRetryMode.AFTER_DELAY, delaySeconds = 99).clampedDelaySeconds,
        ).isEqualTo(AddonStreamRetryConfig.MAX_DELAY_SECONDS)
        assertThat(
            AddonStreamRetryConfig(AddonStreamRetryMode.AFTER_DELAY, delaySeconds = 7).badgeLabel(),
        ).isEqualTo("RETRY 7s")
        assertThat(
            AddonStreamRetryConfig(AddonStreamRetryMode.AFTER_FIRST_RESPONSE).badgeLabel(),
        ).isEqualTo("RETRY 1ST")
    }

    @Test
    fun configMapSerializesAndDeserializesWithJsonCodec() {
        val json = Json { ignoreUnknownKeys = true }
        val serializer = MapSerializer(serializer<String>(), AddonStreamRetryConfig.serializer())
        val original = mapOf(
            "phoenix" to AddonStreamRetryConfig(AddonStreamRetryMode.AFTER_DELAY, delaySeconds = 5),
            "slow-addon" to AddonStreamRetryConfig(AddonStreamRetryMode.AFTER_FIRST_RESPONSE),
        )
        val encoded = json.encodeToString(serializer, original)
        val decoded = json.decodeFromString(serializer, encoded)
        assertThat(decoded).isEqualTo(original)
    }
}
