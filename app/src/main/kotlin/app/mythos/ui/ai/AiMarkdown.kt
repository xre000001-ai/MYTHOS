package app.mythos.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

/**
 * Chat rendering for model output.
 *
 * Models answer in Markdown whether or not the app asked them to, so the panel has to render it —
 * otherwise the user reads `**bold**` and stray `***` in every reply. This renderer covers what a
 * chat model actually emits in practice: fenced code, headings, bullet and numbered lists,
 * blockquotes, rules, and inline bold / italic / strikethrough / code / links.
 *
 * Anything it does not understand is shown as plain text with markdown punctuation cleaned out, so a
 * run of asterisks can never reach the screen.
 */
@Composable
internal fun AiMarkdown(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val memo = remember { MarkdownMemo() }
    // Streaming used to re-parse the entire answer for every delta — a full line scan per token,
    // on the main thread, while the reader was trying to scroll. The parser already flushes
    // paragraphs, lists, quotes and tables at blank lines, so a document is exactly its
    // blank-line-separated chunks side by side. Parsing per chunk and remembering each chunk means
    // a push costs the new tail and nothing else.
    val blocks = memo.blocks(text)
    // A link inside a bubble has to look like a link: the old pass underlined the label and threw
    // the URL away, so a source the model cited could be read but never opened.
    val linkColor = if (isSystemInDarkTheme()) Color(0xFF7CC0FF) else Color(0xFF0B5FBF)
    // Inline spans are expensive and the block list is already memoised, but these were rebuilt on
    // every frame — during streaming that is a full parse of the whole answer per token. One
    // AnnotatedString per block, recomputed only when the text or the colours actually change.
    val bodies = blocks.map { block -> memo.span(block, color, linkColor) }
    Column(modifier) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is MdBlock.Code -> CodeBlock(language = block.language, code = block.code)
                is MdBlock.Heading -> {
                    if (index > 0) Spacer(Modifier.height(6.dp))
                    Text(
                        text = bodies[index] ?: AnnotatedString(block.text),
                        fontSize = (18 - block.level).toFloat().coerceAtLeast(13.5f).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = color,
                        lineHeight = 21.sp,
                    )
                    Spacer(Modifier.height(2.dp))
                }
                is MdBlock.Bullet -> MarkedLine(
                    marker = "•",
                    body = bodies[index] ?: AnnotatedString(block.text),
                    color = color,
                )
                is MdBlock.Numbered -> MarkedLine(
                    marker = "${block.index}.",
                    body = bodies[index] ?: AnnotatedString(block.text),
                    color = color,
                )
                is MdBlock.Quote -> Row(Modifier.padding(vertical = 2.dp)) {
                    Box(
                        Modifier
                            .width(2.dp)
                            .height(18.dp)
                            .background(color.copy(alpha = 0.35f), RoundedCornerShape(2.dp)),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        bodies[index] ?: AnnotatedString(block.text),
                        fontSize = 13.sp,
                        fontStyle = FontStyle.Italic,
                        color = color.copy(alpha = 0.85f),
                        lineHeight = 19.sp,
                    )
                }
                is MdBlock.Rule -> Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .height(1.dp)
                        .background(color.copy(alpha = 0.2f)),
                )
                is MdBlock.Table -> TableBlock(block, color, linkColor)

                // A picture the model put in its answer. The URL is the caption as well, so the
                // answer still makes sense when the host is unreachable or the file is gone.
                is MdBlock.Image -> ImageBlock(url = block.url, alt = block.alt, color = color, linkColor = linkColor)

                // A URL alone on its own line is not a paragraph, it is a destination.
                is MdBlock.LinkCard -> LinkCard(url = block.url, linkColor = linkColor, color = color)

                is MdBlock.Paragraph -> {
                    if (index > 0) Spacer(Modifier.height(5.dp))
                    Text(
                        text = bodies[index] ?: AnnotatedString(block.text),
                        fontSize = 13.5.sp,
                        lineHeight = 19.5.sp,
                        color = color,
                    )
                }
            }
        }
    }
}

