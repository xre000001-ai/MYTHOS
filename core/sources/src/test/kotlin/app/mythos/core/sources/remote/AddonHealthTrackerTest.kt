package app.mythos.core.sources.remote

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class AddonHealthTrackerTest {

    @Test
    fun rateLimit429_triggersImmediateClampedCooldown_andExpires() {
        var now = 1_000L
        val tracker = AddonHealthTracker { now }

        tracker.recordFailure("a", AddonHttpException(429, retryAfterMs = 2_000L))
        assertThat(tracker.isInCooldown("a")).isTrue()
        assertThat(tracker.remainingCooldownMs("a")).isEqualTo(5_000L) // clamped min 5s

        now += 5_000L
        assertThat(tracker.isInCooldown("a")).isFalse()

        tracker.recordFailure("b", AddonHttpException(429, retryAfterMs = 120_000L))
        assertThat(tracker.remainingCooldownMs("b")).isEqualTo(60_000L) // clamped max 60s

        tracker.recordFailure("c", AddonHttpException(429, retryAfterMs = null))
        assertThat(tracker.remainingCooldownMs("c")).isEqualTo(15_000L) // default 15s
    }

    @Test
    fun http404And403AndBadJson_neverPenalizeAddonHealth() {
        val tracker = AddonHealthTracker { 10_000L }

        repeat(5) {
            tracker.recordFailure("kitsu", AddonHttpException(404))
            tracker.recordFailure("kitsu", AddonHttpException(403))
            tracker.recordFailure("kitsu", IllegalStateException("No metadata returned"))
            tracker.recordFailure("kitsu", UnknownHostException("offline"))
        }
        assertThat(tracker.isInCooldown("kitsu")).isFalse()
    }

    @Test
    fun twoConsecutiveTransientErrors_triggerSoftCooldown_andSuccessResets() {
        var now = 10_000L
        val tracker = AddonHealthTracker { now }

        tracker.recordFailure("tmdb", AddonHttpException(503))
        assertThat(tracker.isInCooldown("tmdb")).isFalse()

        tracker.recordFailure("tmdb", SocketTimeoutException("timeout"))
        assertThat(tracker.isInCooldown("tmdb")).isTrue()
        assertThat(tracker.remainingCooldownMs("tmdb")).isEqualTo(15_000L)

        // Success immediately clears cooldown and consecutive error counter.
        tracker.recordSuccess("tmdb")
        assertThat(tracker.isInCooldown("tmdb")).isFalse()

        tracker.recordFailure("tmdb", IOException("connection reset"))
        assertThat(tracker.isInCooldown("tmdb")).isFalse()

        now += 1_000L
        tracker.recordFailure("tmdb", Exception("Addon timed out"))
        assertThat(tracker.isInCooldown("tmdb")).isTrue()

        tracker.reset()
        assertThat(tracker.isInCooldown("tmdb")).isFalse()
    }

    @Test
    fun resourceScopedCooldown_isolatesCatalogFailuresFromMeta() {
        val now = 20_000L
        val tracker = AddonHealthTracker { now }

        tracker.recordFailure("xperience", AddonHttpException(503), now, AddonHealthTracker.RESOURCE_CATALOG)
        tracker.recordFailure("xperience", SocketTimeoutException("timeout"), now, AddonHealthTracker.RESOURCE_CATALOG)

        assertThat(tracker.isInCooldown("xperience", now, AddonHealthTracker.RESOURCE_CATALOG)).isTrue()
        assertThat(tracker.isInCooldown("xperience", now, AddonHealthTracker.RESOURCE_META)).isFalse()
        assertThat(tracker.isInCooldown("xperience", now, AddonHealthTracker.RESOURCE_STREAM)).isFalse()

        tracker.recordSuccess("xperience", AddonHealthTracker.RESOURCE_CATALOG)
        assertThat(tracker.isInCooldown("xperience", now, AddonHealthTracker.RESOURCE_CATALOG)).isFalse()
    }

    @Test
    fun cloudflare522_triggersTransientCooldownAfterTwoFailures() {
        val now = 30_000L
        val tracker = AddonHealthTracker { now }

        tracker.recordFailure("cfaddon", AddonHttpException(522), now, AddonHealthTracker.RESOURCE_META)
        assertThat(tracker.isInCooldown("cfaddon", now, AddonHealthTracker.RESOURCE_META)).isFalse()

        tracker.recordFailure("cfaddon", AddonHttpException(522), now, AddonHealthTracker.RESOURCE_META)
        assertThat(tracker.isInCooldown("cfaddon", now, AddonHealthTracker.RESOURCE_META)).isTrue()
    }
}
