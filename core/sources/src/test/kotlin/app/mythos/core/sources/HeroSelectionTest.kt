package app.mythos.core.sources

import app.mythos.core.model.CatalogOrganizationConfig
import app.mythos.core.model.CatalogRail
import app.mythos.core.model.HeroSelection
import app.mythos.core.model.MediaItem
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HeroSelectionTest {

    private fun item(id: String, backdrop: String? = "https://img.test/background/$id.jpg", poster: String? = "https://img.test/poster/$id.jpg") =
        MediaItem(id = id, title = id, backdropUrl = backdrop, posterUrl = poster)

    private fun rail(key: String, vararg items: MediaItem) = CatalogRail(
        id = "rail_$key",
        title = key,
        items = items.toList(),
        sourceKey = key,
    )

    private val auto = CatalogOrganizationConfig()

    @Test
    fun automatic_samplesEveryCatalogNotJustTheFirstRail() {
        val rails = listOf(
            rail("a::movie::top", item("a1"), item("a2"), item("a3")),
            rail("b::movie::top", item("b1"), item("b2"), item("b3")),
            rail("c::series::top", item("c1"), item("c2"), item("c3")),
        )
        val picked = HeroSelection.pick(rails, auto.copy(heroItemLimit = 6))

        assertThat(picked).hasSize(6)
        assertThat(picked.count { it.id.startsWith("a") }).isEqualTo(2)
        assertThat(picked.count { it.id.startsWith("b") }).isEqualTo(2)
        assertThat(picked.count { it.id.startsWith("c") }).isEqualTo(2)
    }

    @Test
    fun twoChosenCatalogsAlternateInsteadOfOneFillingTheBillboard() {
        val rails = listOf(
            rail("a::movie::top", item("a1"), item("a2"), item("a3"), item("a4")),
            rail("b::movie::new", item("b1"), item("b2"), item("b3"), item("b4")),
        )
        val cfg = auto.copy(heroSourceKeys = setOf("a::movie::top", "b::movie::new"), heroItemLimit = 6)
        val picked = HeroSelection.pick(rails, cfg)

        assertThat(picked.map { it.id }).containsExactly("a1", "b1", "a2", "b2", "a3", "b3").inOrder()
    }

    @Test
    fun aChosenCatalogWithoutWidescreenArtStillReachesTheHero() {
        val rails = listOf(
            rail("a::movie::top", item("a1"), item("a2"), item("a3")),
            // nothing but portrait artwork — it used to be filtered out entirely
            rail("b::movie::new", item("b1", backdrop = null), item("b2", backdrop = null), item("b3", backdrop = null)),
        )
        val cfg = auto.copy(heroSourceKeys = setOf("a::movie::top", "b::movie::new"), heroItemLimit = 6)
        val picked = HeroSelection.pick(rails, cfg)

        assertThat(picked.map { it.id }).isEqualTo(listOf("a1", "b1", "a2", "b2", "a3", "b3"))
    }

    @Test
    fun catalogsOutsideTheChoiceAreIgnored() {
        val rails = listOf(
            rail("a::movie::top", item("a1"), item("a2")),
            rail("b::movie::new", item("b1"), item("b2")),
        )
        val picked = HeroSelection.pick(
            rails,
            auto.copy(heroSourceKeys = setOf("b::movie::new"), heroItemLimit = 6),
        )
        assertThat(picked.map { it.id }).containsExactly("b1", "b2")
    }

    @Test
    fun aChoiceThatMatchesNothingFallsBackToTheWholePool() {
        val rails = listOf(
            rail("a::movie::top", item("a1"), item("a2")),
            rail("b::movie::new", item("b1"), item("b2")),
        )
        val picked = HeroSelection.pick(
            rails,
            auto.copy(heroSourceKeys = setOf("gone::movie::x"), heroItemLimit = 4),
        )
        assertThat(picked.map { it.id }).containsExactly("a1", "b1", "a2", "b2").inOrder()
    }

    @Test
    fun theSameTitleInTwoCatalogsIsShownOnceAndKeepsItsSlotOpen() {
        val rails = listOf(
            rail("a::movie::top", item("shared"), item("a2"), item("a3")),
            rail("b::movie::new", item("shared"), item("b2"), item("b3")),
        )
        val picked = HeroSelection.pick(rails, auto.copy(heroItemLimit = 6))

        assertThat(picked.map { it.id }.count { it == "shared" }).isEqualTo(1)
        assertThat(picked).hasSize(5)
    }

    @Test
    fun widescreenBackdropsLeadInsideOneCatalogAndAddonOrderIsKept() {
        val rails = listOf(
            rail(
                "a::movie::top",
                item("p1", backdrop = null),
                item("w1"),
                item("p2", backdrop = null),
                item("w2"),
            ),
        )
        val picked = HeroSelection.pick(rails, auto.copy(heroItemLimit = 4))
        assertThat(picked.map { it.id }).isEqualTo(listOf("w1", "w2", "p1", "p2"))
    }

    @Test
    fun aShortCatalogLeavesItsSpareSlotsToTheOthers() {
        val rails = listOf(
            rail("a::movie::top", item("a1")),
            rail("b::movie::new", item("b1"), item("b2"), item("b3"), item("b4"), item("b5")),
        )
        val cfg = auto.copy(heroSourceKeys = setOf("a::movie::top", "b::movie::new"), heroItemLimit = 6)
        val picked = HeroSelection.pick(rails, cfg)

        assertThat(picked.map { it.id }).isEqualTo(listOf("a1", "b1", "b2", "b3", "b4", "b5"))
    }

    @Test
    fun theConfiguredLimitIsHonouredAndClamped() {
        val rails = (1..3).map { n ->
            rail("c$n::movie::top", *((1..10).map { i -> item("c$n-$i") }.toTypedArray()))
        }
        assertThat(HeroSelection.pick(rails, auto.copy(heroItemLimit = 3))).hasSize(3)
        assertThat(HeroSelection.pick(rails, auto.copy(heroItemLimit = 99)))
            .hasSize(app.mythos.core.model.CatalogOrganizer.MAX_HERO_ITEMS)
    }

    @Test
    fun anEmptyPoolStaysEmpty() {
        assertThat(HeroSelection.pick(emptyList(), auto)).isEmpty()
        assertThat(HeroSelection.pick(listOf(rail("a::movie::top")), auto)).isEmpty()
    }
}
