package app.mythos.core.player

import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.video.VideoRendererEventListener
import app.mythos.core.model.DecoderMode
import app.mythos.core.model.DownmixChannels
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory

/**
 * Immutable snapshot of decoder, audio output, caching, and GPU shader settings
 * governing renderer / player construction.
 */
@OptIn(UnstableApi::class)
internal data class DecoderPipelineConfig(
    val tunneledPlayback: Boolean = false,
    val audioPassthrough: Boolean = false,
    val dv7ToHevcFallback: Boolean = true,
    val audioDownmixEnabled: Boolean = false,
    val audioDownmixChannels: DownmixChannels = DownmixChannels.STEREO,
    val audioDownmixMaintainVolume: Boolean = true,
    val vodDiskCacheEnabled: Boolean = false,
    val vodDiskCacheAutoSize: Boolean = true,
    val vodDiskCacheSizeMb: Int = 512,
    val animeUpscaleEnabled: Boolean = false,
    val animeLineSharpenEnabled: Boolean = false,
) {
    fun engineKey(): String = buildString {
        append(tunneledPlayback).append('|')
        append(audioPassthrough).append('|')
        append(dv7ToHevcFallback).append('|')
        append(audioDownmixEnabled).append('|')
        append(audioDownmixChannels).append('|')
        append(audioDownmixMaintainVolume).append('|')
        append(vodDiskCacheEnabled).append('|')
        append(vodDiskCacheAutoSize).append('|')
        append(vodDiskCacheSizeMb).append('|')
        append(animeUpscaleEnabled).append('|')
        append(animeLineSharpenEnabled)
    }
}

/**
 * Organized decoder & audio/video renderer pipeline for Media3 1.12.0-rc02 + NextLib 0.20.0.
 *
 * Responsibilities:
 * - Single shared AudioSink builder (passthrough AudioCapabilities, safe ChannelMixing downmix fallback)
 * - Dolby Vision Profile 7 -> HEVC base-layer fallback selector (appends HEVC decoders even when
 *   devices advertise a partial/buggy DV decoder; NextLib 0.20.0 also supports DV7 in HW+ and SW)
 * - Unified NextRenderersFactory (FFmpeg + DV7 + legacy MPEG/Xvid/WMV/DVD PCM + dav1d + libass 0.17.5)
 *   vs DefaultRenderersFactory construction with SDH text cue filtering and decoder fallback enabled
 * - GPU AnimeShader effect assembly (skipped cleanly on software FFmpeg video decode)
 */
@OptIn(UnstableApi::class)
internal object PlayerDecoderPipeline {

    private const val ALLOWED_VIDEO_JOINING_TIME_MS = 5_000L

