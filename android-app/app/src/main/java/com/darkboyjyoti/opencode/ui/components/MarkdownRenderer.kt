package com.darkboyjyoti.opencode.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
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
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.composed
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay


class DrawerDragController(
    val getTranslationX: () -> Float,
    val onDragDelta: (Float) -> Unit,
    val onDragEnd: (Float) -> Unit,
)

val LocalDrawerDrag = compositionLocalOf<DrawerDragController?> { null }

private fun Modifier.horizontalScrollOrOpenDrawer(
    scrollState: ScrollState,
    drawerDrag: DrawerDragController?,
): Modifier = composed {
    if (drawerDrag == null) {
        return@composed this.horizontalScroll(scrollState)
    }
    val density = LocalDensity.current
    val horizSlopPx = with(density) { 20.dp.toPx() }
    val vertCancelPx = with(density) { 12.dp.toPx() }
    this
        .pointerInput(scrollState, drawerDrag, horizSlopPx, vertCancelPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (scrollState.value != 0) return@awaitEachGesture
                // Convert local X to stationary window X by adding current drawer translationX.
                // This eliminates the feedback-loop oscillation caused by reading local coordinates
                // inside a moving/translated composable!
                val startScreenX = down.position.x + drawerDrag.getTranslationX()
                val startY = down.position.y
                var draggingDrawer = false
                var lastScreenX = startScreenX
                val velocityTracker = VelocityTracker()
                velocityTracker.addPosition(down.uptimeMillis, androidx.compose.ui.geometry.Offset(startScreenX, startY))
                try {
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        if (event.changes.size > 1) break
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val curScreenX = change.position.x + drawerDrag.getTranslationX()
                        val curY = change.position.y
                        velocityTracker.addPosition(change.uptimeMillis, androidx.compose.ui.geometry.Offset(curScreenX, curY))
                        val dx = curScreenX - startScreenX
                        val dy = curY - startY
                        if (!draggingDrawer) {
                            if (scrollState.value > 0 || (abs(dy) > vertCancelPx && abs(dy) >= abs(dx))) {
                                break
                            }
                            if (dx < -horizSlopPx) {
                                break
                            }
                            if (dx > horizSlopPx && abs(dx) > abs(dy) * 2.0f && scrollState.value == 0) {
                                draggingDrawer = true
                                // Start smoothly from 0px delta (no sudden +20dp magnetic tug!)
                                lastScreenX = curScreenX
                                change.consume()
                            }
                        } else {
                            val deltaX = curScreenX - lastScreenX
                            lastScreenX = curScreenX
                            change.consume()
                            drawerDrag.onDragDelta(deltaX)
                        }
                    }
                } finally {
                    if (draggingDrawer) {
                        drawerDrag.onDragEnd(velocityTracker.calculateVelocity().x)
                    }
                }
            }
        }
        .horizontalScroll(scrollState)
}


@Immutable
internal sealed class MdBlock {
    @Immutable data class Paragraph(val text: String) : MdBlock()
    @Immutable data class Heading(val level: Int, val text: String) : MdBlock()
    @Immutable data class BulletItem(val text: String, val indent: Int = 0) : MdBlock()
    @Immutable data class NumberedItem(val number: String, val text: String, val indent: Int = 0) : MdBlock()
    @Immutable data class Quote(val text: String) : MdBlock()
    @Immutable data class CodeBlock(val lang: String, val code: String) : MdBlock()
    @Immutable data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock()
    @Immutable data object Divider : MdBlock()
}

/**
 * Splits markdown into (stablePrefix, activeTail) at the last blank-line boundary outside
 * fenced code blocks. During live streaming, [stablePrefix] stays immutable so Compose caches
 * its parsed [MdBlock] list in O(1) and only re-parses the small active tail.
 */
private fun splitStableMarkdownPrefix(input: String): Pair<String, String> {
    if (input.length < 240) return "" to input
    var inFence = false
    var lastSafeSplit = -1
    var pos = 0
    val len = input.length
    while (pos < len) {
        val nl = input.indexOf('\n', pos)
        val lineEnd = if (nl == -1) len else nl
        val trimmed = input.substring(pos, lineEnd).trimStart()
        if (trimmed.startsWith("```")) {
            inFence = !inFence
        } else if (!inFence && trimmed.isEmpty() && nl != -1 && lineEnd + 1 < len) {
            lastSafeSplit = lineEnd + 1
        }
        if (nl == -1) break
        pos = nl + 1
    }
    return if (lastSafeSplit > 0 && lastSafeSplit < len) {
        input.substring(0, lastSafeSplit) to input.substring(lastSafeSplit)
    } else {
        "" to input
    }
}