/**
 * A pipe table drawn as a table.
 *
 * Compose has no table primitive, so this is rows of weighted cells: the weight follows the widest
 * cell in each column, which keeps "Model" narrow and a sentence wide. Four columns or more take
 * fixed-width cells and scroll sideways instead of wrapping every word down to two letters, because
 * a squeezed table is worse than a wide one.
 */
@Composable
private fun TableBlock(block: MdBlock.Table, color: Color, linkColor: Color) {
    val columns = block.header.size.coerceAtLeast(1)
    val allRows = remember(block) { listOf(block.header) + block.rows }
    val rendered = remember(block, color, linkColor) {
        allRows.map { row -> row.map { cell -> MarkdownParser.inline(cell, color, link = linkColor) } }
    }
    val weights = remember(block) {
        (0 until columns).map { col ->
            val widest = allRows.maxOfOrNull { row -> row.getOrElse(col) { "" }.length } ?: 4
            widest.coerceIn(4, 26).toFloat()
        }
    }
    val scrolls = columns >= 4
    val cellWidth = 104.dp
    val line = color.copy(alpha = 0.22f)
    val shape = RoundedCornerShape(10.dp)

    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(shape)
            .border(1.dp, line, shape),
    ) {
        Column(if (scrolls) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()) {
            rendered.forEachIndexed { rowIndex, row ->
                val header = rowIndex == 0
                Row(
                    modifier = (
                        if (scrolls) Modifier.width(cellWidth * row.size)
                        else Modifier.fillMaxWidth()
                        )
                        .background(if (header) color.copy(alpha = 0.10f) else Color.Transparent)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    row.forEachIndexed { col, text ->
                        Text(
                            text = text,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            fontWeight = if (header) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = when (block.aligns.getOrElse(col) { MdAlign.START }) {
                                MdAlign.START -> TextAlign.Start
                                MdAlign.CENTER -> TextAlign.Center
                                MdAlign.END -> TextAlign.End
                            },
                            color = if (header) color.copy(alpha = 0.92f) else color,
                            modifier = if (scrolls) {
                                Modifier.width(cellWidth - 8.dp)
                            } else {
                                Modifier.weight(weights.getOrElse(col) { 4f }).padding(end = 8.dp)
                            },
                        )
                    }
                }
                if (rowIndex < rendered.lastIndex) {
                    Box(
                        Modifier
                            .then(if (scrolls) Modifier.width(cellWidth * row.size) else Modifier.fillMaxWidth())
                            .height(1.dp)
                            .background(line),
                    )
                }
            }
        }
    }
}

/**
 * A picture the model answered with.
 *
 * Two things were missing and both of them broke the answer: markdown images were parsed as a link
 * with the URL dropped, so the bubble showed a stray `!alt`, and nothing in the AI layer ever
 * loaded a remote image. This draws it at the width of the bubble, never taller than a third of the
 * screen, and keeps the URL underneath as a caption — a dead host leaves a readable link instead of
 * an empty hole.
 */
