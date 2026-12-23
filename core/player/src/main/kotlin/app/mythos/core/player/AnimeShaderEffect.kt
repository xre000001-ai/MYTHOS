package app.mythos.core.player

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Real-time GPU GLSL video shader effect for anime playback on Media3 / ExoPlayer.
 *
 * Implements two visible, Anime4K-inspired passes inside one fast fragment shader pass:
 * 1. `upscaleEnabled`: 9-tap Restore + Contrast Adaptive Sharpening (CAS) with soft anti-ringing
 *    bounds, gentle MPEG block smoothing on flat cel tones, and HDR-safe mid-tone clarity lift.
 * 2. `lineSharpenEnabled`: 3x3 Sobel dark-line thinning & ink contour enhancer that crisply
 *    darkens soft 720p/1080p ink outlines while lifting bright adjacent edges.
 *
 * Uses `highp float` where supported so `uTexelSize` (e.g. `1/1920 = 0.00052`) never collapses
 * to zero under mobile Adreno/Mali FP16 `mediump` rounding.
 *
 * MUST be attached via `ExoPlayer.setVideoEffects(...)` BEFORE `player.prepare()`.
 * HDR-safe: skips upper [0, 1] clamping and SDR vibrance scaling when [useHdr] is true.
 */
@OptIn(UnstableApi::class)
class AnimeShaderEffect(
    val upscaleEnabled: Boolean,
    val lineSharpenEnabled: Boolean,
) : GlEffect {

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean =
        !upscaleEnabled && !lineSharpenEnabled

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        AnimeGlShaderProgram(
            useHdr = useHdr,
            upscaleEnabled = upscaleEnabled,
            lineSharpenEnabled = lineSharpenEnabled,
        )

    private class AnimeGlShaderProgram(
        private val useHdr: Boolean,
        private val upscaleEnabled: Boolean,
        private val lineSharpenEnabled: Boolean,
    ) : BaseGlShaderProgram(useHdr, /* inputTexturePoolCapacity = */ 1) {

        private var glProgram: GlProgram? = null
        private var inputWidth: Int = 0
        private var inputHeight: Int = 0

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            this.inputWidth = inputWidth.coerceAtLeast(1)
            this.inputHeight = inputHeight.coerceAtLeast(1)
            if (glProgram == null) {
                try {
                    val program = GlProgram(VERTEX_SHADER, buildFragmentShader(useHdr))
                    program.setBufferAttribute(
                        "aFramePosition",
                        GlUtil.getNormalizedCoordinateBounds(),
                        GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
                    )
                    glProgram = program
                } catch (e: Exception) {
                    throw VideoFrameProcessingException("Failed to compile Anime shader program", e)
                }
            }
            return Size(this.inputWidth, this.inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            val program = glProgram
                ?: throw VideoFrameProcessingException("Anime shader program not configured")
            try {
                program.use()
                program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                // Scale sampling step gently above 1080p so 4K anime still gains crisp perceived edge contrast.
                val stepScale = if (inputHeight <= 1080) 1.0f else (inputHeight / 1080f).coerceIn(1.0f, 1.5f)
                program.setFloatsUniform(
                    "uTexelSize",
                    floatArrayOf(stepScale / inputWidth.toFloat(), stepScale / inputHeight.toFloat()),
                )
                program.setIntUniform("uUpscaleEnabled", if (upscaleEnabled) 1 else 0)
                program.setIntUniform("uLineSharpenEnabled", if (lineSharpenEnabled) 1 else 0)
                program.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GlUtil.checkGlError()
            } catch (e: Exception) {
                throw VideoFrameProcessingException("Anime shader draw failed", e)
            }
        }

        override fun release() {
            super.release()
            try {
                glProgram?.delete()
            } catch (_: Exception) {
            } finally {
                glProgram = null
            }
        }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
            }
        """

        internal fun buildFragmentShader(useHdr: Boolean): String {
            val clampOut = if (useHdr) {
                "max(color, vec3(0.0))"
            } else {
                "clamp(color, vec3(0.0), vec3(1.0))"
            }
            val antiRingMargin = if (useHdr) {
                "max(vec3(0.06), c * 0.12)"
            } else {
                "vec3(0.06)"
            }
            val sdrVibranceBlock = if (useHdr) {
                ""
            } else {
                """
                        // Gentle cel-color vibrance & local micro-contrast lift on SDR mid-tones.
                        float midMask = smoothstep(0.05, 0.28, lc);
                        float avg = (color.r + color.g + color.b) * 0.3333333;
                        color = mix(color, avg + (color - avg) * 1.12, midMask);
                """
            }
            val edgeLiftExpr = if (useHdr) "0.03 * edgeLift" else "0.06 * edgeLift"
            return """
                #ifdef GL_FRAGMENT_PRECISION_HIGH
                precision highp float;
                #else
                precision mediump float;
                #endif
                uniform sampler2D uTexSampler;
                uniform vec2 uTexelSize;
                uniform int uUpscaleEnabled;
                uniform int uLineSharpenEnabled;
                varying vec2 vTexSamplingCoord;

                float luma(vec3 c) {
                    return dot(c, vec3(0.2126, 0.7152, 0.0722));
                }

                vec3 sampleClamped(vec2 coord) {
                    return texture2D(uTexSampler, clamp(coord, vec2(0.0), vec2(1.0))).rgb;
                }

                void main() {
                    vec2 uv = vTexSamplingCoord;
                    vec2 dx = vec2(uTexelSize.x, 0.0);
                    vec2 dy = vec2(0.0, uTexelSize.y);

                    vec3 c  = sampleClamped(uv);
                    vec3 n  = sampleClamped(uv - dy);
                    vec3 s  = sampleClamped(uv + dy);
                    vec3 e  = sampleClamped(uv + dx);
                    vec3 w  = sampleClamped(uv - dx);
                    vec3 nw = sampleClamped(uv - dx - dy);
                    vec3 ne = sampleClamped(uv + dx - dy);
                    vec3 sw = sampleClamped(uv - dx + dy);
                    vec3 se = sampleClamped(uv + dx + dy);

                    vec3 color = c;

                    if (uUpscaleEnabled == 1) {
                        // 9-tap Gaussian-weighted blur for Anime4K-style deblur + flat-region denoise.
                        vec3 blur = (c * 4.0 + (n + s + e + w) * 2.0 + (nw + ne + sw + se)) / 16.0;
                        float lc = luma(c);
                        float edge = abs(luma(n) - luma(s)) + abs(luma(e) - luma(w));

                        // Lightly denoise very flat cel regions, strongly reconstruct soft edges.
                        float edgeMask = smoothstep(0.015, 0.14, edge);
                        vec3 base = mix(mix(c, blur, 0.35), c, edgeMask);
                        float strength = mix(0.60, 1.85, edgeMask);
                        vec3 sharp = base + (base - blur) * strength;

                        // Wide anti-ringing envelope preserves visible crispness without hard halos.
                        vec3 margin = $antiRingMargin;
                        vec3 mn = min(min(min(n, s), min(e, w)), c) - margin;
                        vec3 mx = max(max(max(n, s), max(e, w)), c) + margin;
                        color = clamp(sharp, mn, mx);
$sdrVibranceBlock
                    }

                    if (uLineSharpenEnabled == 1) {
                        // True Anime4K-inspired Darken + Thin via 3x3 Sobel contour detection.
                        float lnw = luma(nw); float ln = luma(n); float lne = luma(ne);
                        float lw  = luma(w);  float lc = luma(color); float le = luma(e);
                        float lsw = luma(sw); float ls = luma(s); float lse = luma(se);

                        float gx = -lnw - 2.0 * lw - lsw + lne + 2.0 * le + lse;
                        float gy = -lnw - 2.0 * ln - lne + lsw + 2.0 * ls + lse;
                        float grad = sqrt(gx * gx + gy * gy);
                        float maxN = max(max(max(ln, ls), max(le, lw)), max(max(lnw, lne), max(lsw, lse)));
                        float darkDip = clamp(maxN - lc, 0.0, 1.0);

                        float lineWeight = smoothstep(0.04, 0.28, grad) * smoothstep(0.015, 0.16, darkDip);
                        color *= (1.0 - 0.52 * lineWeight);

                        // Subtle bright-side contour edge lift next to dark ink lines.
                        float edgeLift = smoothstep(0.08, 0.34, grad) * (1.0 - smoothstep(0.015, 0.12, darkDip));
                        color += vec3($edgeLiftExpr);
                    }

                    gl_FragColor = vec4($clampOut, 1.0);
                }
            """.trimIndent()
        }
    }
}
