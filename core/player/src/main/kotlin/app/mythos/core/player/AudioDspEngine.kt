package app.mythos.core.player

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import app.mythos.core.model.NightModeLevel

/**
 * Hardware-friendly Audio DSP controller for ExoPlayer audio sessions:
 * - Volume Boost past 100% up to 200% using Android LoudnessEnhancer
 * - Night Mode dialogue lift (+6 / +10 / +15 dB) using DynamicsProcessing on API 28+
 */
class AudioDspEngine {
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var currentSessionId: Int = -1

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == currentSessionId) return
        release()
        currentSessionId = audioSessionId
        runCatching {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply { enabled = false }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val cfg = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    false, 0,
                    true, 3,
                    false, 0,
                    true,
                ).build()
                dynamicsProcessing = DynamicsProcessing(0, audioSessionId, cfg).apply { enabled = false }
            }
        }
    }

    /**
     * @param boostPercent 100 = unity gain, 200 = +10 dB software loudness boost
     */
    fun applyVolumeBoost(boostPercent: Int) {
        val clamped = boostPercent.coerceIn(100, 200)
        val enhancer = loudnessEnhancer ?: return
        if (clamped <= 100) {
            enhancer.enabled = false
            return
        }
        val gainMillibels = ((clamped - 100) * 10).coerceAtMost(1000)
        runCatching {
            enhancer.setTargetGain(gainMillibels)
            enhancer.enabled = true
        }
    }

    fun applyNightMode(level: NightModeLevel) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val dp = dynamicsProcessing ?: return
        if (level == NightModeLevel.OFF) {
            dp.enabled = false
            return
        }
        runCatching {
            val liftDb = level.boostDb.toFloat()
            val limiter = DynamicsProcessing.Limiter(true, true, 0, 5f, 60f, 4f, -1.5f, 0f)
            dp.setLimiterAllChannelsTo(limiter)
            // Emphasize vocal clarity band (250 Hz – 4 kHz) while gently taming sub/peaks
            dp.setPreEqBandAllChannelsTo(0, DynamicsProcessing.EqBand(true, 180f, -2f))
            dp.setPreEqBandAllChannelsTo(1, DynamicsProcessing.EqBand(true, 1600f, liftDb * 0.55f))
            dp.setPreEqBandAllChannelsTo(2, DynamicsProcessing.EqBand(true, 6000f, liftDb * 0.25f))
            dp.setInputGainAllChannelsTo(liftDb * 0.4f)
            dp.enabled = true
        }
    }

    fun release() {
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { dynamicsProcessing?.release() }
        }
        dynamicsProcessing = null
        currentSessionId = -1
    }
}
