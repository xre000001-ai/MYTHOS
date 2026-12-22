package app.mythos.core.sources

import app.mythos.core.model.CatalogOrganizationConfig
import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.model.CatalogRef
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CatalogOrganizerTest {

    private val c1 = CatalogRef("a::movie::top", "a", "Addon A", "top", "movie", "Top Movies")
    private val c2 = CatalogRef("a::series::pop", "a", "Addon A", "pop", "series", "Popular Series")
    private val c3 = CatalogRef("b::movie::new", "b", "Addon B", "new", "movie", "New Releases")

    @Test
    fun sortAndFilter_ordersKnownKeysAppendsNewAndHidesExcluded() {
        val cfg = CatalogOrganizationConfig(
            orderedKeys = listOf(c3.key, c1.key),
            hiddenKeys = setOf(c2.key),
        )
        val visible = CatalogOrganizer.sortAndFilter(listOf(c1, c2, c3), cfg)
        assertThat(visible.map { it.key }).containsExactly(c3.key, c1.key).inOrder()

        val allWithHidden = CatalogOrganizer.sortAndFilter(listOf(c1, c2, c3), cfg, includeHidden = true)
        assertThat(allWithHidden.map { it.key }).containsExactly(c3.key, c1.key, c2.key).inOrder()
    }

    @Test
    fun moveUpAndMoveDown_respectBoundsAndPersistOrder() {
        val allKeys = listOf(c1.key, c2.key, c3.key)
        val base = CatalogOrganizationConfig()
        assertThat(CatalogOrganizer.moveUp(allKeys, c1.key, base)).isEqualTo(base)
        assertThat(CatalogOrganizer.moveDown(allKeys, c3.key, base)).isEqualTo(base)

        val moved = CatalogOrganizer.moveUp(allKeys, c3.key, base)
        assertThat(moved.orderedKeys).containsExactly(c1.key, c3.key, c2.key).inOrder()

        val movedAgain = CatalogOrganizer.moveDown(allKeys, c1.key, moved)
        assertThat(movedAgain.orderedKeys).containsExactly(c3.key, c1.key, c2.key).inOrder()
    }

    @Test
    fun renameAndToggleVisible_workAndResetCleanly() {
        var cfg = CatalogOrganizationConfig()
        cfg = CatalogOrganizer.rename(c1.key, "  My Favorites  ", cfg)
        assertThat(CatalogOrganizer.resolveTitle(c1, cfg)).isEqualTo("My Favorites")

        cfg = CatalogOrganizer.rename(c1.key, "   ", cfg)
        assertThat(CatalogOrganizer.resolveTitle(c1, cfg)).isEqualTo("Top Movies")

        cfg = CatalogOrganizer.toggleVisible(c2.key, cfg)
        assertThat(cfg.hiddenKeys).containsExactly(c2.key)
        cfg = CatalogOrganizer.toggleVisible(c2.key, cfg)
        assertThat(cfg.hiddenKeys).isEmpty()

        val dirty = CatalogOrganizationConfig(
            orderedKeys = listOf(c3.key, c1.key),
            hiddenKeys = setOf(c2.key),
            customNames = mapOf(c1.key to "Custom"),
            railStyles = mapOf(c1.key to app.mythos.core.model.RailStyle.TOP_RANKED),
            showTopTenRail = false,
            heroBackdropsOnly = true,
            maxItemsPerRail = 15,
        )
        val reset = CatalogOrganizer.resetOrganization(dirty)
        assertThat(reset.orderedKeys).isEmpty()
        assertThat(reset.hiddenKeys).isEmpty()
        assertThat(reset.customNames).isEmpty()
        assertThat(reset.railStyles).isEmpty()
        assertThat(reset.showTopTenRail).isFalse()
        assertThat(reset.heroBackdropsOnly).isTrue()
        assertThat(reset.maxItemsPerRail).isEqualTo(15)
    }

    @Test
    fun railStyle_setsResolvesAndClearsDefault() {
        var cfg = CatalogOrganizationConfig()
        assertThat(CatalogOrganizer.resolveStyle(c1.key, cfg)).isEqualTo(app.mythos.core.model.RailStyle.POSTER)
        cfg = CatalogOrganizer.setRailStyle(c1.key, app.mythos.core.model.RailStyle.TOP_RANKED, cfg)
        assertThat(CatalogOrganizer.resolveStyle(c1.key, cfg)).isEqualTo(app.mythos.core.model.RailStyle.TOP_RANKED)
        cfg = CatalogOrganizer.setRailStyle(c1.key, app.mythos.core.model.RailStyle.WIDE_SHOWCASE, cfg)
        assertThat(CatalogOrganizer.resolveStyle(c1.key, cfg)).isEqualTo(app.mythos.core.model.RailStyle.WIDE_SHOWCASE)
        cfg = CatalogOrganizer.setRailStyle(c1.key, app.mythos.core.model.RailStyle.POSTER, cfg)
        assertThat(cfg.railStyles).doesNotContainKey(c1.key)
    }

    @Test
    fun encodeDecode_roundTripsAndHandlesCorruptJson() {
        val original = CatalogOrganizationConfig(
            orderedKeys = listOf(c2.key, c1.key, c2.key),
            hiddenKeys = setOf(c3.key),
            customNames = mapOf(c1.key to "Cinema"),
            railStyles = mapOf(c2.key to app.mythos.core.model.RailStyle.TOP_RANKED),
            showTopTenRail = false,
            heroBackdropsOnly = true,
            maxItemsPerRail = 15,
        )
        val encoded = CatalogOrganizer.encode(original)
        val decoded = CatalogOrganizer.decode(encoded)
        assertThat(decoded.orderedKeys).containsExactly(c2.key, c1.key).inOrder()
        assertThat(decoded.hiddenKeys).containsExactly(c3.key)
        assertThat(decoded.customNames[c1.key]).isEqualTo("Cinema")
        assertThat(decoded.railStyles[c2.key]).isEqualTo(app.mythos.core.model.RailStyle.TOP_RANKED)
        assertThat(decoded.showTopTenRail).isFalse()
        assertThat(decoded.heroBackdropsOnly).isTrue()
        assertThat(decoded.maxItemsPerRail).isEqualTo(15)

        assertThat(CatalogOrganizer.decode("{corrupt json")).isEqualTo(CatalogOrganizationConfig())
        assertThat(CatalogOrganizer.decode("")).isEqualTo(CatalogOrganizationConfig())
    }

    @Test
    fun isHttpUrl_rejectsMalformedPrefixes() {
        assertThat(CatalogOrganizer.isHttpUrl("https://example.com/a")).isTrue()
        assertThat(CatalogOrganizer.isHttpUrl("HTTP://example.com/b")).isTrue()
        assertThat(CatalogOrganizer.isHttpUrl("httpfoo")).isFalse()
        assertThat(CatalogOrganizer.isHttpUrl("ftp://example.com/c")).isFalse()
        assertThat(CatalogOrganizer.isHttpUrl("   ")).isFalse()
        assertThat(CatalogOrganizer.isHttpUrl(null)).isFalse()
    }

    @Test
    fun moveToTopBottom_andBulkVisibility_preserveInactiveAddonKeys() {
        val disabledKey = "disabled::movie::old"
        val base = CatalogOrganizationConfig(orderedKeys = listOf(c2.key, disabledKey, c1.key))
        val activeKeys = listOf(c1.key, c2.key, c3.key)

        val toTop = CatalogOrganizer.moveToTop(activeKeys, c3.key, base)
        assertThat(toTop.orderedKeys).containsExactly(c3.key, c2.key, c1.key, disabledKey).inOrder()

        val toBottom = CatalogOrganizer.moveToBottom(activeKeys, c3.key, toTop)
        assertThat(toBottom.orderedKeys).containsExactly(c2.key, c1.key, c3.key, disabledKey).inOrder()

        val hidden = CatalogOrganizer.hideAll(listOf(c1.key, c2.key), base)
        assertThat(hidden.hiddenKeys).containsExactly(c1.key, c2.key)

        val shown = CatalogOrganizer.showAll(listOf(c1.key), hidden)
        assertThat(shown.hiddenKeys).containsExactly(c2.key)
    }

    @Test
    fun recentSearches_dedupesCapsAndRoundTrips() {
        var list = emptyList<String>()
        list = CatalogOrganizer.addRecentSearch(list, "  Dune   Part  Two ")
        list = CatalogOrganizer.addRecentSearch(list, "a") // ignored (< 2 chars)
        list = CatalogOrganizer.addRecentSearch(list, "Oppenheimer")
        list = CatalogOrganizer.addRecentSearch(list, "dune part two") // moves to front deduped
        assertThat(list).containsExactly("dune part two", "Oppenheimer").inOrder()

        list = CatalogOrganizer.removeRecentSearch(list, "oppenheimer")
        assertThat(list).containsExactly("dune part two")

        val roundTrip = CatalogOrganizer.decodeRecentSearches(
            CatalogOrganizer.encodeRecentSearches((1..20).map { "Query $it" }),
        )
        assertThat(roundTrip).hasSize(12)
        assertThat(roundTrip.first()).isEqualTo("Query 1")
        assertThat(CatalogOrganizer.decodeRecentSearches("{bad")).isEmpty()
    }
}
