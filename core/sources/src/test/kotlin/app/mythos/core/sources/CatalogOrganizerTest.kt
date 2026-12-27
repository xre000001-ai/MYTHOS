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
            showTopTenRail = false,
            heroBackdropsOnly = true,
            maxItemsPerRail = 15,
        )
        val reset = CatalogOrganizer.resetOrganization(dirty)
        assertThat(reset.orderedKeys).isEmpty()
        assertThat(reset.hiddenKeys).isEmpty()
        assertThat(reset.customNames).isEmpty()
        assertThat(reset.showTopTenRail).isFalse()
        assertThat(reset.heroBackdropsOnly).isTrue()
        assertThat(reset.maxItemsPerRail).isEqualTo(15)
    }

    @Test
    fun encodeDecode_roundTripsAndHandlesCorruptJson() {
        val original = CatalogOrganizationConfig(
            orderedKeys = listOf(c2.key, c1.key, c2.key),
            hiddenKeys = setOf(c3.key),
            customNames = mapOf(c1.key to "Cinema"),
            showTopTenRail = false,
            heroBackdropsOnly = true,
            maxItemsPerRail = 15,
        )
        val encoded = CatalogOrganizer.encode(original)
        val decoded = CatalogOrganizer.decode(encoded)
        assertThat(decoded.orderedKeys).containsExactly(c2.key, c1.key).inOrder()
        assertThat(decoded.hiddenKeys).containsExactly(c3.key)
        assertThat(decoded.customNames[c1.key]).isEqualTo("Cinema")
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
    @Test
    fun toggleTitle_hidesThenShowsTheSameRail() {
        val base = CatalogOrganizationConfig()
        assertThat(CatalogOrganizer.titleShown(c1.key, base)).isTrue()

        val hidden = CatalogOrganizer.toggleTitle(c1.key, base)
        assertThat(hidden.hiddenTitleKeys).containsExactly(c1.key)
        assertThat(CatalogOrganizer.titleShown(c1.key, hidden)).isFalse()
        // Other catalogs and the other settings are untouched.
        assertThat(CatalogOrganizer.titleShown(c2.key, hidden)).isTrue()
        assertThat(hidden.hiddenKeys).isEmpty()
        assertThat(hidden.orderedKeys).isEmpty()

        val shown = CatalogOrganizer.toggleTitle(c1.key, hidden)
        assertThat(shown.hiddenTitleKeys).isEmpty()
        assertThat(CatalogOrganizer.titleShown(c1.key, shown)).isTrue()
    }

    @Test
    fun titleShown_blankKeyAlwaysTrue() {
        // Rails that belong to no catalog (Continue Watching, Top 10) have no key to turn off.
        val cfg = CatalogOrganizationConfig(hiddenTitleKeys = setOf("", c1.key))
        assertThat(CatalogOrganizer.titleShown("", cfg)).isTrue()
        assertThat(CatalogOrganizer.titleShown("   ", cfg)).isTrue()
        assertThat(CatalogOrganizer.titleShown(c1.key, cfg)).isFalse()
    }

    @Test
    fun toggleHeroSource_addsSeveralAndRemovesTheTappedOne() {
        val base = CatalogOrganizationConfig()
        assertThat(CatalogOrganizer.heroSources(base)).isEmpty()

        val one = CatalogOrganizer.toggleHeroSource(c1.key, base)
        assertThat(CatalogOrganizer.heroSources(one)).containsExactly(c1.key)

        // A second catalog joins the pool instead of replacing the first.
        val two = CatalogOrganizer.toggleHeroSource(c3.key, one)
        assertThat(CatalogOrganizer.heroSources(two)).containsExactly(c1.key, c3.key)

        val back = CatalogOrganizer.toggleHeroSource(c1.key, two)
        assertThat(CatalogOrganizer.heroSources(back)).containsExactly(c3.key)

        assertThat(CatalogOrganizer.heroSources(CatalogOrganizer.clearHeroSources(back))).isEmpty()
    }

    @Test
    fun toggleHeroSource_blankKeyClearsEverything() {
        val chosen = CatalogOrganizationConfig(heroSourceKeys = setOf(c1.key, c3.key))
        assertThat(CatalogOrganizer.heroSources(CatalogOrganizer.toggleHeroSource("", chosen))).isEmpty()
        assertThat(CatalogOrganizer.heroSources(CatalogOrganizer.toggleHeroSource("  ", chosen))).isEmpty()
    }

    @Test
    fun heroLimits_clampIntoRangeAndSurviveDecode() {
        assertThat(CatalogOrganizer.heroItemLimit(CatalogOrganizationConfig(heroItemLimit = 0))).isEqualTo(1)
        assertThat(CatalogOrganizer.heroItemLimit(CatalogOrganizationConfig(heroItemLimit = 99)))
            .isEqualTo(CatalogOrganizer.MAX_HERO_ITEMS)
        assertThat(CatalogOrganizer.heroAdvanceSeconds(CatalogOrganizationConfig(heroAdvanceSeconds = 1))).isEqualTo(3)
        assertThat(CatalogOrganizer.heroAdvanceSeconds(CatalogOrganizationConfig(heroAdvanceSeconds = 60)))
            .isEqualTo(CatalogOrganizer.MAX_HERO_SECONDS)

        val roundTrip = CatalogOrganizer.decode(
            CatalogOrganizer.encode(CatalogOrganizationConfig(heroItemLimit = 9, heroAdvanceSeconds = 8)),
        )
        assertThat(roundTrip.heroItemLimit).isEqualTo(9)
        assertThat(roundTrip.heroAdvanceSeconds).isEqualTo(8)
        assertThat(CatalogOrganizer.decode(
            CatalogOrganizer.encode(CatalogOrganizationConfig(heroItemLimit = 99)),
        ).heroItemLimit).isEqualTo(CatalogOrganizer.MAX_HERO_ITEMS)
    }

    @Test
    fun bulkSwitches_turnEverythingOnAndOffWithoutTouchingOtherSettings() {
        val keys = listOf(c1.key, c2.key, c3.key)
        val base = CatalogOrganizationConfig(hiddenKeys = setOf(c2.key))

        val titlesOff = CatalogOrganizer.setAllTitles(keys, false, base)
        assertThat(titlesOff.hiddenTitleKeys).containsExactly(c1.key, c2.key, c3.key)
        assertThat(titlesOff.hiddenLabelKeys).isEmpty()
        assertThat(titlesOff.hiddenKeys).containsExactly(c2.key)

        val titlesOn = CatalogOrganizer.setAllTitles(keys, true, titlesOff)
        assertThat(titlesOn.hiddenTitleKeys).isEmpty()

        val namesOff = CatalogOrganizer.setAllLabels(keys, false, base)
        assertThat(namesOff.hiddenLabelKeys).containsExactly(c1.key, c2.key, c3.key)
        assertThat(namesOff.hiddenTitleKeys).isEmpty()

        val heroAll = CatalogOrganizer.setAllHeroSources(keys, true, base)
        assertThat(CatalogOrganizer.heroSources(heroAll)).containsExactly(c1.key, c2.key, c3.key)
        val heroNone = CatalogOrganizer.setAllHeroSources(keys, false, heroAll)
        assertThat(CatalogOrganizer.heroSources(heroNone)).isEmpty()
        // A blank key never enters the pool.
        assertThat(CatalogOrganizer.heroSources(CatalogOrganizer.setAllHeroSources(listOf("", "  "), true, base))).isEmpty()
    }

    @Test
    fun decode_carriesTheOldSingleHeroKeyForward() {
        val legacy = """{"heroSourceKey":"a::series::pop","hiddenKeys":["a::movie::top"]}"""
        val decoded = CatalogOrganizer.decode(legacy)
        assertThat(CatalogOrganizer.heroSources(decoded)).containsExactly("a::series::pop")
        // A config that already has the new set wins over the legacy single key.
        val both = CatalogOrganizer.decode(
            """{"heroSourceKey":"old::key","heroSourceKeys":["a::movie::top"]}""",
        )
        assertThat(CatalogOrganizer.heroSources(both)).containsExactly("a::movie::top")
    }

    @Test
    fun catalogHeading_isCatalogNamePlusTypeOnOneLine() {
        assertThat(CatalogOrganizer.catalogHeading("Trending", "series")).isEqualTo("Trending Series")
        assertThat(CatalogOrganizer.catalogHeading("Trending", "movie")).isEqualTo("Trending Movies")
        assertThat(CatalogOrganizer.catalogHeading("Popular", "anime")).isEqualTo("Popular Anime")
        // No name at all still yields a readable heading.
        assertThat(CatalogOrganizer.catalogHeading("", "series")).isEqualTo("Series")
        // A name that already says what it holds is not doubled up.
        assertThat(CatalogOrganizer.catalogHeading("Netflix Movies", "movie")).isEqualTo("Netflix Movies")
        assertThat(CatalogOrganizer.catalogHeading("Popular Series", "series")).isEqualTo("Popular Series")
        assertThat(CatalogOrganizer.catalogHeading("Trending Shows", "series")).isEqualTo("Trending Shows")
        assertThat(CatalogOrganizer.catalogHeading("Latest Anime", "anime")).isEqualTo("Latest Anime")
    }

    @Test
    fun resetOrganization_clearsTitlesAndHero() {
        val cfg = CatalogOrganizationConfig(
            orderedKeys = listOf(c3.key, c1.key),
            hiddenKeys = setOf(c2.key),
            customNames = mapOf(c1.key to "Mine"),
            hiddenTitleKeys = setOf(c1.key, c2.key),
            hiddenLabelKeys = setOf(c3.key),
            heroSourceKeys = setOf(c3.key),
        )
        val reset = CatalogOrganizer.resetOrganization(cfg)
        assertThat(reset.orderedKeys).isEmpty()
        assertThat(reset.hiddenKeys).isEmpty()
        assertThat(reset.customNames).isEmpty()
        assertThat(reset.hiddenTitleKeys).isEmpty()
        assertThat(reset.hiddenLabelKeys).isEmpty()
        assertThat(reset.heroSourceKeys).isEmpty()
        assertThat(reset.heroItemLimit).isEqualTo(CatalogOrganizer.DEFAULT_HERO_ITEMS)
        assertThat(reset.heroAdvanceSeconds).isEqualTo(CatalogOrganizer.DEFAULT_HERO_SECONDS)
    }

    @Test
    fun toggleLabel_hidesThenShowsTheNamesUnderPosters() {
        val base = CatalogOrganizationConfig()
        assertThat(CatalogOrganizer.labelShown(c1.key, base)).isTrue()

        val off = CatalogOrganizer.toggleLabel(c1.key, base)
        assertThat(off.hiddenLabelKeys).containsExactly(c1.key)
        assertThat(CatalogOrganizer.labelShown(c1.key, off)).isFalse()
        // Independent of the heading switch and of other catalogs.
        assertThat(CatalogOrganizer.titleShown(c1.key, off)).isTrue()
        assertThat(CatalogOrganizer.labelShown(c2.key, off)).isTrue()

        val on = CatalogOrganizer.toggleLabel(c1.key, off)
        assertThat(on.hiddenLabelKeys).isEmpty()
        assertThat(CatalogOrganizer.labelShown(c1.key, on)).isTrue()
    }

    @Test
    fun labelShown_blankKeyAlwaysTrue() {
        val cfg = CatalogOrganizationConfig(hiddenLabelKeys = setOf(c1.key))
        assertThat(CatalogOrganizer.labelShown("", cfg)).isTrue()
        assertThat(CatalogOrganizer.labelShown(c1.key, cfg)).isFalse()
    }
}
