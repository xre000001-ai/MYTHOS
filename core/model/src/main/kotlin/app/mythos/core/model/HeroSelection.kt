package app.mythos.core.model

import kotlin.math.ceil

/**
 * Builds the hero billboard out of the rails the Home screen already holds.
 *
 * The billboard used to be *one global list sorted by artwork quality and cut at the limit*, which
 * had two effects the settings screen never promised:
 *
 *  - choosing two catalogs did not mix them — the catalog whose titles carried the richer artwork
 *    filled every slot and the other one never appeared;
 *  - **Automatic** did not read "all catalogs" either. Sorting the whole pool by score pushed the
 *    earliest rail's titles to the front, so the billboard was effectively that one catalog.
 *
 * Here every catalog that feeds the hero gets its own share of the billboard and the slots are
 * handed out one catalog at a time, so two chosen catalogs alternate and Automatic really does
 * sample all of them. Within one catalog the addon's own order (Trending #1 first) is kept, with
 * real widescreen backdrops ahead of portrait artwork.
 */
object HeroSelection {

    /**
     * The titles the billboard should rotate through, at most
     * [CatalogOrganizer.heroItemLimit] of them.
     *
     * @param rails every rail currently on Home, in the order the reader sees them.
     * @param config the catalog settings — [CatalogOrganizationConfig.heroSourceKeys] says which
     *   catalogs feed the hero; empty means Automatic.
     */
    fun pick(rails: List<CatalogRail>, config: CatalogOrganizationConfig): List<MediaItem> {
        val chosen = CatalogOrganizer.heroSources(config)
        // An empty choice is Automatic: every catalog on the screen is a candidate. A choice that
        // cannot be satisfied (its addon is off, or the first refresh has not reached that rail
        // yet) falls back to the whole pool rather than blanking the billboard.
        val sources = if (chosen.isEmpty()) {
            rails
        } else {
            rails.filter { it.sourceKey in chosen }.ifEmpty { rails }
        }

        val buckets = sources
            .map { bucketOf(it.items) }
            .filter { it.isNotEmpty() }
        if (buckets.isEmpty()) return emptyList()

        val limit = CatalogOrganizer.heroItemLimit(config)
        val picked = ArrayList<MediaItem>(limit)
        val seenIds = HashSet<String>()
        val seenArt = HashSet<String>()

        fun takeNext(bucket: MutableList<MediaItem>): Boolean {
            while (bucket.isNotEmpty()) {
                val item = bucket.removeAt(0)
                if (!seenIds.add(item.id)) continue
                val art = ArtworkPolicy.canonicalAssetKey(item.backdropUrl)
                    ?: ArtworkPolicy.canonicalAssetKey(item.posterUrl)
                    ?: item.backdropUrl
                    ?: item.posterUrl
                if (art != null && !seenArt.add(art)) continue
                picked += item
                return true
            }
            return false
        }

        // Pass 1 — the fair share. Every catalog in the pool gets an equal slice, handed out in rail
        // order one title at a time: with two chosen catalogs the billboard alternates A, B, A, B.
        val quota = if (limit <= buckets.size) 1 else ceil(limit.toDouble() / buckets.size).toInt()
        val used = IntArray(buckets.size)
        var progressed = true
        while (picked.size < limit && progressed) {
            progressed = false
            buckets.forEachIndexed { index, bucket ->
                if (picked.size < limit && used[index] < quota && takeNext(bucket)) {
                    used[index]++
                    progressed = true
                }
            }
        }

        // Pass 2 — a catalog with fewer titles than its share leaves slots open; fill them
        // round-robin across whatever is left rather than letting the first catalog take them all.
        progressed = true
        while (picked.size < limit && progressed) {
            progressed = false
            buckets.forEach { bucket ->
                if (picked.size < limit && takeNext(bucket)) progressed = true
            }
        }

        return picked
    }

    /** One catalog's titles, deduplicated, widescreen backdrops first, addon order preserved. */
    private fun bucketOf(items: List<MediaItem>): MutableList<MediaItem> {
        val unique = items.distinctBy { it.id }
        val (wide, rest) = unique.partition { ArtworkPolicy.hasRealBackdrop(it.backdropUrl, it.posterUrl) }
        return (wide + rest).toMutableList()
    }
}
