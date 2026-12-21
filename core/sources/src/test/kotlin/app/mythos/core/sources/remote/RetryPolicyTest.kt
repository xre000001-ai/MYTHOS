package app.mythos.core.sources.remote

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RetryPolicyTest {

    @Test
    fun jitterDelayMs_staysStrictlyWithinConfiguredBounds() {
        assertThat(RetryPolicy.jitterDelayMs(0L)).isEqualTo(0L)
        assertThat(RetryPolicy.jitterDelayMs(1_000L, jitterFraction = 0.0, randomUnitDouble = 0.0)).isEqualTo(1_000L)
        assertThat(RetryPolicy.jitterDelayMs(1_000L, jitterFraction = 0.15, randomUnitDouble = 0.0)).isEqualTo(850L)
        assertThat(RetryPolicy.jitterDelayMs(1_000L, jitterFraction = 0.15, randomUnitDouble = 0.5)).isEqualTo(1_000L)
        assertThat(RetryPolicy.jitterDelayMs(1_000L, jitterFraction = 0.15, randomUnitDouble = 1.0)).isEqualTo(1_150L)
        assertThat(RetryPolicy.jitterDelayMs(200L, jitterFraction = 0.50, randomUnitDouble = 0.0)).isEqualTo(200L)
    }

    @Test
    fun computeBackoffMs_honorsScheduleAndServerRetryAfter() {
        val schedule = longArrayOf(250L, 650L, 1_200L)
        assertThat(RetryPolicy.computeBackoffMs(1, schedule, randomUnitDouble = 0.5)).isEqualTo(250L)
        assertThat(RetryPolicy.computeBackoffMs(2, schedule, randomUnitDouble = 0.5)).isEqualTo(650L)
        assertThat(RetryPolicy.computeBackoffMs(99, schedule, randomUnitDouble = 0.5)).isEqualTo(1_200L)
        assertThat(RetryPolicy.computeBackoffMs(1, schedule, serverRetryAfterMs = 1_500L, randomUnitDouble = 0.5))
            .isEqualTo(1_500L)
        assertThat(RetryPolicy.computeBackoffMs(3, schedule, serverRetryAfterMs = 400L, randomUnitDouble = 0.5))
            .isEqualTo(1_200L)
    }

    @Test
    fun detectHttp200ErrorMessage_flagsErrorOnlyEnvelopesWithoutFalsePositives() {
        assertThat(RetryPolicy.detectHttp200ErrorMessage("""{"error":"upstream timeout"}"""))
            .isEqualTo("upstream timeout")
        assertThat(RetryPolicy.detectHttp200ErrorMessage("""{"err":"rate limit exceeded"}"""))
            .isEqualTo("rate limit exceeded")
        assertThat(RetryPolicy.detectHttp200ErrorMessage("""{"error":{"message":"503 Service Unavailable"}}"""))
            .isEqualTo("503 Service Unavailable")

        // Valid Stremio responses MUST NEVER be flagged even if they also mention an error/message key.
        assertThat(RetryPolicy.detectHttp200ErrorMessage("""{"meta":null}""")).isNull()
        assertThat(RetryPolicy.detectHttp200ErrorMessage("""{"meta":{"id":"tt1","name":"Dune"}}""")).isNull()
        assertThat(RetryPolicy.detectHttp200ErrorMessage("""{"metas":[],"error":"ignored"}""")).isNull()
        assertThat(RetryPolicy.detectHttp200ErrorMessage("""{"streams":[]}""")).isNull()
        assertThat(RetryPolicy.detectHttp200ErrorMessage("""{"subtitles":[]}""")).isNull()
        assertThat(RetryPolicy.detectHttp200ErrorMessage("""{"id":"my.addon","resources":["meta"]}""")).isNull()
    }

    @Test
    fun isTransientErrorMessage_distinguishesTransientFromPermanentErrors() {
        assertThat(RetryPolicy.isTransientErrorMessage("upstream timeout")).isTrue()
        assertThat(RetryPolicy.isTransientErrorMessage("Rate limit exceeded")).isTrue()
        assertThat(RetryPolicy.isTransientErrorMessage("Cloudflare 522 origin unreachable")).isTrue()
        assertThat(RetryPolicy.isTransientErrorMessage("ECONNRESET")).isTrue()
        assertThat(RetryPolicy.isTransientErrorMessage("Invalid API key")).isFalse()
        assertThat(RetryPolicy.isTransientErrorMessage("Title not found")).isFalse()
        assertThat(RetryPolicy.isTransientErrorMessage(null)).isFalse()
    }
}
