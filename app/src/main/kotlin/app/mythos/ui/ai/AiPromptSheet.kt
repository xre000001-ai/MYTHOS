package app.mythos.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One ready-made question: what the chip says, and what is actually sent. */
data class AiPrompt(val label: String, val text: String)

/**
 * The sheet that comes up when the orb is tapped: a few things a person might want to ask, before
 * the keyboard ever appears.
 *
 * Frosted, not solid: smoked glass — a dark, almost opaque base under a thin white wash, with a
 * hairline rim, so it reads as glass on top of whatever is behind it instead of as a plain panel.
 * The scrim is barely there (0.22): the point of a glass sheet is that you can still see what you
 * were looking at, but the sheet's own text has to win over it, which is why the base is no longer
 * white-on-transparent.
 *
 * A chip sends its text straight into the conversation; the panel opens behind this sheet, so there
 * is nothing else to press.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiPromptSheet(
    title: String,
    prompts: List<AiPrompt>,
    onPick: (AiPrompt) -> Unit,
    onDismiss: () -> Unit,
    accent: Color = Color(0xFF4FA8FF),
    /** What the box says before anything is typed. */
    placeholder: String = "Ask something else…",
    /**
     * Prepended to anything the person types themselves, so a question written by hand still knows
     * which film it is about. The ready-made chips already carry the title in their own sentence.
     */
    customPrefix: String? = null,
) {
    var draft by remember { mutableStateOf("") }
    fun sendCustom() {
        val typed = draft.trim()
        if (typed.isEmpty()) return
        draft = ""
        val full = if (customPrefix.isNullOrBlank()) typed else "$customPrefix $typed"
        onPick(AiPrompt(label = typed, text = full))
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        containerColor = Color.Transparent,
        // Barely there: the sheet is glass, so the app behind it must stay readable.
        scrimColor = Color.Black.copy(alpha = 0.22f),
        dragHandle = {},
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                // Smoked glass: a dark base under a thin white wash. Pure white-on-transparent let
                // whatever was behind the sheet read straight through it — on a title page that is
                // the overview, the tabs and the cast row, all legible under the chips. This keeps
                // the glass look and guarantees the sheet is readable over any artwork.
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF14161D).copy(alpha = 0.975f),
                            Color(0xFF0E1016).copy(alpha = 0.99f),
                        ),
                    ),
                )
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.10f),
                            Color.White.copy(alpha = 0.03f),
                        ),
                    ),
                )
                .border(0.8.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                .padding(horizontal = 20.dp)
                // ModalBottomSheet already pads the surface with the navigation-bar inset; adding
                // it again here floated the last chip 24-48dp above the bottom edge. The keyboard is
                // different: nothing else lifts the sheet, so the box would type under it.
                .padding(top = 12.dp)
                // The keyboard lifts the sheet, which on a short screen leaves less room than five
                // chips plus the box need: without this the box — the one thing the sheet was
                // extended for — would be the part that got cut off.
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.30f)),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = title,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                color = Color.White,
            )
            Spacer(Modifier.height(12.dp))

            prompts.forEach { prompt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.07f))
                        .border(0.7.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                        .clickable { onPick(prompt) }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // A small glass bead in the accent, so the rows are not just text on glass.
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(16.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.85f)),
                    )
                    Text(
                        text = prompt.label,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.94f),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            // The chips are a shortcut, not the limit: anything the five do not cover is written
            // here, and it goes to the same place.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.09f))
                    .border(0.7.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                    .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (draft.isEmpty()) {
                        Text(
                            text = placeholder,
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.45f),
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 13.sp, color = Color.White),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions.Default.copy(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendCustom() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (draft.isBlank()) Color.White.copy(alpha = 0.10f) else accent)
                        .clickable(enabled = draft.isNotBlank()) { sendCustom() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Ask",
                        tint = if (draft.isBlank()) Color.White.copy(alpha = 0.5f) else Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/** A title page's own questions: the film the person is already looking at. */
fun titlePrompts(title: String, year: Int): List<AiPrompt> {
    val named = if (year > 0) "$title ($year)" else title
    return listOf(
        AiPrompt(
            "Spoiler-free summary",
            "Give me a spoiler-free summary of $named: what it is about, without giving away the plot.",
        ),
        AiPrompt(
            "Cast and director",
            "Who stars in $named, who directs it, and what are their main roles?",
        ),
        AiPrompt(
            "Is it worth watching?",
            "Is $named worth watching? Be honest and specific about what works and what does not.",
        ),
        AiPrompt(
            "More like this",
            "Recommend five films or series like $named, and say in one line why each fits.",
        ),
        AiPrompt(
            "Ending explained",
            "Explain the ending of $named in detail. Spoilers are fine.",
        ),
    )
}
