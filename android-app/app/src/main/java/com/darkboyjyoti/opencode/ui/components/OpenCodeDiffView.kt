package com.darkboyjyoti.opencode.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ColorScheme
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkboyjyoti.opencode.data.FileDiffInfo
import com.darkboyjyoti.opencode.ui.theme.CoralError
import com.darkboyjyoti.opencode.ui.theme.EmeraldOk
import com.darkboyjyoti.opencode.ui.theme.MonoFontFamily
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class DiffViewMode {
    UNIFIED,
    SPLIT,
}

enum class DiffLineKind {
    CONTEXT,
    ADDED,
    REMOVED,
}

sealed interface DiffRow {
    data class HunkHeader(
        val oldStart: Int,
        val oldCount: Int,
        val newStart: Int,
        val newCount: Int,
        val section: String,
    ) : DiffRow

    data class CodeLine(
        val kind: DiffLineKind,
        val oldLine: Int?,
        val newLine: Int?,
        val text: String,
        val emphasisRanges: List<IntRange> = emptyList(),
    ) : DiffRow

    data class Notice(val text: String) : DiffRow
}

data class ParsedFileDiff(
    val rows: List<DiffRow>,
    val additions: Int,
    val deletions: Int,
    val maxLineNumber: Int,
)

private val HUNK_HEADER_REGEX = Regex("""^@@\s+-(\d+)(?:,(\d+))?\s+\+(\d+)(?:,(\d+))?\s+@@(.*)$""")
private val WORD_TOKEN_REGEX = Regex("""\w+|\s+|[^\w\s]""")

private val DIFF_KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "enum", "sealed", "data", "override",
    "private", "public", "protected", "internal", "open", "abstract", "companion", "suspend",
    "inline", "return", "if", "else", "when", "for", "while", "do", "try", "catch", "finally",
    "throw", "import", "package", "true", "false", "null", "this", "super", "is", "in", "as",
    "function", "const", "let", "export", "default", "async", "await", "new", "typeof", "void",
    "def", "from", "elif", "pass", "lambda", "with", "yield", "None", "True", "False", "self",
    "fn", "mut", "pub", "struct", "impl", "trait", "match", "use", "mod", "crate", "where",
    "type", "switch", "case", "break", "continue", "select", "go", "defer", "chan", "range",
    "static", "final", "extends", "implements", "throws", "boolean", "int", "long", "float",
    "double", "char", "byte", "short", "string", "number", "any", "never", "unknown",
)

fun parseFileDiff(diff: FileDiffInfo): ParsedFileDiff {
    val patch = diff.patch.orEmpty()
    if (patch.isNotBlank()) {
        return parseUnifiedPatch(patch, diff.additions, diff.deletions)
    }
    if (diff.before != null || diff.after != null) {
        return synthesizeDiffFromBeforeAfter(diff.before, diff.after, diff.additions, diff.deletions)
    }
    return ParsedFileDiff(emptyList(), diff.additions, diff.deletions, 0)
}