private val TABLE_SEP_REGEX = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")
private val HR_REGEX = Regex("^\\s*([-*_]){3,}\\s*$")
private val BULLET_REGEX = Regex("^(\\s*)[-*•]\\s+(.+)$")
private val NUMBERED_REGEX = Regex("^(\\s*)(\\d+)[.)]\\s+(.+)$")
private val QUOTE_REGEX = Regex("^\\s*>\\s?(.*)$")
private val HEADING_REGEX = Regex("^(#{1,4})\\s+(.+)$")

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

        // Headings (#, ##, ###, ####)
        val headingMatch = HEADING_REGEX.matchEntire(trimmed)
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

        // Blockquote
        val quoteMatch = QUOTE_REGEX.matchEntire(line)
        if (quoteMatch != null) {
            flushParagraph()
            blocks.add(MdBlock.Quote(quoteMatch.groupValues[1].trim()))
            idx++
            continue
        }

        // Bullet list item
        val bulletMatch = BULLET_REGEX.matchEntire(line)
        if (bulletMatch != null) {
            flushParagraph()
            val indentLevel = (bulletMatch.groupValues[1].length / 2).coerceIn(0, 3)
            blocks.add(MdBlock.BulletItem(bulletMatch.groupValues[2].trim(), indentLevel))
            idx++
            continue
        }

        // Numbered list item
        val numMatch = NUMBERED_REGEX.matchEntire(line)
        if (numMatch != null) {
            flushParagraph()
            val indentLevel = (numMatch.groupValues[1].length / 2).coerceIn(0, 3)
            blocks.add(MdBlock.NumberedItem(numMatch.groupValues[2], numMatch.groupValues[3].trim(), indentLevel))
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

private fun AnnotatedString.Builder.appendInlineMarkdown(
    text: String,
    primaryColor: Color,
    codeBg: Color,
    codeColor: Color,
    codeFontSize: Float = 15.0f,
) {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = primaryColor)) {
                        appendInlineMarkdown(
                            text = text.substring(i + 2, end),
                            primaryColor = primaryColor,
                            codeBg = codeBg,
                            codeColor = codeColor,
                            codeFontSize = codeFontSize,
                        )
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
            text[i] == '[' -> {
                val closeBracket = text.indexOf(']', i + 1)
                if (closeBracket > i + 1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        val label = text.substring(i + 1, closeBracket)
                        val url = text.substring(closeBracket + 2, closeParen).trim()
                        val isHttpUrl = url.startsWith("https://", ignoreCase = true) ||
                            url.startsWith("http://", ignoreCase = true)
                        if (isHttpUrl) {
                            withLink(
                                LinkAnnotation.Url(
                                    url = url,
                                    styles = TextLinkStyles(
                                        style = SpanStyle(
                                            color = codeColor,
                                            fontWeight = FontWeight.Medium,
                                            textDecoration = TextDecoration.Underline,
                                        ),
                                    ),
                                ),
                            ) {
                                append(label)
                            }
                        } else {
                            withStyle(SpanStyle(color = codeColor, fontWeight = FontWeight.Medium)) {
                                append(label)
                            }
                        }
                        i = closeParen + 1
                    } else {
                        append(text[i++])
                    }
                } else {
                    append(text[i++])
                }
            }
            text.startsWith("https://", i) || text.startsWith("http://", i) -> {
                var end = i
                while (end < text.length && !text[end].isWhitespace() && text[end] !in "<>\"'") {
                    end++
                }
                while (end > i && text[end - 1] in ".,;:!?)") {
                    end--
                }
                val url = text.substring(i, end)
                if (url.length > 10) {
                    withLink(
                        LinkAnnotation.Url(
                            url = url,
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = codeColor,
                                    fontWeight = FontWeight.Medium,
                                    textDecoration = TextDecoration.Underline,
                                ),
                            ),
                        ),
                    ) {
                        append(url)
                    }
                    i = end
                } else {
                    append(text[i++])
                }
            }
            text[i] == '*' && (i + 1 < text.length && text[i + 1] != ' ') -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        appendInlineMarkdown(
                            text = text.substring(i + 1, end),
                            primaryColor = primaryColor,
                            codeBg = codeBg,
                            codeColor = codeColor,
                            codeFontSize = codeFontSize,
                        )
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

