package app.mythos.ai.data

import app.mythos.ai.domain.AiFailure
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * A cooldown is the one part of the router that decides where a message is sent, so it is pinned
 * here: which failures bench a provider, for how long, and what clears it.
 */
class ProviderHealthTest {

    private fun failure(kind: AiFailure.Kind, retryAfterSec: Long? = null) =
        AiFailure(kind = kind, message = kind.name.lowercase(), retryAfterSec = retryAfterSec)

    @Test
    fun quotaFailureBenchesTheProviderAndTheAnswerAtOnce() {
        val health = AiProviderHealth()
        val seconds = health.recordFailure("groq", failure(AiFailure.Kind.QUOTA, retryAfterSec = 30))
        assertThat(seconds).isEqualTo(30L)
        assertThat(health.isCooling("groq")).isTrue()
        assertThat(health.reasonFor("groq")).isEqualTo("QUOTA")
        // Another provider is untouched: the point is to route, not to stop.
        assertThat(health.isCooling("gemini")).isFalse()
    }

    @Test
    fun aBadKeyIsBenchedLongerThanAServerBlip() {
        val health = AiProviderHealth()
        val server = health.recordFailure("openrouter", failure(AiFailure.Kind.SERVER))
        val auth = health.recordFailure("openai", failure(AiFailure.Kind.AUTH))
        assertThat(server).isEqualTo(60L)
        assertThat(auth).isEqualTo(900L)
    }

    @Test
    fun aRejectedModelDoesNotBenchTheProvider() {
        // The host is fine; the model id is what was rejected. Benching the provider here would
        // hide every other model it offers.
        val health = AiProviderHealth()
        val seconds = health.recordFailure("groq", failure(AiFailure.Kind.MODEL))
        assertThat(seconds).isEqualTo(0L)
        assertThat(health.isCooling("groq")).isFalse()
    }

    @Test
    fun repeatedFailuresGrowTheWaitButNeverForever() {
        val health = AiProviderHealth()
        val first = health.recordFailure("groq", failure(AiFailure.Kind.SERVER))
        val second = health.recordFailure("groq", failure(AiFailure.Kind.SERVER))
        val third = health.recordFailure("groq", failure(AiFailure.Kind.SERVER))
        assertThat(first).isEqualTo(60L)
        assertThat(second).isEqualTo(120L)
        assertThat(third).isEqualTo(240L)
        repeat(10) { health.recordFailure("groq", failure(AiFailure.Kind.SERVER)) }
        assertThat(health.cooldownRemainingSec("groq")).isAtMost(900)
    }

    @Test
    fun anAnswerClearsTheCooldownImmediately() {
        val health = AiProviderHealth()
        health.recordFailure("gemini", failure(AiFailure.Kind.QUOTA))
        assertThat(health.isCooling("gemini")).isTrue()
        health.recordSuccess("gemini")
        assertThat(health.isCooling("gemini")).isFalse()
        assertThat(health.cooling()).isEmpty()
    }

    @Test
    fun aCooldownExpiresOnItsOwn() {
        val health = AiProviderHealth()
        health.recordFailure("groq", failure(AiFailure.Kind.SERVER))
        // Two minutes later the bench is empty without anyone having to clear it.
        val later = System.currentTimeMillis() + 120_000
        assertThat(health.cooldownRemainingSec("groq", now = later)).isEqualTo(0L)
        assertThat(health.cooling(now = later)).isEmpty()
    }

    @Test
    fun resetForgetsEveryBench() {
        val health = AiProviderHealth()
        health.recordFailure("groq", failure(AiFailure.Kind.QUOTA))
        health.recordFailure("gemini", failure(AiFailure.Kind.AUTH))
        assertThat(health.cooling()).hasSize(2)
        health.reset()
        assertThat(health.cooling()).isEmpty()
    }
}