private fun parseUnifiedPatch(
    patch: String,
    reportedAdditions: Int,
    reportedDeletions: Int,
): ParsedFileDiff {
    val rawRows = mutableListOf<DiffRow>()
    var oldLine = 1
    var newLine = 1
    var seenHunk = false
    var adds = 0
    var dels = 0
    var maxLine = 0

    for (raw in patch.lineSequence()) {
        val hunkMatch = HUNK_HEADER_REGEX.matchEntire(raw)
        if (hunkMatch != null) {
            val oStart = hunkMatch.groupValues[1].toIntOrNull() ?: 1
            val oCount = hunkMatch.groupValues[2].toIntOrNull() ?: 1
            val nStart = hunkMatch.groupValues[3].toIntOrNull() ?: 1
            val nCount = hunkMatch.groupValues[4].toIntOrNull() ?: 1
            val section = hunkMatch.groupValues[5].trim()
            oldLine = oStart
            newLine = nStart
            seenHunk = true
            rawRows.add(DiffRow.HunkHeader(oStart, oCount, nStart, nCount, section))
            continue
        }

        if (!seenHunk) {
            // Skip standard git diff metadata lines before first hunk
            if (raw.startsWith("diff --git") ||
                raw.startsWith("index ") ||
                raw.startsWith("--- ") ||
                raw.startsWith("+++ ") ||
                raw.startsWith("new file mode") ||
                raw.startsWith("deleted file mode") ||
                raw.startsWith("old mode") ||
                raw.startsWith("new mode") ||
                raw.startsWith("similarity index") ||
                raw.startsWith("rename from") ||
                raw.startsWith("rename to") ||
                raw.startsWith("Binary files")
            ) {
                if (raw.startsWith("Binary files")) {
                    rawRows.add(DiffRow.Notice(raw))
                }
                continue
            }
        }

        when {
            raw.startsWith("+") && !(raw.startsWith("+++") && !seenHunk) -> {
                adds++
                val ln = newLine++
                if (ln > maxLine) maxLine = ln
                rawRows.add(DiffRow.CodeLine(DiffLineKind.ADDED, null, ln, raw.drop(1)))
            }
            raw.startsWith("-") && !(raw.startsWith("---") && !seenHunk) -> {
                dels++
                val ln = oldLine++
                if (ln > maxLine) maxLine = ln
                rawRows.add(DiffRow.CodeLine(DiffLineKind.REMOVED, ln, null, raw.drop(1)))
            }
            raw.startsWith("\\") -> {
                rawRows.add(DiffRow.Notice(raw.removePrefix("\\").trim()))
            }
            raw.startsWith(" ") -> {
                val oLn = oldLine++
                val nLn = newLine++
                maxLine = max(maxLine, max(oLn, nLn))
                rawRows.add(DiffRow.CodeLine(DiffLineKind.CONTEXT, oLn, nLn, raw.drop(1)))
            }
            seenHunk && raw.isEmpty() -> {
                val oLn = oldLine++
                val nLn = newLine++
                maxLine = max(maxLine, max(oLn, nLn))
                rawRows.add(DiffRow.CodeLine(DiffLineKind.CONTEXT, oLn, nLn, ""))
            }
        }
    }

    val enriched = applyIntralineHighlights(rawRows)
    return ParsedFileDiff(
        rows = enriched,
        additions = if (reportedAdditions > 0) reportedAdditions else adds,
        deletions = if (reportedDeletions > 0) reportedDeletions else dels,
        maxLineNumber = maxLine,
    )
}