private data class InlineMarkdownCacheKey(
    val text: String,
    val primary: ULong,
    val codeBg: ULong,
    val codeColor: ULong,
    val codeFontSize: Float,
)

private val parsedBlocksCache = android.util.LruCache<String, List<MdBlock>>(256)
private val inlineMarkdownCache = android.util.LruCache<InlineMarkdownCacheKey, AnnotatedString>(2048)

internal fun parseMarkdownBlocksCached(input: String, cacheWhole: Boolean = true): List<MdBlock> {
    if (input.isEmpty()) return emptyList()
    if (cacheWhole) {
        parsedBlocksCache.get(input)?.let { return it }
    }
    val (stablePrefix, activeTail) = splitStableMarkdownPrefix(input)
    val stableBlocks = if (stablePrefix.isEmpty()) {
        emptyList()
    } else {
        parsedBlocksCache.get(stablePrefix) ?: parseMarkdownBlocks(stablePrefix).also {
            parsedBlocksCache.put(stablePrefix, it)
        }
    }
    val tailBlocks = if (activeTail.isEmpty()) {
        emptyList()
    } else if (cacheWhole) {
        parsedBlocksCache.get(activeTail) ?: parseMarkdownBlocks(activeTail).also {
            parsedBlocksCache.put(activeTail, it)
        }
    } else {
        parseMarkdownBlocks(activeTail)
    }
    val result = when {
        stableBlocks.isEmpty() -> tailBlocks
        tailBlocks.isEmpty() -> stableBlocks
        else -> stableBlocks + tailBlocks
    }
    if (cacheWhole && input.length <= 65_536) {
        parsedBlocksCache.put(input, result)
    }
    return result
}

private fun formatInlineMarkdown(
    text: String,
    primaryColor: Color,
    codeBg: Color,
    codeColor: Color,
    codeFontSize: Float = 15.0f,
): AnnotatedString {
    val key = InlineMarkdownCacheKey(
        text = text,
        primary = primaryColor.value,
        codeBg = codeBg.value,
        codeColor = codeColor.value,
        codeFontSize = codeFontSize,
    )
    inlineMarkdownCache.get(key)?.let { return it }
    val built = buildAnnotatedString {
        appendInlineMarkdown(text, primaryColor, codeBg, codeColor, codeFontSize)
    }
    if (text.length <= 8_192) {
        inlineMarkdownCache.put(key, built)
    }
    return built
}

@Composable
internal fun MarkdownLazyBlock(
    block: MdBlock,
    modifier: Modifier = Modifier,
    wrapInSelectionContainer: Boolean = true,
) {
    if (!wrapInSelectionContainer || block is MdBlock.Divider || block is MdBlock.CodeBlock || block is MdBlock.Table) {
        Box(modifier = modifier.fillMaxWidth()) {
            MarkdownBlockItem(block = block)
        }
    } else {
        SelectionContainer(modifier = modifier.fillMaxWidth()) {
            MarkdownBlockItem(block = block)
        }
    }
}

@Composable
internal fun MarkdownBlockGroup(
    blocks: List<MdBlock>,
    modifier: Modifier = Modifier,
    selectable: Boolean = true,
    onSelectionFocusChanged: ((Boolean) -> Unit)? = null,
) {
    if (selectable) {
        SelectionContainer(
            modifier = modifier
                .fillMaxWidth()
                .onFocusChanged { focusState ->
                    onSelectionFocusChanged?.invoke(focusState.hasFocus)
                },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                blocks.forEachIndexed { idx, block ->
                    key(idx) {
                        MarkdownBlockItem(block = block)
                    }
                }
            }
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            blocks.forEachIndexed { idx, block ->
                key(idx) {
                    MarkdownBlockItem(block = block)
                }
            }
        }
    }
}

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(markdown) { parseMarkdownBlocksCached(markdown, cacheWhole = true) }

    SelectionContainer {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            blocks.forEachIndexed { idx, block ->
                key(idx) {
                    MarkdownBlockItem(block = block)
                }
            }
        }
    }
}