@Composable
private fun ImageBlock(url: String, alt: String, color: Color, linkColor: Color) {
    val uriHandler = LocalUriHandler.current
    val shape = RoundedCornerShape(12.dp)
    // A picture this app drew itself lives in its own storage: there is no page to open for it, and
    // printing a /data/user/0 path under it would be noise.
    val local = url.startsWith("file:") || url.startsWith("/")
    // A dead host used to leave an empty 90dp hole where a poster should be, which reads as the app
    // failing to load rather than the picture being gone. The URL is shown instead, tappable.
    var failed by remember(url) { mutableStateOf(false) }
    if (failed && !local) {
        LinkCard(url = url, linkColor = linkColor, color = color)
        return
    }
    Column(Modifier.padding(vertical = 6.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Color(0xFF14161C))
                .border(1.dp, color.copy(alpha = 0.12f), shape)
                .then(
                    if (local) Modifier
                    else Modifier.clickable { runCatching { uriHandler.openUri(url) } },
                ),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = url,
                contentDescription = alt.ifBlank { "Image from the answer" },
                modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp, max = 320.dp),
                contentScale = ContentScale.FillWidth,
                onError = { failed = true },
            )
        }
        if (alt.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(alt, fontSize = 10.5.sp, color = color.copy(alpha = 0.6f), lineHeight = 14.sp)
        }
        if (!local) {
            Spacer(Modifier.height(2.dp))
            Text(
                MarkdownParser.inline(url, color, link = linkColor),
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A URL on its own line: the domain, and an arrow that leaves the app. */
@Composable
private fun LinkCard(url: String, linkColor: Color, color: Color) {
    // A card for something that is actually a picture is a picture. The AI layer pastes poster
    // URLs, and a row of links where posters were offered is not what was asked for.
    if (MarkdownParser.isImageUrl(url)) {
        ImageBlock(url = url, alt = "", color = color, linkColor = linkColor)
        return
    }
    val uriHandler = LocalUriHandler.current
    val shape = RoundedCornerShape(10.dp)
    val host = remember(url) {
        runCatching { java.net.URI(url).host?.removePrefix("www.") }.getOrNull().orEmpty()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(shape)
            .background(linkColor.copy(alpha = 0.10f))
            .border(1.dp, linkColor.copy(alpha = 0.28f), shape)
            .clickable { runCatching { uriHandler.openUri(url) } }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (host.isNotBlank()) {
                Text(host, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = linkColor)
            }
            Text(
                url,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = linkColor.copy(alpha = 0.85f),
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Rounded.OpenInNew, "Open link", Modifier.size(13.dp), tint = linkColor)
    }
}

@Composable
private fun MarkedLine(marker: String, body: AnnotatedString, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Text(
            marker,
            fontSize = 13.sp,
            color = color.copy(alpha = 0.7f),
            modifier = Modifier.width(16.dp),
        )
        Text(body, fontSize = 13.5.sp, lineHeight = 19.5.sp, color = color)
    }
}

@Composable
private fun CodeBlock(language: String, code: String) {
    var copied by remember(code) { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    // These four colours were hardcoded for a dark theme; in light mode the block stayed dark with
    // pale text floating in it.
    val dark = isSystemInDarkTheme()
    val blockBg = if (dark) Color(0xFF0E1420) else Color(0xFFF1F4F9)
    val blockLabel = if (dark) Color(0xFF8AA0BD) else Color(0xFF5A6B82)
    val blockText = if (dark) Color(0xFFD7E3F4) else Color(0xFF1B2430)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(blockBg),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    language.ifBlank { "code" }.lowercase(),
                    fontSize = 9.sp,
                    color = blockLabel,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            clipboard.setText(AnnotatedString(code))
                            copied = true
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        if (copied) Icons.Rounded.Done else Icons.Rounded.ContentCopy,
                        contentDescription = "Copy code",
                        modifier = Modifier.size(11.dp),
                        tint = blockLabel,
                    )
                    Text(
                        if (copied) "copied" else "copy",
                        fontSize = 9.sp,
                        color = blockLabel,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                code,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = blockText,
            )
        }
    }
}

// --- parser -----------------------------------------------------------------------------------

internal enum class MdAlign { START, CENTER, END }

internal sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Bullet(val text: String) : MdBlock
    data class Numbered(val index: Int, val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Code(val language: String, val code: String) : MdBlock
    data object Rule : MdBlock
    /** `![alt](url)` on its own line — a picture the model answered with. */
    data class Image(val alt: String, val url: String) : MdBlock
    /** A bare URL alone on a line: shown as a destination, not as a sentence. */
    data class LinkCard(val url: String) : MdBlock
    /** A pipe table. [aligns] is per column and comes from the `---:` separator row. */
    data class Table(
        val header: List<String>,
        val aligns: List<MdAlign>,
        val rows: List<List<String>>,
    ) : MdBlock
}

internal object MarkdownParser {