private fun synthesizeDiffFromBeforeAfter(
    before: String?,
    after: String?,
    reportedAdditions: Int,
    reportedDeletions: Int,
): ParsedFileDiff {
    val oldLines = if (before.isNullOrEmpty()) emptyList() else before.lines()
    val newLines = if (after.isNullOrEmpty()) emptyList() else after.lines()
    val rows = mutableListOf<DiffRow>()

    if (oldLines.isEmpty() && newLines.isNotEmpty()) {
        rows.add(DiffRow.HunkHeader(0, 0, 1, newLines.size, "New file"))
        newLines.forEachIndexed { i, text ->
            rows.add(DiffRow.CodeLine(DiffLineKind.ADDED, null, i + 1, text))
        }
        return ParsedFileDiff(
            rows = rows,
            additions = if (reportedAdditions > 0) reportedAdditions else newLines.size,
            deletions = reportedDeletions,
            maxLineNumber = newLines.size,
        )
    }

    if (newLines.isEmpty() && oldLines.isNotEmpty()) {
        rows.add(DiffRow.HunkHeader(1, oldLines.size, 0, 0, "Deleted file"))
        oldLines.forEachIndexed { i, text ->
            rows.add(DiffRow.CodeLine(DiffLineKind.REMOVED, i + 1, null, text))
        }
        return ParsedFileDiff(
            rows = rows,
            additions = reportedAdditions,
            deletions = if (reportedDeletions > 0) reportedDeletions else oldLines.size,
            maxLineNumber = oldLines.size,
        )
    }

    // Both before and after present: compute line diff (LCS for reasonable sizes, direct replace for huge snippets)
    val maxLcs = 400
    if (oldLines.size <= maxLcs && newLines.size <= maxLcs) {
        val m = oldLines.size
        val n = newLines.size
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (oldLines[i] == newLines[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    max(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }
        var i = 0
        var j = 0
        var adds = 0
        var dels = 0
        rows.add(DiffRow.HunkHeader(1, m, 1, n, ""))
        while (i < m && j < n) {
            when {
                oldLines[i] == newLines[j] -> {
                    rows.add(DiffRow.CodeLine(DiffLineKind.CONTEXT, i + 1, j + 1, oldLines[i]))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    dels++
                    rows.add(DiffRow.CodeLine(DiffLineKind.REMOVED, i + 1, null, oldLines[i]))
                    i++
                }
                else -> {
                    adds++
                    rows.add(DiffRow.CodeLine(DiffLineKind.ADDED, null, j + 1, newLines[j]))
                    j++
                }
            }
        }
        while (i < m) {
            dels++
            rows.add(DiffRow.CodeLine(DiffLineKind.REMOVED, i + 1, null, oldLines[i]))
            i++
        }
        while (j < n) {
            adds++
            rows.add(DiffRow.CodeLine(DiffLineKind.ADDED, null, j + 1, newLines[j]))
            j++
        }
        return ParsedFileDiff(
            rows = applyIntralineHighlights(rows),
            additions = if (reportedAdditions > 0) reportedAdditions else adds,
            deletions = if (reportedDeletions > 0) reportedDeletions else dels,
            maxLineNumber = max(m, n),
        )
    }

    // Large fallback: show removed then added
    rows.add(DiffRow.HunkHeader(1, oldLines.size, 1, newLines.size, ""))
    oldLines.forEachIndexed { idx, line ->
        rows.add(DiffRow.CodeLine(DiffLineKind.REMOVED, idx + 1, null, line))
    }
    newLines.forEachIndexed { idx, line ->
        rows.add(DiffRow.CodeLine(DiffLineKind.ADDED, null, idx + 1, line))
    }
    return ParsedFileDiff(
        rows = rows,
        additions = if (reportedAdditions > 0) reportedAdditions else newLines.size,
        deletions = if (reportedDeletions > 0) reportedDeletions else oldLines.size,
        maxLineNumber = max(oldLines.size, newLines.size),
    )
}

private fun applyIntralineHighlights(rows: List<DiffRow>): List<DiffRow> {
    val out = rows.toMutableList()
    var i = 0
    while (i < out.size) {
        val r = out[i]
        if (r is DiffRow.CodeLine && r.kind == DiffLineKind.REMOVED) {
            val remStart = i
            while (i < out.size && (out[i] as? DiffRow.CodeLine)?.kind == DiffLineKind.REMOVED) {
                i++
            }
            val addStart = i
            while (i < out.size && (out[i] as? DiffRow.CodeLine)?.kind == DiffLineKind.ADDED) {
                i++
            }
            val remCount = addStart - remStart
            val addCount = i - addStart
            val pairCount = min(remCount, addCount)
            if (pairCount > 0) {
                for (k in 0 until pairCount) {
                    val remRow = out[remStart + k] as DiffRow.CodeLine
                    val addRow = out[addStart + k] as DiffRow.CodeLine
                    val (remRanges, addRanges) = computeWordDiffRanges(remRow.text, addRow.text)
                    if (remRanges.isNotEmpty() || addRanges.isNotEmpty()) {
                        out[remStart + k] = remRow.copy(emphasisRanges = remRanges)
                        out[addStart + k] = addRow.copy(emphasisRanges = addRanges)
                    }
                }
            }
        } else {
            i++
        }
    }
    return out
}

private data class WordTok(val text: String, val start: Int, val endExclusive: Int)

private fun tokenizeWords(line: String): List<WordTok> {
    val list = mutableListOf<WordTok>()
    for (m in WORD_TOKEN_REGEX.findAll(line)) {
        list.add(WordTok(m.value, m.range.first, m.range.last + 1))
    }
    return list
}

private fun computeWordDiffRanges(oldText: String, newText: String): Pair<List<IntRange>, List<IntRange>> {
    if (oldText == newText || oldText.isBlank() || newText.isBlank()) return emptyList<IntRange>() to emptyList()
    val a = tokenizeWords(oldText)
    val b = tokenizeWords(newText)
    // Skip very long minified lines to keep UI instant
    if (a.size > 160 || b.size > 160) return emptyList<IntRange>() to emptyList()

    val m = a.size
    val n = b.size
    val dp = Array(m + 1) { IntArray(n + 1) }
    for (i in m - 1 downTo 0) {
        for (j in n - 1 downTo 0) {
            dp[i][j] = if (a[i].text == b[j].text) {
                dp[i + 1][j + 1] + 1
            } else {
                max(dp[i + 1][j], dp[i][j + 1])
            }
        }
    }

    val lcsLen = dp[0][0]
    val maxTokens = max(m, n)
    // Only show word-level highlight if lines share at least ~25% tokens
    if (maxTokens == 0 || lcsLen.toFloat() / maxTokens.toFloat() < 0.25f) {
        return emptyList<IntRange>() to emptyList()
    }

    val remRanges = mutableListOf<IntRange>()
    val addRanges = mutableListOf<IntRange>()
    var i = 0
    var j = 0
    while (i < m && j < n) {
        when {
            a[i].text == b[j].text -> {
                i++
                j++
            }
            dp[i + 1][j] >= dp[i][j + 1] -> {
                mergeRange(remRanges, a[i].start until a[i].endExclusive)
                i++
            }
            else -> {
                mergeRange(addRanges, b[j].start until b[j].endExclusive)
                j++
            }
        }
    }
    while (i < m) {
        mergeRange(remRanges, a[i].start until a[i].endExclusive)
        i++
    }
    while (j < n) {
        mergeRange(addRanges, b[j].start until b[j].endExclusive)
        j++
    }
    return remRanges to addRanges
}

private fun mergeRange(list: MutableList<IntRange>, range: IntRange) {
    if (range.isEmpty()) return
    val last = list.lastOrNull()
    if (last != null && last.last + 1 >= range.first) {
        list[list.lastIndex] = last.first..max(last.last, range.last)
    } else {
        list.add(range)
    }
}

private fun highlightDiffCodeLine(
    line: String,
    emphasisRanges: List<IntRange>,
    emphasisBg: Color,
    colors: ColorScheme,
): AnnotatedString {
    if (line.isEmpty()) return AnnotatedString(" ")
    val keywordColor = colors.primary
    val stringColor = colors.tertiary
    val commentColor = colors.onSurfaceVariant.copy(alpha = 0.78f)
    val numberColor = colors.secondary
    val baseColor = colors.onSurface

    return buildAnnotatedString {
        append(line)
        addStyle(SpanStyle(color = baseColor), 0, line.length)

        // Lightweight syntax coloring (kept fast per line)
        if (line.length <= 400) {
            var i = 0
            val len = line.length
            while (i < len) {
                val c = line[i]
                // Line comments // or #
                if ((c == '/' && i + 1 < len && line[i + 1] == '/') ||
                    (c == '#' && (i == 0 || line[i - 1].isWhitespace()))
                ) {
                    addStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic), i, len)
                    break
                }
                // Block comment /* ... */
                if (c == '/' && i + 1 < len && line[i + 1] == '*') {
                    val end = line.indexOf("*/", i + 2).let { if (it < 0) len else it + 2 }
                    addStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic), i, end)
                    i = end
                    continue
                }
                // Strings "...", '...', `...`
                if (c == '"' || c == '\'' || c == '`') {
                    val start = i
                    i++
                    while (i < len && line[i] != c) {
                        if (line[i] == '\\' && i + 1 < len) i++
                        i++
                    }
                    if (i < len) i++
                    addStyle(SpanStyle(color = stringColor), start, i)
                    continue
                }
                // Annotations @Something
                if (c == '@' && i + 1 < len && line[i + 1].isLetter()) {
                    val start = i
                    i++
                    while (i < len && (line[i].isLetterOrDigit() || line[i] == '_')) i++
                    addStyle(SpanStyle(color = numberColor, fontWeight = FontWeight.Medium), start, i)
                    continue
                }
                // Numbers
                if (c.isDigit() && (i == 0 || !line[i - 1].isLetterOrDigit())) {
                    val start = i
                    while (i < len && (line[i].isLetterOrDigit() || line[i] == '.' || line[i] == '_')) i++
                    addStyle(SpanStyle(color = numberColor), start, i)
                    continue
                }
                // Identifiers / keywords
                if (c.isLetter() || c == '_') {
                    val start = i
                    while (i < len && (line[i].isLetterOrDigit() || line[i] == '_')) i++
                    val word = line.substring(start, i)
                    if (word in DIFF_KEYWORDS) {
                        addStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.Medium), start, i)
                    }
                    continue
                }
                i++
            }
        }

        // Overlay intraline word-level diff background spans
        for (r in emphasisRanges) {
            val s = r.first.coerceIn(0, line.length)
            val e = (r.last + 1).coerceIn(s, line.length)
            if (e > s) {
                addStyle(SpanStyle(background = emphasisBg), s, e)
            }
        }
    }
}

