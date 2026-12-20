package app.mythos.core.sources

import app.mythos.core.sources.livetv.M3uParser
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class M3uParserTest {

    @Test
    fun parsesHeadersAttributesAndVlcOpts() {
        val sample = """
            #EXTM3U url-tvg="https://epg.example.invalid/guide.xml.gz"
            #EXTINF:-1 tvg-id="sci.1" tvg-name="Mythos Science" tvg-logo="https://img.example.invalid/sci.png" group-title="Documentary",Mythos Science HD
            #EXTVLCOPT:http-user-agent=MythosPlayer/1.0
            https://streams.example.invalid/science/master.m3u8
            #EXTINF:-1 tvg-id="news.1" group-title="World",Global Horizon 24
            https://streams.example.invalid/news/live.m3u8
        """.trimIndent()

        val parsed = M3uParser.parse(sample, sourceId = "demo")
        assertThat(parsed.epgUrls).containsExactly("https://epg.example.invalid/guide.xml.gz")
        assertThat(parsed.channels).hasSize(2)
        assertThat(parsed.channels.first().groupTitle).isEqualTo("Documentary")
        assertThat(parsed.channels.first().userAgent).isEqualTo("MythosPlayer/1.0")
        assertThat(parsed.channels.last().name).isEqualTo("Global Horizon 24")
        assertThat(parsed.channels.last().number).isEqualTo(2)
    }

    @Test
    fun stripsUtf8BomOnExtM3uHeader() {
        val sample = "\uFEFF#EXTM3U url-tvg=\"https://epg.example.invalid/bom.xml\"\n#EXTINF:-1 tvg-id=\"a.1\",Alpha\nhttps://streams.example.invalid/a.m3u8"
        val parsed = M3uParser.parse(sample, sourceId = "bom")
        assertThat(parsed.epgUrls).containsExactly("https://epg.example.invalid/bom.xml")
        assertThat(parsed.channels).hasSize(1)
    }
}
