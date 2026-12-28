package app.mythos.core.player

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import app.mythos.core.model.NightModeLevel

/**
 * Audio DSP controller for ExoPlayer audio sessions:
 * - Volume Boost past 100% up to 200% using Android LoudnessEnhancer (up to +10 dB)
 * - Night Mode dialogue lift (+6 / +10 / +15 dB) using DynamicsProcessing (API 28+)
 *   with pre-EQ (3 bands) and peak limiter properly enabled.
 */
class AudioDspEngine {
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var currentSessionId: Int = -1
    private var desiredBoostPercent: Int = 100
    private var desiredNightMode: NightModeLevel = NightModeLevel.OFF

    /** Built once, lazily, so night-mode changes stop allocating a new limiter. */
    private val peakLimiter: DynamicsProcessing.Limiter by lazy {
        DynamicsProcessing.Limiter(true, true, 0, 5f, 60f, 5f, -1.5f, 0f)
    }

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        if (audioSessionId == currentSessionId && (loudnessEnhancer != null || dynamicsProcessing != null)) {
            reapplyAll()
            return
        }
        releaseEffectsOnly()
        currentSessionId = audioSessionId
        runCatching {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply { enabled = false }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val cfg = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    true, 3,    // preEqInUse MUST be true to configure preEq bands
                    false, 0,   // mbc unused
                    false, 0,   // postEq unused
                    true,       // peak limiter prevents clipping during dialogue lift
                ).build()
                dynamicsProcessing = DynamicsProcessing(0, audioSessionId, cfg).apply { enabled = false }
            }
        }
        reapplyAll()
    }

    fun applyVolumeBoost(boostPercent: Int) {
        desiredBoostPercent = boostPercent.coerceIn(100, 200)
        val enhancer = loudnessEnhancer ?: return
        if (desiredBoostPercent <= 100) {
            runCatching {
                enhancer.setTargetGain(0)
                enhancer.enabled = false
            }
            return
        }
        val gainMillibels = ((desiredBoostPercent - 100) * 10).coerceAtMost(1000)
        runCatching {
            enhancer.setTargetGain(gainMillibels)
            enhancer.enabled = true
        }
    }

    fun applyNightMode(level: NightModeLevel) {
        desiredNightMode = level
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val dp = dynamicsProcessing ?: return
        if (level == NightModeLevel.OFF) {
            runCatching { dp.enabled = false }
            return
        }
        runCatching {
            val liftDb = level.boostDb.toFloat()
            dp.setLimiterAllChannelsTo(peakLimiter)
            dp.setPreEqBandAllChannelsTo(0, DynamicsProcessing.EqBand(true, 180f, -2f))
            dp.setPreEqBandAllChannelsTo(1, DynamicsProcessing.EqBand(true, 1600f, liftDb * 0.50f))
            dp.setPreEqBandAllChannelsTo(2, DynamicsProcessing.EqBand(true, 6000f, liftDb * 0.22f))
            dp.setInputGainAllChannelsTo(liftDb * 0.30f)
            dp.enabled = true
        }
    }

    private fun reapplyAll() {
        applyVolumeBoost(desiredBoostPercent)
        applyNightMode(desiredNightMode)
    }

    private fun releaseEffectsOnly() {
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { dynamicsProcessing?.release() }
        }
        dynamicsProcessing = null
    }

    fun release() {
        releaseEffectsOnly()
        currentSessionId = -1
    }
}
