package app.mythos.core.sources

import app.mythos.core.model.DeviceCapabilities
import app.mythos.core.model.HdrFormat
import app.mythos.core.model.NetworkType
import app.mythos.core.model.SourceReleaseType
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.StreamFilter
import app.mythos.core.model.StreamSortMode
import app.mythos.core.model.VideoCodec
import app.mythos.core.model.VideoResolution
import app.mythos.core.sources.ranking.SmartStreamRanker
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SmartStreamRankerTest {

    private val ranker = SmartStreamRanker()

    private val sampleStreams = listOf(
        StreamCandidate(
            id = "remux4k",
            url = "https://example.invalid/remux.mkv",
            title = "Solstice 2160p Remux DV",
            providerId = "srv-a",
            providerName = "Home NAS",
            resolution = VideoResolution.UHD_4K,
            hdr = HdrFormat.DOLBY_VISION,
            codec = VideoCodec.HEVC,
            releaseType = SourceReleaseType.REMUX,
            fileSizeBytes = 32L * 1024 * 1024 * 1024,
            audioLanguages = listOf("en"),
        ),
        StreamCandidate(
            id = "fhd_web",
            url = "https://example.invalid/1080p.m3u8",
            title = "Solstice 1080p WEB-DL",
            providerId = "srv-b",
            providerName = "Jellyfin",
            resolution = VideoResolution.FHD_1080,
            hdr = HdrFormat.SDR,
            codec = VideoCodec.H264,
            releaseType = SourceReleaseType.WEB_DL,
            fileSizeBytes = 2L * 1024 * 1024 * 1024,
            audioLanguages = listOf("en", "bn"),
        ),
        StreamCandidate(
            id = "cam_copy",
            url = "https://example.invalid/cam.mp4",
            title = "Solstice CAM",
            providerId = "srv-c",
            providerName = "Other",
            resolution = VideoResolution.SD_480,
            releaseType = SourceReleaseType.CAM,
        ),
    )

    @Test
    fun hidesLowQualityByDefault() {
        val ranked = ranker.filterAndRank(sampleStreams, DeviceCapabilities())
        assertThat(ranked.map { it.candidate.id }).doesNotContain("cam_copy")
    }

    @Test
    fun preservesProviderOrderByDefault() {
        val ranked = ranker.filterAndRank(sampleStreams, DeviceCapabilities())
        assertThat(ranked.map { it.candidate.id }).containsExactly("remux4k", "fhd_web").inOrder()
    }

    @Test
    fun prefersCompactStreamOnCellularDataSaver() {
        val mobileCaps = DeviceCapabilities(
            totalRamMb = 4096,
            networkType = NetworkType.CELLULAR,
            saveDataOnCellular = true,
            supportedHdrFormats = emptySet(),
        )
        val ranked = ranker.filterAndRank(
            candidates = sampleStreams,
            capabilities = mobileCaps,
            sortMode = StreamSortMode.BEST_MATCH,
        )
        assertThat(ranked.first().candidate.id).isEqualTo("fhd_web")
    }

    @Test
    fun pinnedProviderAlwaysSortsFirst() {
        val ranked = ranker.filterAndRank(
            candidates = sampleStreams,
            capabilities = DeviceCapabilities(),
            filter = StreamFilter(pinnedProviderIds = setOf("srv-b")),
            sortMode = StreamSortMode.HIGHEST_QUALITY,
        )
        assertThat(ranked.first().candidate.id).isEqualTo("fhd_web")
        assertThat(ranked.first().isPinned).isTrue()
    }

    @Test
    fun searchQueryMatchesMultipleTokens() {
        val ranked = ranker.filterAndRank(
            candidates = sampleStreams,
            capabilities = DeviceCapabilities(),
            filter = StreamFilter(query = "1080 bn"),
        )
        assertThat(ranked).hasSize(1)
        assertThat(ranked.single().candidate.id).isEqualTo("fhd_web")
    }
}
