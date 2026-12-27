package app.mythos.ui.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.ai.AiChatViewModel
import app.mythos.ai.AiUiState

/**
 * The answer to "it does nothing": every request the AI layer made, with host, HTTP status,
 * duration and the provider's own error text — plus a reachability check per provider host.
 */
@Composable
internal fun AiDiagnosticsCard(state: AiUiState, viewModel: AiChatViewModel) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val lines = remember(state.logVersion, open) { viewModel.diagnostics() }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                RoundedCornerShape(18.dp),
            )
            .padding(13.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Diagnostics", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Spacer(Modifier.width(7.dp))
            Text("${lines.size} entries", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            // This is a collapsible card, not a link: it showed an "open in new window" arrow that
            // pointed at nothing. A chevron that turns over says what the tap does.
            Icon(
                if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (open) "Collapse diagnostics" else "Expand diagnostics",
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AnimatedVisibility(visible = open) {
            Column {
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    SecondaryButton(
                        label = if (state.checkingNetwork) "Checking…" else "Network check",
                        modifier = Modifier.weight(1f),
                    ) {
                        viewModel.runNetworkCheck()
                    }
                    SecondaryButton(
                        label = if (copied) "Copied" else "Copy log",
                        modifier = Modifier.weight(1f),
                    ) {
                        val text = if (lines.isEmpty()) "(empty)" else lines.joinToString("\n")
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("MYTHOS AI diagnostics", text))
                        copied = true
                    }
                    SecondaryButton(label = "Clear", modifier = Modifier.weight(0.6f)) {
                        viewModel.clearDiagnostics()
                        copied = false
                    }
                }
                Spacer(Modifier.height(9.dp))
                Box(
                    Modifier
                        // fillMaxWidth first is harmless for height, but the pair is rewritten the
                        // same way everywhere so the next reader does not have to work out which
                        // axis each one touches.
                        .heightIn(max = 250.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(9.dp),
                    ) {
                        if (lines.isEmpty()) {
                            Text(
                                "Nothing logged yet. Send a message or tap Test on a provider and the " +
                                    "request will appear here.",
                                fontSize = 10.5.sp,
                                lineHeight = 15.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            lines.forEach { line ->
                                Text(
                                    line,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    lineHeight = 12.5.sp,
                                    color = ConcreteLogColour(line),
                                )
                            }
                        }
                    }
                }
                Text(
                    "Keys are never written to this log — only the host, status code and the provider's " +
                        "error text.",
                    fontSize = 9.5.sp,
                    lineHeight = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 7.dp),
                )
            }
        }
    }
}

/**
 * Log lines are coloured by what happened. These three hues were picked against the dark surface:
 * on white they are 1.5:1, so the same pair is used as everywhere else in the AI layer.
 */
@Composable
private fun ConcreteLogColour(line: String): Color {
    val dark = isSystemInDarkTheme()
    val bad = if (dark) Color(0xFFFF8A80) else Color(0xFFB3261E)
    val good = if (dark) Color(0xFF9BE3A3) else Color(0xFF146C2E)
    val warn = if (dark) Color(0xFFFFC46B) else Color(0xFF8A5300)
    return when {
        line.contains("✕") || line.contains("fail ") -> bad
        line.contains("✔") || line.contains("ok    ") -> good
        line.contains("← 4") || line.contains("← 5") -> warn
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
