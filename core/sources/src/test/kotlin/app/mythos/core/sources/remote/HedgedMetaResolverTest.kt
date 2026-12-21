package app.mythos.core.sources.remote

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HedgedMetaResolverTest {

    private data class FakeMeta(
        val source: String,
        val rich: Boolean,
        val hasEps: Boolean = true,
        val extra: String = "",
    )

    @Test
    fun fastRichPrimary_skipsAllFallbackAddons_zeroExtraQuota() = runTest {
        val called = mutableListOf<String>()
        val (winner, errors) = HedgedMetaResolver.resolve(
            targets = listOf("a", "b", "c"),
            hedgeDelayMs = 1_500L,
            isRich = { it.rich },
            hasEpisodes = { it.hasEps },
            mergeEnrich = { p, s -> p.copy(extra = s.source) },
            mergeEpisodes = { p, s -> p.copy(hasEps = s.hasEps, extra = s.source) },
            fetch = { id ->
                called += id
                delay(200L)
                FakeMeta(source = id, rich = true) to null
            },
        )
        assertThat(winner?.source).isEqualTo("a")
        assertThat(called).containsExactly("a")
        assertThat(errors).isEmpty()
        assertThat(testScheduler.currentTime).isEqualTo(200L)
    }

    @Test
    fun stallingPrimary_hedgesAfterDelay_andFastSecondaryWins() = runTest {
        val called = mutableListOf<String>()
        val (winner, _) = HedgedMetaResolver.resolve(
            targets = listOf("slow", "fast", "never"),
            hedgeDelayMs = 1_500L,
            isRich = { it.rich },
            hasEpisodes = { it.hasEps },
            mergeEnrich = { p, s -> p.copy(extra = s.source) },
            mergeEpisodes = { p, s -> p.copy(hasEps = s.hasEps, extra = s.source) },
            fetch = { id ->
                called += id
                when (id) {
                    "slow" -> {
                        delay(9_000L)
                        FakeMeta("slow", rich = true) to null
                    }
                    else -> {
                        delay(300L)
                        FakeMeta(id, rich = true) to null
                    }
                }
            },
        )
        assertThat(winner?.source).isEqualTo("fast")
        assertThat(called).containsExactly("slow", "fast").inOrder()
        assertThat(testScheduler.currentTime).isEqualTo(1_800L)
    }

    @Test
    fun immediatePrimaryFailure_launchesSecondaryWithoutWaitingHedgeDelay() = runTest {
        val (winner, errors) = HedgedMetaResolver.resolve(
            targets = listOf("fail", "ok"),
            hedgeDelayMs = 1_500L,
            isRich = { it.rich },
            hasEpisodes = { it.hasEps },
            mergeEnrich = { p, s -> p.copy(extra = s.source) },
            mergeEpisodes = { p, s -> p.copy(hasEps = s.hasEps, extra = s.source) },
            fetch = { id ->
                if (id == "fail") {
                    delay(50L)
                    null to "fail: HTTP 429"
                } else {
                    delay(200L)
                    FakeMeta("ok", rich = true) to null
                }
            },
        )
        assertThat(winner?.source).isEqualTo("ok")
        assertThat(errors).containsExactly("fail: HTTP 429")
        assertThat(testScheduler.currentTime).isEqualTo(250L)
    }

    @Test
    fun sparsePrimary_emitsPartialImmediately_andTimesOutSlowEnrichment() = runTest {
        val partials = mutableListOf<FakeMeta>()
        val (winner, _) = HedgedMetaResolver.resolve(
            targets = listOf("sparse", "hang"),
            hedgeDelayMs = 1_500L,
            enrichTimeoutMs = 3_500L,
            isRich = { it.rich },
            hasEpisodes = { it.hasEps },
            mergeEnrich = { p, s -> p.copy(extra = s.source) },
            mergeEpisodes = { p, s -> p.copy(hasEps = s.hasEps, extra = s.source) },
            onPartial = { partials += it },
            fetch = { id ->
                if (id == "sparse") {
                    delay(150L)
                    FakeMeta("sparse", rich = false, hasEps = true) to null
                } else {
                    delay(10_000L)
                    FakeMeta("hang", rich = true, hasEps = true) to null
                }
            },
        )
        assertThat(partials.map { it.source }).containsExactly("sparse")
        assertThat(winner?.source).isEqualTo("sparse")
        assertThat(testScheduler.currentTime).isEqualTo(3_650L)
    }

    @Test
    fun zeroEpisodeSeries_hedgesPastEmptyAddons_untilEpisodesArrive() = runTest {
        val (winner, _) = HedgedMetaResolver.resolve(
            targets = listOf("noeps1", "noeps2", "hasEps"),
            hedgeDelayMs = 1_500L,
            isRich = { it.rich && it.hasEps },
            hasEpisodes = { it.hasEps },
            mergeEnrich = { p, s -> p.copy(extra = s.source) },
            mergeEpisodes = { p, s -> p.copy(hasEps = true, extra = s.source) },
            fetch = { id ->
                delay(100L)
                when (id) {
                    "hasEps" -> FakeMeta(id, rich = false, hasEps = true) to null
                    else -> FakeMeta(id, rich = false, hasEps = false) to null
                }
            },
        )
        assertThat(winner?.source).isEqualTo("noeps1")
        assertThat(winner?.hasEps).isTrue()
        assertThat(winner?.extra).isEqualTo("hasEps")
    }

    @Test
    fun sparsePrimary_enrichesPastSparseFallback_untilRichBackdropArrives() = runTest {
        val called = mutableListOf<String>()
        val (winner, _) = HedgedMetaResolver.resolve(
            targets = listOf("sparse0", "sparse1", "rich2", "never3"),
            hedgeDelayMs = 1_500L,
            enrichTimeoutMs = 3_500L,
            maxEnrichFallbacks = 3,
            isRich = { it.rich },
            hasEpisodes = { it.hasEps },
            mergeEnrich = { p, s -> p.copy(rich = p.rich || s.rich, extra = listOf(p.extra, s.source).filter { it.isNotEmpty() }.joinToString(",")) },
            mergeEpisodes = { p, s -> p.copy(hasEps = s.hasEps, rich = p.rich || s.rich, extra = s.source) },
            fetch = { id ->
                called += id
                delay(100L)
                FakeMeta(source = id, rich = id == "rich2") to null
            },
        )
        assertThat(winner?.source).isEqualTo("sparse0")
        assertThat(winner?.rich).isTrue()
        assertThat(called).containsExactly("sparse0", "sparse1", "rich2").inOrder()
    }

    @Test
    fun sparsePrimary_launchesNextFallback_whenFirstEnrichTimesOut() = runTest {
        val called = mutableListOf<String>()
        val (winner, _) = HedgedMetaResolver.resolve(
            targets = listOf("sparse0", "hang1", "rich2"),
            hedgeDelayMs = 1_500L,
            enrichTimeoutMs = 2_000L,
            maxEnrichFallbacks = 3,
            isRich = { it.rich },
            hasEpisodes = { it.hasEps },
            mergeEnrich = { p, s -> p.copy(rich = p.rich || s.rich, extra = s.source) },
            mergeEpisodes = { p, s -> p.copy(hasEps = s.hasEps, rich = p.rich || s.rich, extra = s.source) },
            fetch = { id ->
                called += id
                when (id) {
                    "sparse0" -> { delay(100L); FakeMeta(id, rich = false) to null }
                    "hang1" -> { delay(10_000L); FakeMeta(id, rich = true) to null }
                    else -> { delay(150L); FakeMeta(id, rich = true) to null }
                }
            },
        )
        assertThat(winner?.source).isEqualTo("sparse0")
        assertThat(winner?.rich).isTrue()
        assertThat(winner?.extra).isEqualTo("rich2")
        assertThat(called).containsExactly("sparse0", "hang1", "rich2").inOrder()
    }

    @Test
    fun noEpisodesResponses_stillMergeEnrichmentFields() = runTest {
        val (winner, _) = HedgedMetaResolver.resolve(
            targets = listOf("a", "b"),
            hedgeDelayMs = 1_500L,
            enrichTimeoutMs = 2_000L,
            maxEnrichFallbacks = 3,
            isRich = { it.rich && it.hasEps },
            hasEpisodes = { it.hasEps },
            mergeEnrich = { p, s -> p.copy(rich = p.rich || s.rich, extra = listOf(p.extra, s.source).filter { it.isNotEmpty() }.joinToString(",")) },
            mergeEpisodes = { p, s -> p.copy(hasEps = s.hasEps, rich = p.rich || s.rich, extra = s.source) },
            fetch = { id ->
                delay(100L)
                FakeMeta(source = id, rich = id == "b", hasEps = false) to null
            },
        )
        assertThat(winner?.source).isEqualTo("a")
        assertThat(winner?.rich).isTrue()
        assertThat(winner?.hasEps).isFalse()
        assertThat(winner?.extra).isEqualTo("b")
    }
}