@Composable
private fun MarkdownBlockItem(block: MdBlock) {
    val clipboard = LocalClipboardManager.current
    val colors = MaterialTheme.colorScheme
    when (block) {
        is MdBlock.Heading -> {
            val style = when (block.level) {
                1 -> MaterialTheme.typography.titleLarge
                2 -> MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp)
                else -> MaterialTheme.typography.titleMedium
            }
            val styled = remember(block.text, colors.onSurface, colors.secondaryContainer, colors.primary) {
                formatInlineMarkdown(block.text, colors.onSurface, colors.secondaryContainer, colors.primary)
            }
            Text(
                text = styled,
                style = style.copy(lineBreak = LineBreak.Heading),
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
            )
        }
                    is MdBlock.Divider -> {
                        HorizontalDivider(color = colors.outline, thickness = 1.dp)
                    }
                    is MdBlock.BulletItem -> {
                        val styled = remember(block.text, colors.onSurface, colors.secondaryContainer, colors.primary) {
                            formatInlineMarkdown(
                                text = block.text,
                                primaryColor = colors.onSurface,
                                codeBg = colors.secondaryContainer,
                                codeColor = colors.primary,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (4 + block.indent * 14).dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.primary,
                            )
                            Text(
                                text = styled,
                                style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Paragraph),
                                color = colors.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    is MdBlock.NumberedItem -> {
                        val styled = remember(block.text, colors.onSurface, colors.secondaryContainer, colors.primary) {
                            formatInlineMarkdown(
                                text = block.text,
                                primaryColor = colors.onSurface,
                                codeBg = colors.secondaryContainer,
                                codeColor = colors.primary,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (4 + block.indent * 14).dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = "${block.number}.",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary,
                            )
                            Text(
                                text = styled,
                                style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Paragraph),
                                color = colors.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    is MdBlock.Quote -> {
                        val styled = remember(block.text, colors.onSurface, colors.secondaryContainer, colors.primary) {
                            formatInlineMarkdown(
                                text = block.text,
                                primaryColor = colors.onSurface,
                                codeBg = colors.secondaryContainer,
                                codeColor = colors.primary,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(colors.primary.copy(alpha = 0.65f)),
                            )
                            Text(
                                text = styled,
                                style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Paragraph),
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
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
                            style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Paragraph),
                            color = colors.onSurface,
                        )
                    }
                    is MdBlock.Table -> {
                        MarkdownTable(headers = block.headers, rows = block.rows)
                    }
                    is MdBlock.CodeBlock -> {
                        val haptic = LocalHapticFeedback.current
                        var copied by remember(block.code) { mutableStateOf(false) }
                        LaunchedEffect(copied) {
                            if (copied) {
                                delay(1600)
                                copied = false
                            }
                        }
                        val codeLines = remember(block.code) { block.code.lines() }
                        val isCollapsible = codeLines.size > 26
                        var isCollapsed by remember(block.code) { mutableStateOf(false) }
                        var expanded by remember(block.code) { mutableStateOf(false) }
                        val displayedCode = remember(block.code, isCollapsible, expanded) {
                            if (isCollapsible && !expanded) codeLines.take(22).joinToString("\n")
                            else block.code
                        }
                        val isVisualChart = remember(block.code) {
                            block.code.any { it in "█▓▒░─│┌┐└┘├┤┬┴┼" } ||
                                codeLines.any { it.length > 48 }
                        }
                        val codeFontSize = if (isVisualChart) 11.5.sp else 13.5.sp
                        val codeLineHeight = if (isVisualChart) 17.sp else 20.sp
                        val highlighted = remember(displayedCode, block.lang, isVisualChart, colors.onSurface, colors.primary, colors.tertiary, colors.onSurfaceVariant) {
                            if (isVisualChart) AnnotatedString(displayedCode)
                            else highlightCodeLightweight(
                                code = displayedCode,
                                textColor = colors.onSurface,
                                keywordColor = colors.primary,
                                stringColor = colors.tertiary,
                                commentColor = colors.onSurfaceVariant.copy(alpha = 0.72f),
                            )
                        }
                        val headerLabel = remember(block.lang, isVisualChart, codeLines.size) {
                            val langLabel = block.lang.ifBlank { if (isVisualChart) "chart" else "code" }
                            if (codeLines.size > 1) "$langLabel · ${codeLines.size} lines" else langLabel
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.background)
                                .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
                        ) {
                            DisableSelection {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(colors.secondaryContainer)
                                        .clickable { isCollapsed = !isCollapsed }
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ExpandMore,
                                            contentDescription = if (isCollapsed) "Expand code" else "Collapse code",
                                            tint = colors.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(16.dp)
                                                .rotate(if (isCollapsed) -90f else 0f),
                                        )
                                        Text(
                                            text = headerLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                clipboard.setText(AnnotatedString(block.code))
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                copied = true
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                            contentDescription = if (copied) "Copied" else "Copy code",
                                            tint = if (copied) colors.primary else colors.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = if (copied) "Copied" else "Copy",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (copied) colors.primary else colors.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            AnimatedVisibility(visible = !isCollapsed) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = highlighted,
                                        softWrap = false,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = codeFontSize,
                                            lineHeight = codeLineHeight,
                                        ),
                                        color = colors.onSurface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScrollOrOpenDrawer(rememberScrollState(), LocalDrawerDrag.current)
                                            .padding(if (isVisualChart) 10.dp else 13.dp),
                                    )
                                    if (isCollapsible) {
                                        HorizontalDivider(color = colors.outline.copy(alpha = 0.5f), thickness = 1.dp)
                                        DisableSelection {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceEvenly,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = if (expanded) "Show less" else "Show all ${codeLines.size} lines",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = colors.primary,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable { expanded = !expanded }
                                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                                )
                                                Text(
                                                    text = "Collapse",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = colors.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable { isCollapsed = true }
                                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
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
            .horizontalScrollOrOpenDrawer(rememberScrollState(), LocalDrawerDrag.current),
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

private val CODE_KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "data", "sealed", "enum",
    "private", "public", "internal", "override", "suspend", "return", "if", "else",
    "when", "for", "while", "do", "try", "catch", "finally", "throw", "import",
    "package", "def", "async", "await", "const", "let", "function", "export",
    "from", "as", "in", "is", "true", "false", "null", "None", "True", "False",
    "struct", "impl", "fn", "pub", "match", "use", "type", "new", "this", "super",
)

private fun highlightCodeLightweight(
    code: String,
    textColor: Color,
    keywordColor: Color,
    stringColor: Color,
    commentColor: Color,
): AnnotatedString {
    if (code.length > 6000) return AnnotatedString(code)
    return buildAnnotatedString {
        var i = 0
        val len = code.length
        while (i < len) {
            val ch = code[i]
            when {
                // Line comments: // or #
                (ch == '/' && i + 1 < len && code[i + 1] == '/') ||
                    (ch == '#' && (i == 0 || code[i - 1].isWhitespace())) -> {
                    val end = code.indexOf('\n', i).let { if (it == -1) len else it }
                    withStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic)) {
                        append(code.substring(i, end))
                    }
                    i = end
                }
                // Block comments: /* ... */
                ch == '/' && i + 1 < len && code[i + 1] == '*' -> {
                    val end = code.indexOf("*/", i + 2).let { if (it == -1) len else it + 2 }
                    withStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic)) {
                        append(code.substring(i, end))
                    }
                    i = end
                }
                // Strings: "..." or '...'
                ch == '"' || ch == '\'' -> {
                    var j = i + 1
                    while (j < len && code[j] != ch && code[j] != '\n') {
                        if (code[j] == '\\' && j + 1 < len) j += 2 else j++
                    }
                    val end = if (j < len && code[j] == ch) j + 1 else j
                    withStyle(SpanStyle(color = stringColor)) {
                        append(code.substring(i, end))
                    }
                    i = end
                }
                // Identifiers / keywords
                ch.isLetter() || ch == '_' -> {
                    var j = i + 1
                    while (j < len && (code[j].isLetterOrDigit() || code[j] == '_')) j++
                    val word = code.substring(i, j)
                    if (word in CODE_KEYWORDS) {
                        withStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.Medium)) {
                            append(word)
                        }
                    } else {
                        withStyle(SpanStyle(color = textColor)) {
                            append(word)
                        }
                    }
                    i = j
                }
                else -> {
                    append(ch)
                    i++
                }
            }
        }
    }
}
