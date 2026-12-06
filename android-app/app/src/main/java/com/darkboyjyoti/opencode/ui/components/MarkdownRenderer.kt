package com.darkboyjyoti.opencode.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily

private sealed class MdBlock {
    data class Paragraph(val text: String) : MdBlock()
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class CodeBlock(val lang: String, val code: String) : MdBlock()
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock()
    data object Divider : MdBlock()
}

private val TABLE_SEP_REGEX = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")
private val HR_REGEX = Regex("^\\s*([-*_]){3,}\\s*$")

private fun splitTableRow(line: String): List<String> {
    var trimmed = line.trim()
    if (trimmed.startsWith("|")) trimmed = trimmed.substring(1)
    if (trimmed.endsWith("|")) trimmed = trimmed.substring(0, trimmed.length - 1)
    return trimmed.split("|").map { it.trim() }
}

private fun parseMarkdownBlocks(input: String): List<MdBlock> {
    val blocks = mutableListOf<MdBlock>()
    val lines = input.lines()
    val buf = StringBuilder()
    var inCode = false
    var codeLang = ""

    fun flushParagraph() {
        val text = buf.toString().trim()
        if (text.isNotEmpty()) {
            blocks.add(MdBlock.Paragraph(text))
        }
        buf.clear()
    }

    var idx = 0
    while (idx < lines.size) {
        val line = lines[idx]
        val trimmed = line.trimStart()

        if (trimmed.startsWith("```")) {
            if (!inCode) {
                flushParagraph()
                inCode = true
                codeLang = trimmed.removePrefix("```").trim()
            } else {
                blocks.add(MdBlock.CodeBlock(codeLang, buf.toString().trimEnd()))
                buf.clear()
                inCode = false
                codeLang = ""
            }
            idx++
            continue
        }

        if (inCode) {
            buf.append(line).append('\n')
            idx++
            continue
        }

        // GFM Table detection: header line with '|' followed by separator line |---|---|
        if (line.contains("|") && idx + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[idx + 1])) {
            flushParagraph()
            val headers = splitTableRow(line)
            idx += 2
            val rows = mutableListOf<List<String>>()
            while (idx < lines.size) {
                val rLine = lines[idx]
                if (rLine.isBlank() || !rLine.contains("|")) break
                rows.add(splitTableRow(rLine))
                idx++
            }
            blocks.add(MdBlock.Table(headers = headers, rows = rows))
            continue
        }

        // Headings (#, ##, ###)
        val headingMatch = Regex("^(#{1,3})\\s+(.+)$").matchEntire(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            blocks.add(MdBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2].trim()))
            idx++
            continue
        }

        // Horizontal rule
        if (HR_REGEX.matches(line)) {
            flushParagraph()
            blocks.add(MdBlock.Divider)
            idx++
            continue
        }

        if (line.isBlank()) {
            flushParagraph()
        } else {
            if (buf.isNotEmpty()) buf.append('\n')
            buf.append(line)
        }
        idx++
    }

    if (buf.isNotEmpty()) {
        if (inCode) blocks.add(MdBlock.CodeBlock(codeLang, buf.toString().trimEnd()))
        else flushParagraph()
    }
    return blocks
}

