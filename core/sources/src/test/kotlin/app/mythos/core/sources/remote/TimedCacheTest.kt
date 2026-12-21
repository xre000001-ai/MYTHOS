package app.mythos.core.sources.remote

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TimedCacheTest {

    @Test
    fun prunesExpiredEntriesBeforeEvictingSoonestToExpire_neverWipesAll() {
        var now = 0L
        val cache = TimedCache<String, String>(maxEntries = 3) { now }

        cache.put("old", "v_old", ttlNs = 100L)
        cache.put("mid", "v_mid", ttlNs = 500L)
        cache.put("fresh", "v_fresh", ttlNs = 1_000L)
        assertThat(cache.size).isEqualTo(3)

        // Advance past "old" expiry; inserting "new" prunes "old" and keeps "mid" + "fresh".
        now = 200L
        cache.put("new", "v_new", ttlNs = 1_000L)
        assertThat(cache.get("old")).isNull()
        assertThat(cache.get("mid")).isEqualTo("v_mid")
        assertThat(cache.get("fresh")).isEqualTo("v_fresh")
        assertThat(cache.get("new")).isEqualTo("v_new")
        assertThat(cache.size).isEqualTo(3)

        // When none are expired, evict ONLY the soonest-to-expire entry ("mid"), NOT the whole cache.
        cache.put("extra", "v_extra", ttlNs = 1_000L)
        assertThat(cache.get("mid")).isNull()
        assertThat(cache.get("fresh")).isEqualTo("v_fresh")
        assertThat(cache.get("new")).isEqualTo("v_new")
        assertThat(cache.get("extra")).isEqualTo("v_extra")
        assertThat(cache.size).isEqualTo(3)
    }

    @Test
    fun supportsEmptyCollectionsAsNegativeCacheEntries_andClearResets() {
        var now = 1_000L
        val cache = TimedCache<String, List<String>>(maxEntries = 2) { now }

        cache.put("empty", emptyList(), ttlNs = 500L)
        assertThat(cache.get("empty")).isEmpty()

        now = 1_500L
        assertThat(cache.get("empty")).isNull()

        cache.put("a", listOf("1"), ttlNs = 1_000L)
        cache.clear()
        assertThat(cache.size).isEqualTo(0)
        assertThat(cache.get("a")).isNull()
    }
}