@Composable
fun DiffStatBar(
    additions: Int,
    deletions: Int,
    modifier: Modifier = Modifier,
) {
    val total = additions + deletions
    if (total <= 0) return
    val blocks = 5
    val addBlocks = when {
        additions == 0 -> 0
        deletions == 0 -> blocks
        else -> ((additions.toFloat() / total.toFloat()) * blocks).roundToInt().coerceIn(1, blocks - 1)
    }
    val delBlocks = blocks - addBlocks
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(addBlocks) {
            Box(
                modifier = Modifier
                    .size(width = 5.dp, height = 7.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(EmeraldOk),
            )
        }
        repeat(delBlocks) {
            Box(
                modifier = Modifier
                    .size(width = 5.dp, height = 7.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(CoralError),
            )
        }
    }
}

@Composable
fun OpenCodeDiffView(
    diff: FileDiffInfo,
    viewMode: DiffViewMode = DiffViewMode.UNIFIED,
    initialMaxRows: Int = 250,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val parsed = remember(diff.patch, diff.before, diff.after, diff.additions, diff.deletions) {
        parseFileDiff(diff)
    }
    var showAll by remember(diff.patch, diff.before, diff.after) { mutableStateOf(false) }

    if (parsed.rows.isEmpty()) {
        Text(
            text = "Binary or empty diff",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = colors.onSurfaceVariant,
            modifier = modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
        return
    }

    val gutterDigits = remember(parsed.maxLineNumber) {
        max(2, parsed.maxLineNumber.toString().length)
    }
    val gutterColWidth = remember(gutterDigits) { (gutterDigits * 7 + 10).dp }

    val visibleRows = if (showAll || parsed.rows.size <= initialMaxRows) {
        parsed.rows
    } else {
        parsed.rows.take(initialMaxRows)
    }
    val remaining = parsed.rows.size - visibleRows.size

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background),
    ) {
        when (viewMode) {
            DiffViewMode.UNIFIED -> UnifiedDiffBody(
                rows = visibleRows,
                gutterColWidth = gutterColWidth,
                colors = colors,
            )
            DiffViewMode.SPLIT -> SplitDiffBody(
                rows = visibleRows,
                gutterColWidth = gutterColWidth,
                colors = colors,
            )
        }

        if (remaining > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceVariant.copy(alpha = 0.65f))
                    .clickable { showAll = true }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Show remaining $remaining lines",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                )
            }
        }
    }
}