    private val numbered = Regex("""^(\d{1,2})[.)]\s+(.*)$""")

    /**
     * Table cells. Outer pipes are optional, which is what models actually emit; every cell is
     * trimmed, and a short row is padded later rather than allowed to shift columns.
     */
    private fun cells(line: String): List<String> {
        var s = line.trim()
        if (s.startsWith("|")) s = s.removePrefix("|")
        if (s.endsWith("|")) s = s.dropLast(1)
        return s.split("|").map { it.trim() }
    }

    /**
     * A horizontal rule: three or more of the same rule character. `----` and `______` are as
     * common in model output as `---` and used to survive as a paragraph of punctuation.
     */
    private fun isRule(line: String): Boolean =
        line.length >= 3 && line.all { it == '-' || it == '*' || it == '_' } && line.toSet().size == 1

    /** `--- | :--- | ---:` and friends: dashes, colons and spaces only, at least one dash. */
    private fun isSeparator(line: String): Boolean {
        val row = cells(line)
        if (row.isEmpty()) return false
        return row.all { cell ->
            cell.isNotEmpty() && cell.any { it == '-' } &&
                cell.all { it == '-' || it == ':' || it == ' ' }
        }
    }

    private fun alignOf(cell: String): MdAlign = when {
        cell.startsWith(":") && cell.endsWith(":") -> MdAlign.CENTER
        cell.endsWith(":") -> MdAlign.END
        else -> MdAlign.START
    }
    private val bullet = Regex("""^[-*+•]\s+(.*)$""")
    /**
     * A whole line that is one image. Alt text may be empty, which is common in model output, and
     * a title may follow the URL — `![shot](https://x/y.png "Screenshot")` is what most models
     * actually write, and the old pattern rejected it, so the picture arrived as text.
     */
    private val imageLine = Regex(
        """^!\[([^\]]*)\]\(\s*([^)\s]+?)(?:\s+["'][^"']*["'])?\s*\)$""",
    )

    /**
     * A line that is one markdown *link* whose target is a picture — `[A Christmas Story](https://…jpg)`.
     * Models write posters this way as often as they write `![]()`; rendering it as a link meant the
     * reader got a list of titles instead of the pictures that were being offered.
     */
    private val imageLink = Regex(
        """^\[([^\]]*)\]\(\s*(https?://\S+?\.(?:png|jpe?g|gif|webp|avif|bmp)(?:\?\S*)?)\s*\)$""",
        RegexOption.IGNORE_CASE,
    )

    /** A bare image URL on its own line: same picture, no markdown around it. */
    private val imageUrl = Regex(
        """^(https?://\S+\.(?:png|jpe?g|gif|webp|avif|bmp))(\?\S*)?$""",
        RegexOption.IGNORE_CASE,
    )
    /** A whole line that is one URL. */
    private val urlLine = Regex("""^(https?://[^\s]+)$""")
    private val heading = Regex("""^(#{1,6})\s+(.*)$""")

    /** True when a URL names a picture, by extension. Used by the parser and by the linker. */
    fun isImageUrl(url: String): Boolean = IMAGE_SUFFIX.containsMatchIn(url.substringBefore('?'))

