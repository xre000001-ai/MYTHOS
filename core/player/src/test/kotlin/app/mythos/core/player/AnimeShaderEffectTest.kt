package app.mythos.core.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeShaderEffectTest {

    @Test
    fun isNoOpOnlyWhenBothPassesDisabled() {
        assertTrue(AnimeShaderEffect(upscaleEnabled = false, lineSharpenEnabled = false).isNoOp(1920, 1080))
        assertFalse(AnimeShaderEffect(upscaleEnabled = true, lineSharpenEnabled = false).isNoOp(1920, 1080))
        assertFalse(AnimeShaderEffect(upscaleEnabled = false, lineSharpenEnabled = true).isNoOp(1920, 1080))
        assertFalse(AnimeShaderEffect(upscaleEnabled = true, lineSharpenEnabled = true).isNoOp(1920, 1080))
    }

    @Test
    fun fragmentShaderUsesHdrSafeOutputAndBalancedBraces() {
        val sdr = AnimeShaderEffect.buildFragmentShader(useHdr = false)
        val hdr = AnimeShaderEffect.buildFragmentShader(useHdr = true)

        assertTrue(sdr.contains("clamp(color, vec3(0.0), vec3(1.0))"))
        assertTrue(hdr.contains("max(color, vec3(0.0))"))
        assertFalse(hdr.contains("clamp(color, vec3(0.0), vec3(1.0))"))

        for (src in listOf(sdr, hdr)) {
            assertTrue(src.contains("GL_FRAGMENT_PRECISION_HIGH"))
            assertTrue(src.contains("precision highp float"))
            assertTrue(src.contains("sampleClamped"))
            assertTrue(src.contains("uTexSampler"))
            assertTrue(src.contains("uTexelSize"))
            assertTrue(src.contains("uUpscaleEnabled"))
            assertTrue(src.contains("uLineSharpenEnabled"))
            assertTrue(src.count { it == '{' } == src.count { it == '}' })
            assertTrue(src.count { it == '(' } == src.count { it == ')' })
        }
        assertTrue(hdr.contains("max(vec3(0.06), c * 0.12)"))
        assertFalse(hdr.contains("1.12"))
    }
}
