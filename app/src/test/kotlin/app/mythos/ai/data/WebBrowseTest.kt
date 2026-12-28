package app.mythos.ai.data

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * What the app reads off a web page, and what it reads off a search.
 *
 * Both are the assistant's tools, and both fail quietly in ways nobody can see: a page reader that
 * keeps the navigation hands the model 80,000 characters of menu, and a search parser that keeps a
 * `javascript:` link offers a "source" that cannot be opened. Neither shows up as an error, so both
 * are pinned here with markup taken from the pages that actually caused the trouble.
 *
 * Nothing here touches the network: `extractArticle`, `extractLinks`, `parseGoogleCse`,
 * `parseWikipediaHits` and `rssHits` are the parsers on their own.
 */
class WebBrowseTest {

    private val page = """
        <!doctype html><html><head>
        <title> Dune: Part Three review — The Verge </title>
        <style>.x { color: red }</style>
        </head><body>
        <nav><a href="/">Home</a><a href="/movies">Movies and shows</a></nav>
        <script>var tpl = "<p>this is not prose, it is source code</p>";</script>
        <article>
        <h1>Dune: Part Three review</h1>
        <p>Villeneuve closes the trilogy with a sobering spectacle that cuts like a crysknife , and it
        works .</p>
        <p>Short.</p>
        <p>Chalamet returns as Paul Atreides in a film that spends its first hour on the desert and its
        last on the throne.[12]</p>
        <a href="/film/dune-part-three/cast">Full cast and crew of the film</a>
        <a href="javascript:void(0)">Share this article now</a>
        </article>
        <footer><p>Copyright 2026 Example Media, all rights reserved worldwide.</p></footer>
        </body></html>
    """.trimIndent()

    @Test
    fun articleTextIsTheProseAndNothingElse() {
        val text = WebResearch.extractArticle(page)
        assertThat(text).contains("Dune: Part Three review")
        assertThat(text).contains("cuts like a crysknife, and it works.")
        assertThat(text).contains("spends its first hour on the desert")
        // Chrome, source code and footnotes are not context.
        assertThat(text).doesNotContain("Copyright 2026")
        assertThat(text).doesNotContain("this is not prose")
        assertThat(text).doesNotContain("[12]")
        assertThat(text).doesNotContain("color: red")
        // The one-word paragraph is dropped: it is a caption, not a sentence.
        assertThat(text).doesNotContain("Short.")
    }

    @Test
    fun linksAreAbsoluteAndOpenable() {
        val links = WebResearch.extractLinks(page, "https://www.theverge.com/film/dune-review")
        val urls = links.map { it.url }
        assertThat(urls).contains("https://www.theverge.com/film/dune-part-three/cast")
        assertThat(urls).contains("https://www.theverge.com/movies")
        // A link with no words to read, and a link that goes nowhere, are not navigation.
        assertThat(urls.none { it.startsWith("javascript:") }).isTrue()
        assertThat(urls).doesNotContain("https://www.theverge.com/")
    }

    @Test
    fun thePageTitleIsDecodedAndTrimmed() {
        // Titles arrive padded and entity-escaped; both would show in a citation.
        val html = "<html><head><title>\n  Dune &amp; the desert  </title></head><body></body></html>"
        assertThat(WebResearch.extractArticle(html)).doesNotContain("Dune &amp;")
    }

    @Test
    fun entitiesAreDecodedIncludingTheNumericOnes() {
        // Half the web writes a curly quote as `&#8217;`; quoted raw, the answer looks broken.
        val emoji = """<article><p>The director&#8217;s cut runs three hours&#x2014;and it earns every
        minute of them, which is not what anyone expected after the second film.</p></article>"""
        val text = WebResearch.extractArticle(emoji)
        assertThat(text).contains("director\u2019s cut")
        assertThat(text).contains("\u2014")
        assertThat(text).doesNotContain("&#8217;")
        assertThat(text).doesNotContain("&#x2014;")
    }

    @Test
    fun aPageWithNoProseStillGivesTheLinks() {
        // A JS-built index: no paragraphs, plenty of links. The note in `browse` says so, and the
        // links are what the model browses with.
        val listy = """
            <html><body>
            <div><a href="/a">A24 films in cinemas this week</a></div>
            <div><a href="/b">Every Dune sequel ranked</a></div>
            <div><a href="/c">Where to stream Dune Part Three</a></div>
            </body></html>
        """.trimIndent()
        assertThat(WebResearch.extractLinks(listy, "https://example.com/index").size).isEqualTo(3)
    }

    @Test
    fun googleCustomSearchIsParsedIntoOpenableHits() {
        val json = """
            {"items":[
              {"title":"Dune: Part Three (2026) - IMDb","link":"https://www.imdb.com/title/tt31378509/","snippet":"Release date, cast and crew."},
              {"title":"no link at all","snippet":"nothing to open"},
              {"title":"Dune on Rotten Tomatoes","link":"https://www.rottentomatoes.com/m/dune_part_three","snippet":"  Scores   and reviews.  "}
            ]}
        """.trimIndent()
        val hits = WebResearch.parseGoogleCse(json)
        assertThat(hits).hasSize(2)
        assertThat(hits[0].url).isEqualTo("https://www.imdb.com/title/tt31378509/")
        // Whitespace in a snippet is collapsed: a model reading "  Scores   and" quotes the gaps.
        assertThat(hits[1].snippet).isEqualTo("Scores and reviews.")
    }

    @Test
    fun aBrokenCustomSearchResponseIsEmptyNotAnException() {
        assertThat(WebResearch.parseGoogleCse("not json at all")).isEmpty()
        assertThat(WebResearch.parseGoogleCse("""{"error":{"code":403}}""")).isEmpty()
    }

    @Test
    fun wikipediaSnippetsArriveAsHtmlAndLeaveAsText() {
        val json = """
            {"query":{"search":[
              {"title":"Dune: Part Three","snippet":"<span class=\"searchmatch\">Dune</span>: Part Three is a 2026 film."},
              {"snippet":"no title, no article"}
            ]}}
        """.trimIndent()
        val hits = WebResearch.parseWikipediaHits(json)
        assertThat(hits).hasSize(1)
        assertThat(hits[0].title).contains("Wikipedia")
        assertThat(hits[0].url).isEqualTo("https://en.wikipedia.org/wiki/Dune:_Part_Three")
        assertThat(hits[0].snippet).doesNotContain("<span")
        assertThat(hits[0].snippet).contains("is a 2026 film.")
    }

    @Test
    fun rssItemsKeepTheirDateAndLoseTheirMarkup() {
        val xml = """
            <?xml version="1.0"?><rss><channel>
            <item>
              <title>Dune 3 passes $100 million</title>
              <link>https://news.google.com/rss/articles/abc</link>
              <pubDate>Sun, 27 Dec 2026 13:30:39 GMT</pubDate>
              <description>&lt;a href="https://example.com"&gt;Box office&lt;/a&gt; report for the weekend.</description>
            </item>
            <item><title>Too short a link</title><link></link></item>
            </channel></rss>
        """.trimIndent()
        val hits = WebResearch.rssHits(xml)
        assertThat(hits).hasSize(1)
        assertThat(hits[0].date).isEqualTo("Sun, 27 Dec 2026 13:30:39 GMT")
        assertThat(hits[0].snippet).doesNotContain("<a href")
        assertThat(hits[0].snippet).contains("report for the weekend.")
    }
}