@Composable
private fun UnifiedDiffBody(
    rows: List<DiffRow>,
    gutterColWidth: androidx.compose.ui.unit.Dp,
    colors: ColorScheme,
) {
    val addRowBg = EmeraldOk.copy(alpha = 0.11f)
    val addGutterBg = EmeraldOk.copy(alpha = 0.20f)
    val addWordBg = EmeraldOk.copy(alpha = 0.34f)
    val delRowBg = CoralError.copy(alpha = 0.11f)
    val delGutterBg = CoralError.copy(alpha = 0.20f)
    val delWordBg = CoralError.copy(alpha = 0.34f)
    val hunkBg = colors.primary.copy(alpha = 0.09f)
    val gutterDivider = colors.outline.copy(alpha = 0.35f)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val viewportWidth = maxWidth
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            SelectionContainer {
                Column(
                    modifier = Modifier
                        .width(IntrinsicSize.Max)
                        .defaultMinSize(minWidth = viewportWidth)
                        .padding(vertical = 4.dp),
                ) {
                    rows.forEach { row ->
                        when (row) {
                            is DiffRow.HunkHeader -> {
                                val rangeLabel = buildString {
                                    append("@@ -${row.oldStart},${row.oldCount} +${row.newStart},${row.newCount} @@")
                                    if (row.section.isNotBlank()) {
                                        append("  ")
                                        append(row.section)
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(hunkBg)
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = rangeLabel,
                                        softWrap = false,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = colors.primary.copy(alpha = 0.90f),
                                    )
                                }
                            }
                            is DiffRow.Notice -> {
                                Text(
                                    text = row.text,
                                    softWrap = false,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.5.sp,
                                        fontStyle = FontStyle.Italic,
                                    ),
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 2.dp),
                                )
                            }
                            is DiffRow.CodeLine -> {
                                val rowBg = when (row.kind) {
                                    DiffLineKind.ADDED -> addRowBg
                                    DiffLineKind.REMOVED -> delRowBg
                                    DiffLineKind.CONTEXT -> Color.Transparent
                                }
                                val gutterBg = when (row.kind) {
                                    DiffLineKind.ADDED -> addGutterBg
                                    DiffLineKind.REMOVED -> delGutterBg
                                    DiffLineKind.CONTEXT -> colors.surfaceVariant.copy(alpha = 0.28f)
                                }
                                val signChar = when (row.kind) {
                                    DiffLineKind.ADDED -> "+"
                                    DiffLineKind.REMOVED -> "-"
                                    DiffLineKind.CONTEXT -> " "
                                }
                                val signColor = when (row.kind) {
                                    DiffLineKind.ADDED -> EmeraldOk
                                    DiffLineKind.REMOVED -> CoralError
                                    DiffLineKind.CONTEXT -> colors.onSurfaceVariant.copy(alpha = 0.45f)
                                }
                                val wordBg = when (row.kind) {
                                    DiffLineKind.ADDED -> addWordBg
                                    DiffLineKind.REMOVED -> delWordBg
                                    DiffLineKind.CONTEXT -> Color.Transparent
                                }
                                val highlighted = remember(row.text, row.emphasisRanges, wordBg, colors) {
                                    highlightDiffCodeLine(row.text, row.emphasisRanges, wordBg, colors)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(rowBg),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    // Old line number
                                    Text(
                                        text = row.oldLine?.toString().orEmpty(),
                                        softWrap = false,
                                        textAlign = TextAlign.End,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.sp,
                                            lineHeight = 17.sp,
                                        ),
                                        color = colors.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier
                                            .width(gutterColWidth)
                                            .background(gutterBg)
                                            .padding(end = 5.dp, top = 1.dp, bottom = 1.dp),
                                    )
                                    // New line number
                                    Text(
                                        text = row.newLine?.toString().orEmpty(),
                                        softWrap = false,
                                        textAlign = TextAlign.End,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.sp,
                                            lineHeight = 17.sp,
                                        ),
                                        color = colors.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier
                                            .width(gutterColWidth)
                                            .background(gutterBg)
                                            .padding(end = 6.dp, top = 1.dp, bottom = 1.dp),
                                    )
                                    // Subtle gutter separator
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(18.dp)
                                            .background(gutterDivider),
                                    )
                                    // +/- sign column
                                    Text(
                                        text = signChar,
                                        softWrap = false,
                                        textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = 11.5.sp,
                                            lineHeight = 17.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = signColor,
                                        modifier = Modifier
                                            .width(18.dp)
                                            .padding(vertical = 1.dp),
                                    )
                                    // Syntax-highlighted code line
                                    Text(
                                        text = highlighted,
                                        softWrap = false,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = 11.5.sp,
                                            lineHeight = 17.sp,
                                        ),
                                        modifier = Modifier.padding(end = 14.dp, top = 1.dp, bottom = 1.dp),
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

private sealed interface SplitEntry {
    data class Hunk(val header: DiffRow.HunkHeader) : SplitEntry
    data class Notice(val text: String) : SplitEntry
    data class PairRow(val left: DiffRow.CodeLine?, val right: DiffRow.CodeLine?) : SplitEntry
}

private fun buildSplitEntries(rows: List<DiffRow>): List<SplitEntry> {
    val result = mutableListOf<SplitEntry>()
    var i = 0
    while (i < rows.size) {
        when (val row = rows[i]) {
            is DiffRow.HunkHeader -> {
                result.add(SplitEntry.Hunk(row))
                i++
            }
            is DiffRow.Notice -> {
                result.add(SplitEntry.Notice(row.text))
                i++
            }
            is DiffRow.CodeLine -> when (row.kind) {
                DiffLineKind.CONTEXT -> {
                    result.add(SplitEntry.PairRow(row, row))
                    i++
                }
                DiffLineKind.REMOVED -> {
                    val rems = mutableListOf<DiffRow.CodeLine>()
                    while (i < rows.size && (rows[i] as? DiffRow.CodeLine)?.kind == DiffLineKind.REMOVED) {
                        rems.add(rows[i] as DiffRow.CodeLine)
                        i++
                    }
                    val adds = mutableListOf<DiffRow.CodeLine>()
                    while (i < rows.size && (rows[i] as? DiffRow.CodeLine)?.kind == DiffLineKind.ADDED) {
                        adds.add(rows[i] as DiffRow.CodeLine)
                        i++
                    }
                    val count = max(rems.size, adds.size)
                    for (k in 0 until count) {
                        result.add(SplitEntry.PairRow(rems.getOrNull(k), adds.getOrNull(k)))
                    }
                }
                DiffLineKind.ADDED -> {
                    result.add(SplitEntry.PairRow(null, row))
                    i++
                }
            }
        }
    }
    return result
}

@Composable
private fun SplitDiffBody(
    rows: List<DiffRow>,
    gutterColWidth: androidx.compose.ui.unit.Dp,
    colors: ColorScheme,
) {
    val entries = remember(rows) { buildSplitEntries(rows) }
    val addRowBg = EmeraldOk.copy(alpha = 0.11f)
    val addWordBg = EmeraldOk.copy(alpha = 0.34f)
    val delRowBg = CoralError.copy(alpha = 0.11f)
    val delWordBg = CoralError.copy(alpha = 0.34f)
    val emptySlotBg = colors.surfaceVariant.copy(alpha = 0.25f)
    val hunkBg = colors.primary.copy(alpha = 0.09f)
    val dividerColor = colors.outline.copy(alpha = 0.45f)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val paneWidth = maxOf(220.dp, (maxWidth - 1.dp) / 2)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            SelectionContainer {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    entries.forEach { entry ->
                        when (entry) {
                            is SplitEntry.Hunk -> {
                                val h = entry.header
                                val label = buildString {
                                    append("@@ -${h.oldStart},${h.oldCount} +${h.newStart},${h.newCount} @@")
                                    if (h.section.isNotBlank()) append("  ${h.section}")
                                }
                                Row(
                                    modifier = Modifier
                                        .width(paneWidth * 2 + 1.dp)
                                        .background(hunkBg)
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = label,
                                        softWrap = false,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = colors.primary.copy(alpha = 0.90f),
                                    )
                                }
                            }
                            is SplitEntry.Notice -> {
                                Text(
                                    text = entry.text,
                                    softWrap = false,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.5.sp,
                                        fontStyle = FontStyle.Italic,
                                    ),
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier
                                        .width(paneWidth * 2 + 1.dp)
                                        .padding(horizontal = 12.dp, vertical = 2.dp),
                                )
                            }
                            is SplitEntry.PairRow -> {
                                Row(
                                    modifier = Modifier
                                        .width(paneWidth * 2 + 1.dp)
                                        .height(IntrinsicSize.Min),
                                ) {
                                    SplitPaneCell(
                                        line = entry.left,
                                        isLeft = true,
                                        gutterColWidth = gutterColWidth,
                                        paneWidth = paneWidth,
                                        rowBg = when {
                                            entry.left == null -> emptySlotBg
                                            entry.left.kind == DiffLineKind.REMOVED -> delRowBg
                                            else -> Color.Transparent
                                        },
                                        wordBg = if (entry.left?.kind == DiffLineKind.REMOVED) delWordBg else Color.Transparent,
                                        colors = colors,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(18.dp)
                                            .background(dividerColor),
                                    )
                                    SplitPaneCell(
                                        line = entry.right,
                                        isLeft = false,
                                        gutterColWidth = gutterColWidth,
                                        paneWidth = paneWidth,
                                        rowBg = when {
                                            entry.right == null -> emptySlotBg
                                            entry.right.kind == DiffLineKind.ADDED -> addRowBg
                                            else -> Color.Transparent
                                        },
                                        wordBg = if (entry.right?.kind == DiffLineKind.ADDED) addWordBg else Color.Transparent,
                                        colors = colors,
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
private fun SplitPaneCell(
    line: DiffRow.CodeLine?,
    isLeft: Boolean,
    gutterColWidth: androidx.compose.ui.unit.Dp,
    paneWidth: androidx.compose.ui.unit.Dp,
    rowBg: Color,
    wordBg: Color,
    colors: ColorScheme,
) {
    Row(
        modifier = Modifier
            .width(paneWidth)
            .background(rowBg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ln = if (isLeft) line?.oldLine else line?.newLine
        Text(
            text = ln?.toString().orEmpty(),
            softWrap = false,
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                lineHeight = 17.sp,
            ),
            color = colors.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier
                .width(gutterColWidth)
                .padding(end = 5.dp, top = 1.dp, bottom = 1.dp),
        )
        if (line != null) {
            val highlighted = remember(line.text, line.emphasisRanges, wordBg, colors) {
                highlightDiffCodeLine(line.text, line.emphasisRanges, wordBg, colors)
            }
            Text(
                text = highlighted,
                softWrap = false,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                ),
                modifier = Modifier.padding(start = 4.dp, end = 8.dp, top = 1.dp, bottom = 1.dp),
            )
        } else {
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}
