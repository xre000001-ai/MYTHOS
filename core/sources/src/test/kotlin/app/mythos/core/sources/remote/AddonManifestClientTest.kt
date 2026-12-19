package app.mythos.core.sources.remote

import app.mythos.core.model.AddonManifest
import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Test

class AddonManifestClientTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun rejectsInsecureHttpManifestInDiagnostics() = runTest {
        val client = AddonManifestClient(
            httpClient = HttpClient(),
            manifestUrl = "http://insecure.example/manifest.json",
        )
        val steps = client.runDiagnostics()
        assertThat(steps).hasSize(1)
        assertThat(steps.first().step).isEqualTo("HTTPS & Sandbox Gate")
        assertThat(steps.first().passed).isFalse()
    }

    @Test
    fun decodesRealStremioV3CinemetaWatchHubPublicDomainAndOpenSubtitles() {
        val cinemetaManifest = """
            {
              "id": "com.linvo.cinemeta",
              "name": "Cinemeta",
              "version": "3.0.14",
              "description": "The official addon for movie and series catalogs",
              "resources": ["catalog", "meta", "addon_catalog"],
              "types": ["movie", "series"],
              "catalogs": [{ "type": "movie", "id": "top", "name": "Popular" }]
            }
        """.trimIndent()

        val watchHubStream = """
            {
              "streams": [{
                "name": "Amazon Video",
                "title": "Buy",
                "externalUrl": "https://watch.amazon.com/detail?gti=amzn1.dv.gti.1770a3e3-7faf-4241-9230-69dc7b27f734"
              }]
            }
        """.trimIndent()

        val publicDomainP2p = """
            {
              "streams": [{
                "infoHash": "11ea02584fa6351956f35671962ab46354d99060",
                "title": "1.51 GB",
                "fileIdx": 0,
                "name": "1080p"
              }]
            }
        """.trimIndent()

        val openSubs = """
            {
              "subtitles": [{
                "id": "3614689",
                "lang": "eng",
                "subtitleFileName": "Title_02.srt",
                "url": "https://subs5.strem.io/en/download/subencoding-stremio-utf8/src-api/file/1952251400"
              }]
            }
        """.trimIndent()

        val manifest = json.decodeFromString<AddonManifest>(cinemetaManifest)
        val wh = json.decodeFromString<AddonStreamResponse>(watchHubStream)
        val pd = json.decodeFromString<AddonStreamResponse>(publicDomainP2p)
        val subs = json.decodeFromString<AddonSubtitlesResponse>(openSubs)

        assertThat(manifest.id).isEqualTo("com.linvo.cinemeta")
        assertThat(wh.streams.first().externalUrl).startsWith("https://watch.amazon.com/")
        assertThat(pd.streams.first().infoHash).isEqualTo("11ea02584fa6351956f35671962ab46354d99060")
        assertThat(subs.subtitles.first().lang).isEqualTo("eng")
    }
}