    private val IMAGE_SUFFIX = Regex(
        """\.(?:png|jpe?g|gif|webp|avif|bmp)$""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Splits a document where [parse] would already be finished with what came before: a blank
     * line, outside a fenced block.
     *
     * This is not a guess about the markdown. `parse` flushes its paragraph on a blank line, ends a
     * table at one, and reads a fenced block as a single unit, so parsing the chunks and joining the
     * results is the same list of blocks as parsing the whole. That identity is what makes
     * [MarkdownMemo] safe: it caches chunks, not prefixes.
     */
    fun split(source: String): List<String> {
        val text = source.replace("\r\n", "\n")
        if (text.isEmpty()) return emptyList()
        val out = ArrayList<String>(8)
        val current = StringBuilder()
        var fence: String? = null
        for (line in text.split("\n")) {
            val trimmed = line.trim()
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                val marker = trimmed.take(3)
                val open = fence
                fence = when {
                    open == null -> marker
                    trimmed.startsWith(open) -> null
                    else -> open
                }
            }
            current.append(line).append('\n')
            // A blank line ends the chunk only when no fence is open: code may contain as many
            // blank lines as it likes and must stay in one piece.
            if (fence == null && trimmed.isEmpty()) {
                out.add(current.toString())
                current.setLength(0)
            }
        }
        if (current.isNotEmpty()) out.add(current.toString())
        return out
    }

    fun parse(source: String): List<MdBlock> {
        val blocks = mutableListOf<MdBlock>()
        val paragraph = StringBuilder()
        val lines = source.replace("\r\n", "\n").split("\n")
        var index = 0

        fun flushParagraph() {
            if (paragraph.isNotBlank()) {
                blocks.add(MdBlock.Paragraph(paragraph.toString().trim()))
                paragraph.clear()
            }
        }

        while (index < lines.size) {
            val raw = lines[index]
            val line = raw.trimEnd()
            val trimmed = line.trim()

            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                flushParagraph()
                val fence = trimmed.take(3)
                val language = trimmed.drop(3).trim()
                val code = StringBuilder()
                index++
                while (index < lines.size && !lines[index].trim().startsWith(fence)) {
                    code.append(lines[index]).append('\n')
                    index++
                }
                index++ // closing fence
                blocks.add(MdBlock.Code(language, code.toString().trimEnd('\n')))
                continue
            }

            // A table is a header row, a separator row, then body rows. While the answer is still
            // streaming the separator has not arrived yet, so the first line falls through to the
            // paragraph branch — and is re-read as a table on the very next chunk.
            if (trimmed.contains('|') && index + 1 < lines.size && isSeparator(lines[index + 1].trim())) {
                flushParagraph()
                val header = cells(trimmed)
                val aligns = cells(lines[index + 1].trim()).map { alignOf(it) }
                index += 2
                val rows = mutableListOf<List<String>>()
                while (index < lines.size) {
                    val row = lines[index].trim()
                    if (row.isEmpty() || !row.contains('|')) break
                    val parsed = cells(row)
                    rows.add(List(header.size) { col -> parsed.getOrElse(col) { "" } })
                    index++
                }
                blocks.add(MdBlock.Table(header, aligns, rows))
                continue
            }

            when {
                trimmed.isEmpty() -> flushParagraph()

                isRule(trimmed) -> {
                    flushParagraph()
                    blocks.add(MdBlock.Rule)
                }

                heading.matches(trimmed) -> {
                    flushParagraph()
                    val match = heading.find(trimmed)!!
                    blocks.add(MdBlock.Heading(match.groupValues[1].length, match.groupValues[2].trim()))
                }

                imageLine.matches(trimmed) -> {
                    flushParagraph()
                    val match = imageLine.find(trimmed)!!
                    blocks.add(MdBlock.Image(match.groupValues[1].trim(), match.groupValues[2].trim()))
                }

                // Pasted as a URL and nothing else, and it is a picture: draw the picture.
                imageUrl.matches(trimmed) -> {
                    flushParagraph()
                    blocks.add(MdBlock.Image("", trimmed))
                }

                imageLink.matches(trimmed) -> {
                    flushParagraph()
                    val match = imageLink.find(trimmed)!!
                    blocks.add(MdBlock.Image(match.groupValues[1].trim(), match.groupValues[2].trim()))
                }

                // A link the model pasted on its own line was previously swallowed into the
                // paragraph above it and arrived as bare text nobody could tap.
                urlLine.matches(trimmed) -> {
                    flushParagraph()
                    blocks.add(MdBlock.LinkCard(trimmed))
                }

                bullet.matches(trimmed) -> {
                    flushParagraph()
                    blocks.add(MdBlock.Bullet(bullet.find(trimmed)!!.groupValues[1].trim()))
                }

                numbered.matches(trimmed) -> {
                    flushParagraph()
                    val match = numbered.find(trimmed)!!
                    blocks.add(MdBlock.Numbered(match.groupValues[1].toIntOrNull() ?: 1, match.groupValues[2].trim()))
                }

                trimmed.startsWith(">") -> {
                    flushParagraph()
                    blocks.add(MdBlock.Quote(trimmed.removePrefix(">").trim()))
                }

                else -> {
                    if (paragraph.isNotEmpty()) paragraph.append('\n')
                    paragraph.append(line.trim())
                }
            }
            index++
        }
        flushParagraph()
        return blocks
    }

    /**
     * Inline pass. Handles `code`, ***bold italic***, **bold**, *italic*, ~~strike~~ and [links](url).
     * Any asterisk that survives parsing is dropped, which is what keeps `***` off the screen.
     */
    /** A scheme-less host is a link too: models write `example.com/page` constantly. */
    private fun normaliseUrl(raw: String): String {
        val u = raw.trim().removeSurrounding("<", ">").trim()
        if (u.isEmpty()) return ""
        return when {
            u.startsWith("http://") || u.startsWith("https://") -> u
            u.startsWith("mailto:") || u.startsWith("tel:") -> u
            u.startsWith("/") -> u
            else -> "https://" + u
        }
    }

    fun inline(
        text: String,
        color: Color,
        heading: Boolean = false,
        link: Color = Color(0xFF7CC0FF),
    ): AnnotatedString = buildAnnotatedString {
        var i = 0
        var plain = StringBuilder()

        fun flush() {
            if (plain.isNotEmpty()) {
                append(plain.toString())
                plain = StringBuilder()
            }
        }

        fun readUntil(token: String, from: Int): Int {
            val end = text.indexOf(token, from)
            return if (end > from) end else -1
        }

        while (i < text.length) {
            val ch = text[i]

            // inline code
            if (ch == '`') {
                val end = readUntil("`", i + 1)
                if (end > 0) {
                    flush()
                    pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = color.copy(alpha = 0.12f)))
                    append(text.substring(i + 1, end))
                    pop()
                    i = end + 1
                    continue
                }
            }

            // Links: [label](url) becomes a real link, and so does ![[alt](url)], which used to
            // leave a stray exclamation mark and drop the URL. The annotation is what makes the
            // text tappable — Compose opens it through the platform's UriHandler.
            if (ch == '[' || (ch == '!' && i + 1 < text.length && text[i + 1] == '[')) {
                val open = if (ch == '!') i + 1 else i
                val close = text.indexOf(']', open + 1)
                if (close > open && close + 1 < text.length && text[close + 1] == '(') {
                    val endUrl = text.indexOf(')', close + 2)
                    if (endUrl > close) {
                        val label = text.substring(open + 1, close)
                        val url = normaliseUrl(text.substring(close + 2, endUrl))
                        flush()
                        if (url.isNotBlank()) {
                            withLink(
                                LinkAnnotation.Url(
                                    url,
                                    TextLinkStyles(
                                        SpanStyle(
                                            color = link,
                                            textDecoration = TextDecoration.Underline,
                                        ),
                                    ),
                                ),
                            ) {
                                append(parseNested(label.ifBlank { url }, color))
                            }
                        } else {
                            append(label)
                        }
                        i = endUrl + 1
                        continue
                    }
                }
            }

            // A URL typed straight into the sentence. Before this, every http link in an answer
            // was plain grey text.
            if (ch == 'h' && (text.startsWith("https://", i) || text.startsWith("http://", i))) {
                var end = i
                while (end < text.length && !text[end].isWhitespace() && text[end] !in "()[]<>\"'") end++
                var stop = end
                while (stop > i + 8 && text[stop - 1] in ".,;:!?*_") stop--
                val url = text.substring(i, stop)
                if (url.length > 8) {
                    flush()
                    withLink(
                        LinkAnnotation.Url(
                            url,
                            TextLinkStyles(
                                SpanStyle(color = link, textDecoration = TextDecoration.Underline),
                            ),
                        ),
                    ) {
                        append(url)
                    }
                    i = stop
                    continue
                }
            }

            // emphasis: longest marker wins
            if (ch == '*' || ch == '_' || ch == '~') {
                val marker = when {
                    text.startsWith("***", i) -> "***"
                    text.startsWith("**", i) -> "**"
                    text.startsWith("~~", i) -> "~~"
                    else -> ch.toString()
                }
                val end = readUntil(marker, i + marker.length)
                if (end > 0) {
                    flush()
                    pushStyle(
                        when (marker) {
                            "***" -> SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
                            "**" -> SpanStyle(fontWeight = FontWeight.Bold)
                            "~~" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                            else -> SpanStyle(fontStyle = FontStyle.Italic)
                        },
                    )
                    append(parseNested(text.substring(i + marker.length, end), color))
                    pop()
                    i = end + marker.length
                    continue
                }
                // unmatched marker: drop it rather than printing it
                i += if (marker.length > 1) marker.length else 1
                continue
            }

            plain.append(ch)
            i++
        }
        flush()
        if (heading) {
            addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), 0, length)
        }
    }

    /** Nested emphasis inside a run is rare; strip its markers but keep the words. */
    private fun parseNested(inner: String, color: Color): String =
        inner.replace("***", "").replace("**", "").replace("~~", "")
}

/**
 * Parse and span reuse for one bubble.
 *
 * During streaming the text grows by a few characters every 60 ms, and both halves of rendering —
 * the block parse and the inline styling — used to be redone for the whole answer each time. The
 * parser terminates a paragraph, list, quote and table at a blank line, so the document is exactly
 * its blank-line-separated chunks concatenated; each chunk is parsed once and kept. The newest
 * chunk is the only one that grows, so the cost of a push falls from the length of the answer to
 * the length of its last paragraph.
 *
 * The cache dies with the bubble, so a long conversation cannot accumulate anything.
 */
internal class MarkdownMemo {

    private var lastText = ""
    private var lastBlocks: List<MdBlock> = emptyList()
    private val chunks = Lru<String, List<MdBlock>>(96)
    private val spans = Lru<SpanKey, AnnotatedString>(192)

    /** The blocks of this text, reusing everything that has not changed. */
    fun blocks(text: String): List<MdBlock> {
        if (text == lastText) return lastBlocks
        val fresh = ArrayList<MdBlock>(lastBlocks.size + 4)
        for (chunk in MarkdownParser.split(text)) {
            fresh.addAll(chunks[chunk] ?: MarkdownParser.parse(chunk).also { chunks[chunk] = it })
        }
        lastText = text
        lastBlocks = fresh
        return fresh
    }

    /**
     * The styled line for one block, or null when the block is drawn without inline styling.
     *
     * Keyed on the block's own content and the two colours, so a table that did not change is not
     * re-scanned when the paragraph under it grows.
     */
    fun span(block: MdBlock, color: Color, link: Color): AnnotatedString? {
        val key = SpanKey(block, color.toArgb(), link.toArgb())
        spans[key]?.let { return it }
        val built = when (block) {
            is MdBlock.Heading -> MarkdownParser.inline(block.text, color, heading = true, link = link)
            is MdBlock.Paragraph -> MarkdownParser.inline(block.text, color, link = link)
            is MdBlock.Bullet -> MarkdownParser.inline(block.text, color, link = link)
            is MdBlock.Numbered -> MarkdownParser.inline(block.text, color, link = link)
            is MdBlock.Quote -> MarkdownParser.inline(block.text, color, link = link)
            // Rules, code, tables, pictures and link cards are drawn without inline styling.
            else -> return null
        }
        spans[key] = built
        return built
    }

    private data class SpanKey(val block: MdBlock, val color: Int, val link: Int)

    /** Small access-ordered map: the work set is one bubble, and eviction only costs a re-parse. */
    private class Lru<K, V>(private val capacity: Int) : LinkedHashMap<K, V>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>): Boolean = size > capacity
    }
}
