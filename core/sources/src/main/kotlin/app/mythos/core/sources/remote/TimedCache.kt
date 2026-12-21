package app.mythos.core.sources.remote

import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe TTL cache that prunes expired entries before evicting only the soonest-to-expire entry
 * (avoiding `cache.clear()` cliffs that cause sudden cold-cache request spikes).
 */
class TimedCache<K : Any, V : Any>(
    private val maxEntries: Int,
    private val clockNs: () -> Long = System::nanoTime,
) {
    private data class Entry<V>(val value: V, val expiresAtNs: Long)

    private val map = ConcurrentHashMap<K, Entry<V>>()

    val size: Int get() = map.size

    fun get(key: K): V? {
        val hit = map[key] ?: return null
        return if (hit.expiresAtNs > clockNs()) {
            hit.value
        } else {
            map.remove(key, hit)
            null
        }
    }

    fun put(key: K, value: V, ttlNs: Long) {
        if (ttlNs <= 0L) return
        val now = clockNs()
        if (map.size >= maxEntries && !map.containsKey(key)) {
            map.entries.removeIf { it.value.expiresAtNs <= now }
            while (map.size >= maxEntries) {
                val oldestKey = map.entries.minByOrNull { it.value.expiresAtNs }?.key ?: break
                map.remove(oldestKey)
            }
        }
        map[key] = Entry(value, now + ttlNs)
    }

    fun remove(key: K) {
        map.remove(key)
    }

    fun clear() {
        map.clear()
    }
}