private fun formatInlineMarkdown(
    text: String,
    primaryColor: Color,
    codeBg: Color,
    codeColor: Color,
    codeFontSize: Float = 15.5f,
): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end > i + 2) {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = primaryColor)) {
                            append(text.substring(i + 2, end))
                        }
                        i = end + 2
                    } else {
                        append(text[i++])
                    }
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i + 1) {
                        withStyle(
                            SpanStyle(
                                fontFamily = MonoFontFamily,
                                background = codeBg,
                                color = codeColor,
                                fontSize = codeFontSize.sp,
                            )
                        ) {
                            append("\u2009${text.substring(i + 1, end)}\u2009")
                        }
                        i = end + 1
                    } else {
                        append(text[i++])
                    }
                }
                text[i] == '*' && (i + 1 < text.length && text[i + 1] != ' ') -> {
                    val end = text.indexOf('*', i + 1)
                    if (end > i + 1) {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            append(text.substring(i + 1, end))
                        }
                        i = end + 1
                    } else {
                        append(text[i++])
                    }
                }
                else -> append(text[i++])
            }
        }
    }
}

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val clipboard = LocalClipboardManager.current
    val colors = MaterialTheme.colorScheme

    SelectionContainer {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            blocks.forEach { block ->
                when (block) {
                    is MdBlock.Heading -> {
                        val style = when (block.level) {
                            1 -> MaterialTheme.typography.titleLarge
                            2 -> MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp)
                            else -> MaterialTheme.typography.titleMedium
                        }
                        Text(
                            text = formatInlineMarkdown(block.text, colors.onSurface, colors.secondaryContainer, colors.primary),
                            style = style,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                    }
                    is MdBlock.Divider -> {
                        HorizontalDivider(color = colors.outline, thickness = 1.dp)
                    }
                    is MdBlock.Paragraph -> {
                        val styled = remember(block.text, colors.onSurface, colors.secondaryContainer, colors.primary) {
                            formatInlineMarkdown(
                                text = block.text,
                                primaryColor = colors.onSurface,
                                codeBg = colors.secondaryContainer,
                                codeColor = colors.primary,
                            )
                        }
                        Text(
                            text = styled,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurface,
                        )
                    }
                    is MdBlock.Table -> {
                        MarkdownTable(headers = block.headers, rows = block.rows)
                    }
                    is MdBlock.CodeBlock -> {
                        val isVisualChart = remember(block.code) {
                            block.code.any { it in "█▓▒░─│┌┐└┘├┤┬┴┼" } ||
                                block.code.lines().any { it.length > 48 }
                        }
                        val codeFontSize = if (isVisualChart) 11.5.sp else 13.5.sp
                        val codeLineHeight = if (isVisualChart) 17.sp else 20.sp
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.background)
                                .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.secondaryContainer)
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = block.lang.ifBlank { if (isVisualChart) "chart" else "code" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                )
                                IconButton(
                                    onClick = { clipboard.setText(AnnotatedString(block.code)) },
                                    modifier = Modifier.size(26.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy code",
                                        tint = colors.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                            Text(
                                text = block.code,
                                softWrap = false,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontSize = codeFontSize,
                                    lineHeight = codeLineHeight,
                                ),
                                color = colors.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(if (isVisualChart) 10.dp else 13.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownTable(
    headers: List<String>,
    rows: List<List<String>>,
) {
    val colors = MaterialTheme.colorScheme
    val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0)
    if (colCount == 0) return

    // Estimate comfortable column widths so cells align neatly like a native data table
    val colWidths = remember(headers, rows) {
        List(colCount) { c ->
            val maxChars = maxOf(
                headers.getOrNull(c)?.length ?: 0,
                rows.maxOfOrNull { it.getOrNull(c)?.length ?: 0 } ?: 0,
            )
            when {
                maxChars <= 8 -> 84.dp
                maxChars <= 16 -> 136.dp
                maxChars <= 28 -> 200.dp
                else -> 250.dp
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceVariant)
            .border(1.dp, colors.outline, RoundedCornerShape(14.dp))
            .horizontalScroll(rememberScrollState()),
    ) {
        Column {
            // Header row
            Row(
                modifier = Modifier
                    .background(colors.secondaryContainer)
                    .height(IntrinsicSize.Min),
            ) {
                for (c in 0 until colCount) {
                    val cellText = headers.getOrNull(c).orEmpty()
                    Box(
                        modifier = Modifier
                            .width(colWidths[c])
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = formatInlineMarkdown(
                                text = cellText,
                                primaryColor = colors.primary,
                                codeBg = colors.surfaceVariant,
                                codeColor = colors.primary,
                                codeFontSize = 13.5f,
                            ),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                            ),
                            color = colors.primary,
                        )
                    }
                    if (c < colCount - 1) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(1.dp)
                                .background(colors.outline)
                        )
                    }
                }
            }

            // Data rows
            rows.forEach { row ->
                HorizontalDivider(color = colors.outline, thickness = 1.dp)
                Row(
                    modifier = Modifier.height(IntrinsicSize.Min),
                ) {
                    for (c in 0 until colCount) {
                        val cellText = row.getOrNull(c).orEmpty()
                        Box(
                            modifier = Modifier
                                .width(colWidths[c])
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = formatInlineMarkdown(
                                    text = cellText,
                                    primaryColor = colors.onSurface,
                                    codeBg = colors.background,
                                    codeColor = colors.tertiary,
                                    codeFontSize = 13.5f,
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 14.5.sp,
                                    lineHeight = 20.sp,
                                ),
                                color = colors.onSurface,
                            )
                        }
                        if (c < colCount - 1) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(1.dp)
                                    .background(colors.outline)
                            )
                        }
                    }
                }
            }
        }
    }
}