    fun buildCodecSelector(dv7ToHevcFallbackEnabled: Boolean): MediaCodecSelector {
        if (!dv7ToHevcFallbackEnabled) return MediaCodecSelector.DEFAULT
        return MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val primary = MediaCodecUtil.getDecoderInfos(
                mimeType,
                requiresSecureDecoder,
                requiresTunnelingDecoder,
            )
            if (
                !mimeType.equals(MimeTypes.VIDEO_DOLBY_VISION, ignoreCase = true) ||
                requiresSecureDecoder ||
                requiresTunnelingDecoder
            ) {
                primary
            } else {
                // Append HEVC base-layer decoders even when primary DV list is non-empty:
                // devices with broken/partial DV Profile 7 decoders can then fall back cleanly
                // to HEVC HDR10 base-layer instead of crashing or stalling on a blank/purple frame.
                val hevcFallback = MediaCodecUtil.getDecoderInfos(
                    MimeTypes.VIDEO_H265,
                    false,
                    false,
                )
                StreamPlaybackPolicy.mergeDecoderCandidates(primary, hevcFallback) { info: MediaCodecInfo ->
                    info.name
                }
            }
        }
    }

    fun buildDownmixProcessor(config: DecoderPipelineConfig): ChannelMixingAudioProcessor? {
        if (!config.audioDownmixEnabled) return null
        return runCatching {
            val proc = ChannelMixingAudioProcessor()
            val outCh = if (config.audioDownmixChannels == DownmixChannels.SURROUND_5_1) 6 else 2
            val inTargets = if (outCh == 2) listOf(1, 4, 6, 8) else listOf(8)
            var configured = false
            for (inCh in inTargets) {
                val matrix = runCatching {
                    if (config.audioDownmixMaintainVolume) {
                        ChannelMixingMatrix.createForConstantPower(inCh, outCh)
                    } else {
                        ChannelMixingMatrix.createForConstantGain(inCh, outCh)
                    }
                }.getOrNull()
                if (matrix != null) {
                    proc.putChannelMixingMatrix(matrix)
                    configured = true
                }
            }
            if (configured) proc else null
        }.getOrNull()
    }

    fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParameters: Boolean,
        config: DecoderPipelineConfig,
    ): AudioSink {
        val buildWithOptions: (useCapabilities: Boolean, useDownmix: Boolean) -> AudioSink =
            { useCapabilities, useDownmix ->
                val builder = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParameters)
                if (useCapabilities) {
                    builder.setAudioCapabilities(AudioCapabilities.getCapabilities(context))
                }
                if (useDownmix) {
                    buildDownmixProcessor(config)?.let { proc ->
                        builder.setAudioProcessors(arrayOf(proc))
                    }
                }
                builder.build()
            }
        // Only advertise passthrough AudioCapabilities when downmix isn't actively rewriting PCM channels.
        val allowCapabilities = config.audioPassthrough && !config.audioDownmixEnabled
        return runCatching {
            buildWithOptions(allowCapabilities, config.audioDownmixEnabled)
        }.recoverCatching {
            // Safe fallback if OEM AudioCapabilities or ChannelMixing setup throws.
            buildWithOptions(false, false)
        }.getOrElse {
            DefaultAudioSink.Builder(context)
                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParameters)
                .build()
        }
    }

    fun buildRenderersFactory(
        context: Context,
        mode: DecoderMode,
        ffmpegAvailable: Boolean,
        config: DecoderPipelineConfig,
        sdhEnabledProvider: () -> Boolean,
        preferFfmpegRenderers: Boolean = false,
    ): DefaultRenderersFactory {
        val extMode = if (preferFfmpegRenderers && ffmpegAvailable) {
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        } else {
            StreamPlaybackPolicy.resolveExtensionRendererMode(mode.name, ffmpegAvailable)
        }
        val codecSelector = buildCodecSelector(config.dv7ToHevcFallback)
        val useNextLib = ffmpegAvailable && (preferFfmpegRenderers || mode != DecoderMode.HARDWARE)
        val factory: DefaultRenderersFactory = if (useNextLib) {
            object : NextRenderersFactory(context) {
                override fun createRenderers(
                    eventHandler: Handler,
                    videoRendererEventListener: VideoRendererEventListener,
                    audioRendererEventListener: AudioRendererEventListener,
                    textRendererOutput: TextOutput,
                    metadataRendererOutput: MetadataOutput,
                ): Array<Renderer> = super.createRenderers(
                    eventHandler,
                    videoRendererEventListener,
                    audioRendererEventListener,
                    SdhFilteringTextOutput(textRendererOutput, sdhEnabledProvider),
                    metadataRendererOutput,
                )

                override fun buildAudioSink(
                    ctx: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean,
                ): AudioSink = PlayerDecoderPipeline.buildAudioSink(
                    context = ctx,
                    enableFloatOutput = enableFloatOutput,
                    enableAudioOutputPlaybackParameters = enableAudioTrackPlaybackParams,
                    config = config,
                )
            }
        } else {
            object : DefaultRenderersFactory(context) {
                override fun createRenderers(
                    eventHandler: Handler,
                    videoRendererEventListener: VideoRendererEventListener,
                    audioRendererEventListener: AudioRendererEventListener,
                    textRendererOutput: TextOutput,
                    metadataRendererOutput: MetadataOutput,
                ): Array<Renderer> = super.createRenderers(
                    eventHandler,
                    videoRendererEventListener,
                    audioRendererEventListener,
                    SdhFilteringTextOutput(textRendererOutput, sdhEnabledProvider),
                    metadataRendererOutput,
                )

                override fun buildAudioSink(
                    ctx: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean,
                ): AudioSink = PlayerDecoderPipeline.buildAudioSink(
                    context = ctx,
                    enableFloatOutput = enableFloatOutput,
                    enableAudioOutputPlaybackParameters = enableAudioTrackPlaybackParams,
                    config = config,
                )
            }
        }
        return factory
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector(codecSelector)
            .setExtensionRendererMode(extMode)
            .setAllowedVideoJoiningTimeMs(ALLOWED_VIDEO_JOINING_TIME_MS)
    }

    fun buildVideoEffects(
        mode: DecoderMode,
        upscaleEnabled: Boolean,
        lineSharpenEnabled: Boolean,
    ): List<Effect> = if (mode != DecoderMode.SOFTWARE && (upscaleEnabled || lineSharpenEnabled)) {
        listOf(
            AnimeShaderEffect(
                upscaleEnabled = upscaleEnabled,
                lineSharpenEnabled = lineSharpenEnabled,
            ),
        )
    } else {
        emptyList()
    }
}
