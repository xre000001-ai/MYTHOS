package app.mythos.ui.ai

import app.mythos.ai.data.WebResearch
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * The research path is only as good as its parser.
 *
 * It used to depend on one HTML search engine that now answers browsers with an anti-bot page and
 * no results, so every answer that needed the web went out with no context. These tests pin the
 * replacement: RSS from a search engine and from a news feed, both of which hand back a title, a
 * real link and a usable line of text with nothing to scrape.
 */
class WebResearchRssTest {

    @Test
    fun searchEngineRssYieldsTitleLinkAndSnippet() {
        val xml = """
            <rss><channel>
              <item>
                <title>Demon Slayer: Kimetsu no Yaiba - Wikipedia</title>
                <link>https://en.wikipedia.org/wiki/Demon_Slayer</link>
                <description>Demon Slayer is a Japanese manga series written by Koyoharu Gotouge.</description>
              </item>
              <item>
                <title>Infinity Castle Part 2 release date - ScreenRant</title>
                <link>https://screenrant.com/infinity-castle-part-2</link>
                <description><![CDATA[The second film arrives in 2027, the studio said.]]></description>
              </item>
            </channel></rss>
        """.trimIndent()

        val hits = WebResearch.rssHits(xml)

        assertThat(hits).hasSize(2)
        assertThat(hits[0].title).isEqualTo("Demon Slayer: Kimetsu no Yaiba - Wikipedia")
        assertThat(hits[0].url).isEqualTo("https://en.wikipedia.org/wiki/Demon_Slayer")
        assertThat(hits[0].snippet).contains("Koyoharu Gotouge")
        assertThat(hits[1].snippet).isEqualTo("The second film arrives in 2027, the studio said.")
    }

    @Test
    fun newsFeedItemsAreKeptEvenWhenTheDescriptionIsJustALink() {
        // Google News ships the description as a redirect link, not a sentence. The headline is
        // still the fact, so the entry must survive parsing with its own title as its text.
        val xml = """
            <rss><channel>
              <item>
                <title>Demon Slayer Infinity Castle Part 2’s Wait Just Got Worse - ScreenRant</title>
                <link>https://news.google.com/rss/articles/CBMiabc</link>
                <description>&lt;a href="https://news.google.com/rss/articles/CBMiabc"&gt;x&lt;/a&gt;</description>
              </item>
            </channel></rss>
        """.trimIndent()

        val hits = WebResearch.rssHits(xml)

        assertThat(hits).hasSize(1)
        assertThat(hits[0].title).contains("Infinity Castle")
        assertThat(hits[0].url).startsWith("https://news.google.com/rss/articles/")
    }

    @Test
    fun aChallengePageWithNoItemsParsesToNothingInsteadOfCrashing() {
        val challenge = "<html><body><h1>Are you a robot?</h1><p>202 Accepted</p></body></html>"
        assertThat(WebResearch.rssHits(challenge)).isEmpty()
    }

    @Test
    fun duplicatesAreDroppedAndTheListIsCapped() {
        val items = (1..12).joinToString("") { n ->
            "<item><title>Headline $n</title><link>https://example.test/$n</link><description>Body $n</description></item>"
        }
        val withDupe = items + "<item><title>Headline 1</title><link>https://example.test/1</link><description>Body 1</description></item>"
        val hits = WebResearch.rssHits("<rss><channel>$withDupe</channel></rss>")
        assertThat(hits).hasSize(8)
        assertThat(hits.map { it.title }.toSet()).hasSize(8)
    }

    @Test
    fun shortGreetingsAreNotWorthASearchAndRealQuestionsAre() {
        assertThat(WebResearch.worth("hi")).isFalse()
        assertThat(WebResearch.worth("hello there")).isFalse()
        assertThat(WebResearch.worth("/help")).isFalse()
        assertThat(WebResearch.worth("latest demon slayer news")).isTrue()
        assertThat(WebResearch.worth("who won the match today")).isTrue()
    }
}
