package app.mythos.core.sources

import app.mythos.core.model.CollectionFolder
import app.mythos.core.model.CollectionFolderSource
import app.mythos.core.model.CollectionOrganizer
import app.mythos.core.model.CollectionSourceKind
import app.mythos.core.model.CustomCatalogKind
import app.mythos.core.model.PosterShape
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CollectionOrganizerTest {

    private val addonSrc = CollectionFolderSource(
        kind = CollectionSourceKind.ADDON_CATALOG,
        addonId = "cinemeta",
        type = "movie",
        catalogId = "top",
        label = "Top Movies",
    )

    private val tmdbListSrc = CollectionFolderSource(
        kind = CollectionSourceKind.TMDB_LIST,
        tmdbId = "8269967",
        label = "Sci-Fi Picks",
    )

    @Test
    fun collectionCrud_addPinMoveAndRemove() {
        var list = CollectionOrganizer.addCollection(emptyList(), "  Studio Vault  ", pinToTop = false, id = "c1")
        list = CollectionOrganizer.addCollection(list, "Anime Vault", pinToTop = true, id = "c2")
        list = CollectionOrganizer.addCollection(list, "   ", id = "blank") // ignored
        assertThat(list).hasSize(2)
        assertThat(list[0].title).isEqualTo("Studio Vault")
        assertThat(list[1].pinToTop).isTrue()

        list = CollectionOrganizer.togglePinToTop(list, "c1")
        assertThat(list[0].pinToTop).isTrue()

        list = CollectionOrganizer.moveCollection(list, "c2", -1)
        assertThat(list.map { it.id }).containsExactly("c2", "c1").inOrder()

        // Out-of-bounds move is a safe no-op
        assertThat(CollectionOrganizer.moveCollection(list, "c2", -1).map { it.id }).containsExactly("c2", "c1").inOrder()

        list = CollectionOrganizer.removeCollection(list, "c1")
        assertThat(list.map { it.id }).containsExactly("c2")
    }

    @Test
    fun folderCrud_validatesSourcesCoversAndReorders() {
        var cols = CollectionOrganizer.addCollection(emptyList(), "My Vault", id = "c1")
        val badFolder = CollectionFolder(id = "bad", title = "Empty", sources = emptyList())
        cols = CollectionOrganizer.addFolder(cols, "c1", badFolder)
        assertThat(cols.first().folders).isEmpty()

        val f1 = CollectionFolder(
            id = "f1",
            title = "  Action  ",
            coverImageUrl = "javascript:alert(1)", // stripped by validator
            coverEmoji = "🔥",
            tileShape = PosterShape.LANDSCAPE,
            sources = listOf(addonSrc, addonSrc), // deduped
        )
        val f2 = CollectionFolder(
            id = "f2",
            title = "Sci-Fi",
            coverImageUrl = "https://image.tmdb.org/t/p/w780/example.jpg",
            tileShape = PosterShape.POSTER,
            hideTitle = true,
            sources = listOf(tmdbListSrc),
        )
        cols = CollectionOrganizer.addFolder(cols, "c1", f1)
        cols = CollectionOrganizer.addFolder(cols, "c1", f2)
        assertThat(cols.first().folders).hasSize(2)
        assertThat(cols.first().folders[0].title).isEqualTo("Action")
        assertThat(cols.first().folders[0].coverImageUrl).isNull()
        assertThat(cols.first().folders[0].sources).hasSize(1)
        assertThat(cols.first().folders[1].coverImageUrl).isEqualTo("https://image.tmdb.org/t/p/w780/example.jpg")
        assertThat(cols.first().folders[1].hideTitle).isTrue()

        cols = CollectionOrganizer.moveFolder(cols, "c1", "f2", -1)
        assertThat(cols.first().folders.map { it.id }).containsExactly("f2", "f1").inOrder()

        val found = CollectionOrganizer.findFolder(cols, "c1", "f1")
        assertThat(found?.second?.coverEmoji).isEqualTo("🔥")
        assertThat(CollectionOrganizer.findFolder(cols, "c1", "missing")).isNull()

        cols = CollectionOrganizer.removeFolder(cols, "c1", "f2")
        assertThat(cols.first().folders.map { it.id }).containsExactly("f1")
    }

    @Test
    fun sourceValidation_andTmdbConversion() {
        assertThat(CollectionOrganizer.isValidSource(addonSrc)).isTrue()
        assertThat(CollectionOrganizer.isValidSource(tmdbListSrc)).isTrue()
        assertThat(
            CollectionOrganizer.isValidSource(
                CollectionFolderSource(kind = CollectionSourceKind.TMDB_COLLECTION, tmdbId = "abc"),
            ),
        ).isFalse()
        assertThat(
            CollectionOrganizer.isValidSource(
                CollectionFolderSource(kind = CollectionSourceKind.ADDON_CATALOG, addonId = "x"),
            ),
        ).isFalse()
        assertThat(CollectionOrganizer.isValidCoverUrl("https://cdn.example.com/a.jpg")).isTrue()
        assertThat(CollectionOrganizer.isValidCoverUrl("http://cdn.example.com/a.jpg")).isTrue()
        assertThat(CollectionOrganizer.isValidCoverUrl("file:///etc/passwd")).isFalse()

        val spec = CollectionOrganizer.toCustomCatalogSpec(tmdbListSrc, "Fallback")
        assertThat(spec).isNotNull()
        assertThat(spec!!.kind).isEqualTo(CustomCatalogKind.LIST)
        assertThat(spec.tmdbId).isEqualTo("8269967")
        assertThat(spec.name).isEqualTo("Sci-Fi Picks")
        assertThat(CollectionOrganizer.toCustomCatalogSpec(addonSrc, "Fallback")).isNull()
    }

    @Test
    fun encodeDecode_roundTripsAndHandlesCorruptJson() {
        val cols = listOf(
            app.mythos.core.model.HomeCollection(
                id = "c1",
                title = "Cinema Vault",
                pinToTop = true,
                folders = listOf(
                    CollectionFolder(
                        id = "f1",
                        title = "Top Picks",
                        tileShape = PosterShape.SQUARE,
                        coverEmoji = "🎬",
                        sources = listOf(addonSrc, tmdbListSrc),
                    ),
                ),
            ),
        )
        val decoded = CollectionOrganizer.decode(CollectionOrganizer.encode(cols))
        assertThat(decoded).isEqualTo(cols)
        assertThat(CollectionOrganizer.decode("{corrupt")).isEmpty()
        assertThat(CollectionOrganizer.decode("")).isEmpty()

        // Duplicate collection/folder/source IDs from corrupted storage must be deduplicated for Compose Lazy keys
        val dupFolder = cols.first().folders.first().copy(sources = listOf(addonSrc, addonSrc, tmdbListSrc))
        val dupJson = CollectionOrganizer.encode(
            listOf(
                cols.first().copy(folders = listOf(dupFolder, cols.first().folders.first())),
                cols.first(),
            ),
        )
        val deduped = CollectionOrganizer.decode(dupJson)
        assertThat(deduped).hasSize(1)
        assertThat(deduped.first().folders).hasSize(1)
        assertThat(deduped.first().folders.first().sources).containsExactly(addonSrc, tmdbListSrc).inOrder()
    }
}
