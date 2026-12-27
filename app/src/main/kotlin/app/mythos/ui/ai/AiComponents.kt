package app.mythos.ui.ai

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.R
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.AiProviders

/** The panel's single accent, used for gradients, selection and the send button. */
internal val AiAzure = Color(0xFF4FA8FF)
internal val AiAzureDeep = Color(0xFF2F6BFF)
internal val AiAccentBrush: Brush = Brush.linearGradient(listOf(AiAzure, AiAzureDeep))
/**
 * Status colours. On the dark surface these two hues are 7:1 and 8.4:1; the same values on a white
 * surface are 2.2:1 and 1.8:1, i.e. unreadable. Same hue, darkened for light mode.
 */
internal val AiOk: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFF34C759) else Color(0xFF12813D)

internal val AiWarn: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFFFFB020) else Color(0xFF8A5300)

/**
 * Provider accents are bright brand hues (#4FA8FF is 2.5:1 on white). Used as body text they need
 * the same treatment: keep the hue, drop the brightness when the surface is light.
 */
internal fun Color.forText(dark: Boolean): Color =
    if (dark) this else Color(red * 0.62f, green * 0.62f, blue * 0.62f, alpha)

@Composable
internal fun SparkOrb(modifier: Modifier = Modifier, size: Int = 34) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(AiAccentBrush),
        contentAlignment = Alignment.Center,
    ) {
        // Specular highlight. Without it the mark was a flat disc with a white dot in the middle,
        // which reads as a record button rather than as the app's AI mark.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.38f), Color.Transparent),
                    ),
                ),
        )
        Box(
            Modifier
                .size((size / 3).dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.92f)),
        )
    }
}

@Composable
internal fun StatusDot(state: DotState, size: Int = 7) {
    val color = when (state) {
        DotState.OK -> AiOk
        DotState.WARN -> AiWarn
        DotState.IDLE -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    }
    Box(Modifier.size(size.dp).clip(CircleShape).background(color))
}

internal enum class DotState { OK, WARN, IDLE }

private val SELF_FRAMED_IDS = setOf(
    AiProviders.GROQ.id,
    AiProviders.ZAI.id,
    AiProviders.CEREBRAS.id,
)

@Composable
internal fun ProviderAvatar(spec: AiProviderSpec, size: Int = 34) {
    val accent = Color(spec.accent)
    val logo = providerLogoRes(spec.id)
    // Some marks are their own coloured tile with a white glyph inside (Groq, Z.ai, Cerebras).
    // Tinting one of those flattened every white path to a single colour: the Z.ai logo came out
    // as a solid green square with no glyph at all.
    val selfFramed = spec.id in SELF_FRAMED_IDS

    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size / 3).dp))
            .background(if (selfFramed) Color.Transparent else accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        if (logo != null) {
            Image(
                painter = painterResource(logo),
                contentDescription = spec.label,
                colorFilter = if (selfFramed) null else ColorFilter.tint(accent),
                modifier = Modifier.size((size * if (selfFramed) 1f else 0.62f).dp),
            )
        } else {
            Text(
                spec.shortLabel.take(1),
                fontSize = (size / 2.2f).sp,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }
    }
}

/**
 * The provider's own mark, drawn from a vector drawable rather than a letter. Vendors that changed
 * their mark only need their drawable replaced; unknown ids fall back to the initial.
 */
@DrawableRes
private fun providerLogoRes(providerId: String): Int? = when (providerId.uppercase()) {
    AiProviders.GROQ.id -> R.drawable.ic_provider_groq
    AiProviders.GEMINI.id -> R.drawable.ic_provider_gemini
    AiProviders.ZAI.id -> R.drawable.ic_provider_zai
    AiProviders.OPENAI.id -> R.drawable.ic_provider_openai
    AiProviders.ANTHROPIC.id -> R.drawable.ic_provider_anthropic
    AiProviders.OPENROUTER.id -> R.drawable.ic_provider_openrouter
    AiProviders.CEREBRAS.id -> R.drawable.ic_provider_cerebras
    AiProviders.CUSTOM.id -> R.drawable.ic_provider_custom
    AiProviders.MISTRAL.id -> R.drawable.ic_provider_mistral
    AiProviders.DEEPSEEK.id -> R.drawable.ic_provider_deepseek
    AiProviders.XAI.id -> R.drawable.ic_provider_xai
    else -> null
}

@Composable
internal fun PrimaryButton(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent)
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
internal fun SecondaryButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f))
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Card shell shared by the provider cards and the diagnostics block. */
@Composable
internal fun Modifier.aiCard(
    borderColor: Color? = null,
    borderWidth: androidx.compose.ui.unit.Dp = 1.dp,
): Modifier = this
    .fillMaxWidth()
    .clip(RoundedCornerShape(18.dp))
    // 0.32 of a #1A1A21 surface over a #000000 canvas is #08080B: a plane nobody can see, which
    // is why cards read as loose text on a black page. 0.55 draws an actual plane, and a 1dp edge
    // at 0.5 alpha draws an actual edge on a screen where 0.35 disappears.
    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
    .border(
        borderWidth,
        borderColor ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f),
        RoundedCornerShape(18.dp),
    )
    .padding(14.dp)

