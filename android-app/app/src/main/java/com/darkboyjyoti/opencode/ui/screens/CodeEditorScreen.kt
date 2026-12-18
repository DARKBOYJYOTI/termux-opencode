package com.darkboyjyoti.opencode.ui.screens

import android.graphics.Typeface
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.darkboyjyoti.opencode.ui.AppUiState
import com.darkboyjyoti.opencode.ui.MainViewModel
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.lang.EmptyLanguage
import io.github.rosemoe.sora.lang.analysis.AnalyzeManager
import io.github.rosemoe.sora.lang.analysis.SimpleAnalyzeManager
import io.github.rosemoe.sora.lang.styling.MappedSpans
import io.github.rosemoe.sora.lang.styling.Styles
import io.github.rosemoe.sora.lang.styling.TextStyle
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.EditorSearcher
import io.github.rosemoe.sora.widget.SelectionMovement
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Visibility
import com.darkboyjyoti.opencode.ui.components.MarkdownText
import io.github.rosemoe.sora.lang.diagnostic.DiagnosticRegion
import io.github.rosemoe.sora.lang.diagnostic.DiagnosticsContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


internal fun shortenHomePath(path: String): String {
    val p = path.trim()
    if (p.isBlank()) return "(server default)"
    return when {
        p == "/data/data/com.termux/files/home" -> "~"
        p.startsWith("/data/data/com.termux/files/home/") -> "~" + p.removePrefix("/data/data/com.termux/files/home")
        p == "/root" -> "~"
        p.startsWith("/root/") -> "~" + p.removePrefix("/root")
        else -> {
            val m = Regex("^/home/[^/]+(/.*)?$").find(p)
            if (m != null) "~" + (m.groupValues[1]) else p
        }
    }
}

private val CODING_SYMBOLS = listOf(
    "{" to "{",
    "}" to "}",
    "(" to "(",
    ")" to ")",
    "[" to "[",
    "]" to "]",
    "<" to "<",
    ">" to ">",
    "=" to "=",
    "\"" to "\"",
    "'" to "'",
    ";" to ";",
    ":" to ":",
    "/" to "/",
    "\\" to "\\",
)

// ── Lightweight Universal Syntax Highlighter for Sora Editor ────────────────

private enum class SyntaxProfile {
    C_LIKE,     // Kotlin, Java, JS, TS, C, C++, C#, Go, Rust, Dart, Swift, PHP, CSS
    HASH_SCRIPT,// Python, Bash, Shell, Ruby, YAML, TOML, Dockerfile, Makefile, .env, INI
    MARKUP,     // HTML, XML, SVG, JSX-like tags
    JSON,       // JSON, JSONC
    SQL,        // SQL
    MARKDOWN,   // MD, MDX
    PLAIN,
}

private fun detectSyntaxProfile(fileName: String, firstLine: String): SyntaxProfile {
    val lower = fileName.lowercase()
    val ext = lower.substringAfterLast('.', "")
    return when {
        ext in setOf("json", "jsonc", "json5") -> SyntaxProfile.JSON
        ext in setOf("html", "htm", "xml", "svg", "xhtml", "plist", "xaml", "vue") -> SyntaxProfile.MARKUP
        ext in setOf("md", "markdown", "mdx") -> SyntaxProfile.MARKDOWN
        ext in setOf("sql") -> SyntaxProfile.SQL
        ext in setOf(
            "py", "pyw", "sh", "bash", "zsh", "fish", "rb", "pl", "yml", "yaml",
            "toml", "ini", "cfg", "conf", "properties", "env", "mk", "cmake", "dockerfile", "gitignore",
        ) || lower in setOf("makefile", "dockerfile", ".env", ".bashrc", ".zshrc", ".profile", ".gitignore", "gradlew") ->
            SyntaxProfile.HASH_SCRIPT
        ext in setOf(
            "kt", "kts", "java", "js", "mjs", "cjs", "jsx", "ts", "tsx",
            "c", "h", "cpp", "cc", "cxx", "hpp", "cs", "go", "rs", "swift",
            "dart", "php", "scala", "groovy", "gradle", "css", "scss", "less", "proto",
        ) -> SyntaxProfile.C_LIKE
        firstLine.startsWith("#!") -> {
            val sb = firstLine.lowercase()
            if (sb.contains("node") || sb.contains("deno") || sb.contains("bun")) SyntaxProfile.C_LIKE
            else SyntaxProfile.HASH_SCRIPT
        }
        else -> SyntaxProfile.C_LIKE
    }
}

private val UNIVERSAL_KEYWORDS = setOf(
    // Common control & declarations
    "if", "else", "elif", "for", "while", "do", "switch", "case", "default", "when",
    "break", "continue", "return", "yield", "throw", "throws", "try", "catch", "finally", "except", "raise",
    "class", "interface", "object", "struct", "enum", "trait", "impl", "type", "typealias", "record", "sealed",
    "fun", "function", "def", "fn", "sub", "proc", "async", "await", "suspend", "inline", "operator", "infix",
    "val", "var", "let", "const", "final", "static", "mut", "auto", "extern", "register", "volatile",
    "public", "private", "protected", "internal", "open", "abstract", "override", "companion", "data",
    "import", "export", "from", "as", "package", "module", "namespace", "using", "include", "require",
    "new", "this", "super", "self", "typeof", "instanceof", "sizeof", "is", "in", "not", "and", "or", "with",
    "pass", "lambda", "global", "nonlocal", "del", "assert", "match", "where", "extends", "implements",
    "void", "int", "long", "short", "byte", "float", "double", "char", "boolean", "bool", "string", "any",
    "pub", "mod", "use", "crate", "ref", "move", "loop", "defer", "go", "chan", "select", "func", "range",
    "then", "fi", "esac", "done", "local", "echo", "exit", "set", "unset", "source",
)

private val SQL_KEYWORDS = setOf(
    "select", "from", "where", "insert", "into", "values", "update", "set", "delete", "create", "table",
    "drop", "alter", "index", "join", "inner", "left", "right", "outer", "on", "group", "by", "order",
    "asc", "desc", "limit", "offset", "having", "distinct", "as", "and", "or", "not", "null", "is",
    "in", "between", "like", "union", "all", "exists", "case", "when", "then", "else", "end", "primary",
    "key", "foreign", "references", "constraint", "default", "unique", "begin", "commit", "rollback",
)

private val LITERAL_CONSTANTS = setOf(
    "true", "false", "null", "nil", "none", "None", "True", "False", "undefined", "NaN", "Infinity",
)

private class UniversalCodeLanguage(private val fileName: String) : EmptyLanguage() {
    private val manager = UniversalAnalyzeManager(fileName)
    override fun getAnalyzeManager(): AnalyzeManager = manager
}

private class UniversalAnalyzeManager(private val fileName: String) : SimpleAnalyzeManager<Unit>() {
    override fun analyze(text: StringBuilder, delegate: Delegate<Unit>): Styles {
        val styles = Styles()
        val spans = MappedSpans.Builder()
        val lines = text.toString().split('\n')
        val firstLine = lines.firstOrNull().orEmpty().trim()
        val profile = detectSyntaxProfile(fileName, firstLine)

        val styleNormal = TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL)
        val styleKeyword = TextStyle.makeStyle(EditorColorScheme.KEYWORD, 0, true, false, false)
        val styleString = TextStyle.makeStyle(EditorColorScheme.LITERAL)
        val styleComment = TextStyle.makeStyle(EditorColorScheme.COMMENT, 0, false, true, false)
        val styleNumber = TextStyle.makeStyle(EditorColorScheme.IDENTIFIER_VAR)
        val styleFunc = TextStyle.makeStyle(EditorColorScheme.FUNCTION_NAME)
        val styleAnnotation = TextStyle.makeStyle(EditorColorScheme.ANNOTATION)
        val styleTag = TextStyle.makeStyle(EditorColorScheme.HTML_TAG)
        val styleAttr = TextStyle.makeStyle(EditorColorScheme.ATTRIBUTE_NAME)
        val styleType = TextStyle.makeStyle(EditorColorScheme.ATTRIBUTE_VALUE)
        val styleOp = TextStyle.makeStyle(EditorColorScheme.OPERATOR)

        var inBlockComment = false
        var inHtmlComment = false

        for (lineIdx in lines.indices) {
            if (delegate.isCancelled) break
            val line = lines[lineIdx]
            val n = line.length
            if (n == 0) {
                spans.addIfNeeded(lineIdx, 0, styleNormal)
                continue
            }

            // Markdown fast path
            if (profile == SyntaxProfile.MARKDOWN) {
                val trimmed = line.trimStart()
                when {
                    trimmed.startsWith("#") -> spans.addIfNeeded(lineIdx, 0, styleKeyword)
                    trimmed.startsWith("```") -> spans.addIfNeeded(lineIdx, 0, styleAnnotation)
                    trimmed.startsWith(">") -> spans.addIfNeeded(lineIdx, 0, styleComment)
                    trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                        val dashCol = line.indexOfFirst { it == '-' || it == '*' }
                        spans.addIfNeeded(lineIdx, 0, styleNormal)
                        if (dashCol >= 0) {
                            spans.addIfNeeded(lineIdx, dashCol, styleOp)
                            if (dashCol + 1 < n) spans.addIfNeeded(lineIdx, dashCol + 1, styleNormal)
                        }
                    }
                    else -> {
                        var i = 0
                        while (i < n) {
                            if (line[i] == '`') {
                                val end = line.indexOf('`', i + 1)
                                if (end > i) {
                                    spans.addIfNeeded(lineIdx, i, styleString)
                                    i = end + 1
                                    if (i < n) spans.addIfNeeded(lineIdx, i, styleNormal)
                                    continue
                                }
                            }
                            if (i == 0) spans.addIfNeeded(lineIdx, 0, styleNormal)
                            i++
                        }
                    }
                }
                continue
            }

            var i = 0
            while (i < n) {
                if (inBlockComment) {
                    spans.addIfNeeded(lineIdx, i, styleComment)
                    val endIdx = line.indexOf("*/", i)
                    if (endIdx >= 0) {
                        inBlockComment = false
                        i = endIdx + 2
                        if (i < n) spans.addIfNeeded(lineIdx, i, styleNormal)
                    } else {
                        i = n
                    }
                    continue
                }
                if (inHtmlComment) {
                    spans.addIfNeeded(lineIdx, i, styleComment)
                    val endIdx = line.indexOf("-->", i)
                    if (endIdx >= 0) {
                        inHtmlComment = false
                        i = endIdx + 3
                        if (i < n) spans.addIfNeeded(lineIdx, i, styleNormal)
                    } else {
                        i = n
                    }
                    continue
                }

                val c = line[i]
                val next = if (i + 1 < n) line[i + 1] else '\u0000'

                // Whitespace
                if (c == ' ' || c == '\t' || c == '\r') {
                    if (i == 0) spans.addIfNeeded(lineIdx, 0, styleNormal)
                    i++
                    continue
                }

                // HTML / XML comment
                if (profile == SyntaxProfile.MARKUP && c == '<' && line.startsWith("<!--", i)) {
                    spans.addIfNeeded(lineIdx, i, styleComment)
                    val endIdx = line.indexOf("-->", i + 4)
                    if (endIdx >= 0) {
                        i = endIdx + 3
                    } else {
                        inHtmlComment = true
                        i = n
                    }
                    continue
                }

                // C-style line comment //
                if ((profile == SyntaxProfile.C_LIKE || profile == SyntaxProfile.JSON) && c == '/' && next == '/') {
                    spans.addIfNeeded(lineIdx, i, styleComment)
                    i = n
                    continue
                }

                // C-style block comment /* ... */
                if ((profile == SyntaxProfile.C_LIKE || profile == SyntaxProfile.JSON) && c == '/' && next == '*') {
                    spans.addIfNeeded(lineIdx, i, styleComment)
                    val endIdx = line.indexOf("*/", i + 2)
                    if (endIdx >= 0) {
                        i = endIdx + 2
                    } else {
                        inBlockComment = true
                        i = n
                    }
                    continue
                }

                // Hash comment # (Python, Bash, YAML, TOML, etc.) or SQL -- comment
                if (profile == SyntaxProfile.HASH_SCRIPT && c == '#') {
                    spans.addIfNeeded(lineIdx, i, styleComment)
                    i = n
                    continue
                }
                if (profile == SyntaxProfile.SQL && c == '-' && next == '-') {
                    spans.addIfNeeded(lineIdx, i, styleComment)
                    i = n
                    continue
                }

                // C/C++ preprocessor (#include, #define)
                if (profile == SyntaxProfile.C_LIKE && c == '#' && line.substring(0, i).isBlank()) {
                    spans.addIfNeeded(lineIdx, i, styleAnnotation)
                    var j = i + 1
                    while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                    i = j
                    continue
                }

                // Strings: "...", '...', `...`
                if (c == '"' || c == '\'' || c == '`') {
                    val quote = c
                    var j = i + 1
                    while (j < n) {
                        if (line[j] == '\\' && j + 1 < n) {
                            j += 2
                        } else if (line[j] == quote) {
                            j++
                            break
                        } else {
                            j++
                        }
                    }
                    // In JSON, a quoted key followed by ':' gets attribute color
                    val isJsonKey = if (profile == SyntaxProfile.JSON && quote == '"') {
                        var k = j
                        while (k < n && line[k].isWhitespace()) k++
                        k < n && line[k] == ':'
                    } else false
                    spans.addIfNeeded(lineIdx, i, if (isJsonKey) styleAttr else styleString)
                    i = j
                    continue
                }

                // HTML/XML tag name (<tag or </tag)
                if (profile == SyntaxProfile.MARKUP && c == '<' && (next.isLetter() || next == '/' || next == '!')) {
                    spans.addIfNeeded(lineIdx, i, styleOp)
                    var j = i + 1
                    if (j < n && (line[j] == '/' || line[j] == '!')) j++
                    val tagStart = j
                    while (j < n && (line[j].isLetterOrDigit() || line[j] == '-' || line[j] == ':' || line[j] == '_')) j++
                    if (j > tagStart) {
                        spans.addIfNeeded(lineIdx, tagStart, styleTag)
                    }
                    i = j
                    continue
                }

                // Annotations / Decorators (@Composable, @override)
                if (c == '@' && (next.isLetter() || next == '_')) {
                    var j = i + 1
                    while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                    spans.addIfNeeded(lineIdx, i, styleAnnotation)
                    i = j
                    continue
                }

                // Numbers (0xFF, 3.14, 42)
                if (c.isDigit() || (c == '.' && next.isDigit())) {
                    var j = i + 1
                    while (j < n && (line[j].isLetterOrDigit() || line[j] == '.' || line[j] == '_')) j++
                    spans.addIfNeeded(lineIdx, i, styleNumber)
                    i = j
                    continue
                }

                // Identifiers / Keywords / Functions / Types / YAML-INI keys
                if (c.isLetter() || c == '_' || (profile == SyntaxProfile.HASH_SCRIPT && c == '$')) {
                    var j = i + 1
                    while (j < n && (line[j].isLetterOrDigit() || line[j] == '_' || (profile == SyntaxProfile.MARKUP && line[j] == '-'))) j++
                    val word = line.substring(i, j)
                    var look = j
                    while (look < n && line[look] == ' ') look++
                    val nextNonSpace = if (look < n) line[look] else '\u0000'

                    val tokenStyle = when {
                        profile == SyntaxProfile.HASH_SCRIPT && c == '$' -> styleNumber
                        profile == SyntaxProfile.SQL && word.lowercase() in SQL_KEYWORDS -> styleKeyword
                        word in LITERAL_CONSTANTS -> styleNumber
                        profile != SyntaxProfile.JSON && profile != SyntaxProfile.MARKUP && word in UNIVERSAL_KEYWORDS -> styleKeyword
                        profile == SyntaxProfile.HASH_SCRIPT && nextNonSpace == ':' && line.substring(0, i).isBlank() -> styleAttr
                        profile == SyntaxProfile.MARKUP && nextNonSpace == '=' -> styleAttr
                        nextNonSpace == '(' -> styleFunc
                        word.first().isUpperCase() && word.any { it.isLowerCase() } -> styleType
                        else -> styleNormal
                    }
                    spans.addIfNeeded(lineIdx, i, tokenStyle)
                    i = j
                    continue
                }

                // Operators & brackets
                if (c in "=+-*/%&|^!~<>?:;,.(){}[]") {
                    spans.addIfNeeded(lineIdx, i, styleOp)
                    i++
                    continue
                }

                spans.addIfNeeded(lineIdx, i, styleNormal)
                i++
            }
        }

        spans.determine(lines.size)
        spans.addNormalIfNull()
        styles.spans = spans.build()
        return styles
    }
}

private data class SyntaxIssue(
    val line: Int,      // 1-based line number
    val column: Int,    // 1-based column
    val startIndex: Int,
    val endIndex: Int,
    val message: String,
)

private fun isMarkdownFileName(fileName: String): Boolean {
    val ext = fileName.lowercase().substringAfterLast('.', "")
    return ext in setOf("md", "markdown", "mdx", "mkd")
}

private fun smartSymbolsFor(fileName: String): List<String> {
    val ext = fileName.lowercase().substringAfterLast('.', "")
    return when {
        ext in setOf("md", "markdown", "mdx", "mkd") -> listOf(
            "#", "`", "*", "-", "[", "]", "(", ")", "|", ">", "_", "~", ":", "/", "\"", "=", "!",
        )
        ext in setOf("json", "jsonc", "json5") -> listOf(
            "{", "}", "[", "]", "\"", ":", ",", "/", "\\", "-", "_", ".",
        )
        ext in setOf("html", "htm", "xml", "svg", "xhtml", "vue", "svelte") -> listOf(
            "<", ">", "/", "=", "\"", "'", "{", "}", "(", ")", "-", "_", ":", ";", "!", "#", ".",
        )
        ext in setOf("py", "sh", "bash", "zsh", "yml", "yaml", "toml", "rb", "ini", "env", "conf") -> listOf(
            ":", "(", ")", "[", "]", "{", "}", "=", "\"", "'", "#", "$", "_", "-", "/", ".", ",", "|", ">", "<", "!", "\\",
        )
        ext in setOf("css", "scss", "less") -> listOf(
            "{", "}", ":", ";", ".", "#", "-", "(", ")", "[", "]", "\"", "'", ",", "/", ">", "+", "*", "%", "@", "!",
        )
        ext in setOf("sql") -> listOf(
            "(", ")", "'", "\"", ",", ";", "=", "*", ".", "_", "-", ">", "<", "!", "/", "+",
        )
        else -> listOf(
            "{", "}", "(", ")", "[", "]", "=", ";", ":", "\"", "'", ".", ",", "/", "_", "-", "!", "?", "&", "|", "<", ">", "+", "*", "$", "@", "\\",
        )
    }
}

private fun lineColAt(text: String, idx: Int): Pair<Int, Int> {
    var line = 1
    var col = 1
    val limit = idx.coerceIn(0, text.length)
    for (i in 0 until limit) {
        if (text[i] == '\n') {
            line++
            col = 1
        } else {
            col++
        }
    }
    return line to col
}

private fun checkSyntaxIssues(text: String, fileName: String): List<SyntaxIssue> {
    if (text.isEmpty() || text.length > 500_000) return emptyList()
    val ext = fileName.lowercase().substringAfterLast('.', "")
    if (ext in setOf("txt", "log", "csv", "tsv", "md", "markdown", "mdx", "mkd", "")) return emptyList()
    val issues = mutableListOf<SyntaxIssue>()

    // 1. Strict JSON check (org.json built into Android)
    if (ext == "json") {
        val trimmed = text.trim()
        if (trimmed.isNotEmpty()) {
            try {
                val tok = org.json.JSONTokener(trimmed)
                val first = tok.nextValue()
                if (first !is org.json.JSONObject && first !is org.json.JSONArray) {
                    // Valid primitive JSON value is fine
                }
                if (tok.more()) {
                    val rest = tok.nextTo('\u0000').trim()
                    if (rest.isNotEmpty()) {
                        val pos = (text.length - rest.length).coerceIn(0, (text.length - 1).coerceAtLeast(0))
                        val (ln, col) = lineColAt(text, pos)
                        issues += SyntaxIssue(ln, col, pos, (pos + 1).coerceAtMost(text.length), "Unexpected trailing content in JSON")
                    }
                }
            } catch (e: Exception) {
                val msg = e.message ?: "Invalid JSON syntax"
                val charMatch = Regex("character\\s+(\\d+)").find(msg)
                val idx = (charMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0).coerceIn(0, (text.length - 1).coerceAtLeast(0))
                val (ln, col) = lineColAt(text, idx)
                issues += SyntaxIssue(ln, col, idx, (idx + 1).coerceAtMost(text.length), msg)
                return issues
            }
        }
    }

    // 2. HTML / XML / SVG tag balance check
    if (ext in setOf("xml", "svg", "xhtml", "html", "htm")) {
        val voidTags = setOf(
            "area", "base", "br", "col", "embed", "hr", "img", "input", "link",
            "meta", "param", "source", "track", "wbr", "path", "circle", "rect", "line", "polygon",
        )
        val stack = ArrayDeque<Pair<String, Int>>()
        var i = 0
        val n = text.length
        while (i < n && issues.size < 20) {
            if (text.startsWith("<!--", i)) {
                val end = text.indexOf("-->", i + 4)
                if (end < 0) {
                    val (ln, col) = lineColAt(text, i)
                    issues += SyntaxIssue(ln, col, i, (i + 4).coerceAtMost(n), "Unclosed XML/HTML comment")
                    break
                }
                i = end + 3
                continue
            }
            if (text[i] == '<' && i + 1 < n) {
                val next = text[i + 1]
                if (next == '!' || next == '?') {
                    val end = text.indexOf('>', i + 2)
                    i = if (end < 0) n else end + 1
                    continue
                }
                val isClose = next == '/'
                val nameStart = if (isClose) i + 2 else i + 1
                if (nameStart < n && (text[nameStart].isLetter() || text[nameStart] == '_')) {
                    var j = nameStart
                    while (j < n && (text[j].isLetterOrDigit() || text[j] in "_-:.")) j++
                    val tagName = text.substring(nameStart, j)
                    val tagLower = tagName.lowercase()
                    var k = j
                    var inQuote: Char? = null
                    while (k < n) {
                        val c = text[k]
                        if (inQuote != null) {
                            if (c == inQuote) inQuote = null
                        } else {
                            if (c == '"' || c == '\'') inQuote = c
                            else if (c == '>') break
                        }
                        k++
                    }
                    if (k >= n) {
                        val (ln, col) = lineColAt(text, i)
                        issues += SyntaxIssue(ln, col, i, j.coerceAtMost(n), "Unclosed tag <$tagName>")
                        break
                    }
                    val selfClosing = k > i && text[k - 1] == '/'
                    if (!selfClosing && !(ext in setOf("html", "htm") && tagLower in voidTags)) {
                        if (isClose) {
                            if (stack.isEmpty()) {
                                val (ln, col) = lineColAt(text, i)
                                issues += SyntaxIssue(ln, col, i, (k + 1).coerceAtMost(n), "Unexpected closing tag </$tagName>")
                            } else {
                                val top = stack.last()
                                if (top.first.equals(tagName, ignoreCase = ext in setOf("html", "htm"))) {
                                    stack.removeLast()
                                } else {
                                    val (ln, col) = lineColAt(text, i)
                                    issues += SyntaxIssue(ln, col, i, (k + 1).coerceAtMost(n), "Mismatched </$tagName>, expected </${top.first}>")
                                }
                            }
                        } else {
                            stack.addLast(tagName to i)
                        }
                    }
                    i = k + 1
                    continue
                }
            }
            i++
        }
        while (stack.isNotEmpty() && issues.size < 20) {
            val (tag, pos) = stack.removeLast()
            val (ln, col) = lineColAt(text, pos)
            issues += SyntaxIssue(ln, col, pos, (pos + tag.length + 1).coerceAtMost(n), "Unclosed tag <$tag>")
        }
        return issues.sortedBy { it.line }
    }

    // 3. Universal balanced brackets & string literals check (C-like, Python, JS/TS, Kotlin, Shell, CSS, etc.)
    val profile = detectSyntaxProfile(fileName, text.lineSequence().firstOrNull().orEmpty())
    val stack = ArrayDeque<Pair<Char, Int>>()
    val n = text.length
    var i = 0
    while (i < n && issues.size < 20) {
        val c = text[i]
        // Line comments
        if (profile in setOf(SyntaxProfile.C_LIKE, SyntaxProfile.JSON) && c == '/' && i + 1 < n && text[i + 1] == '/') {
            while (i < n && text[i] != '\n') i++
            continue
        }
        if (profile == SyntaxProfile.HASH_SCRIPT && c == '#') {
            while (i < n && text[i] != '\n') i++
            continue
        }
        if (profile == SyntaxProfile.SQL && c == '-' && i + 1 < n && text[i + 1] == '-') {
            while (i < n && text[i] != '\n') i++
            continue
        }
        // Block comments
        if (profile in setOf(SyntaxProfile.C_LIKE, SyntaxProfile.JSON, SyntaxProfile.SQL) && c == '/' && i + 1 < n && text[i + 1] == '*') {
            val end = text.indexOf("*/", i + 2)
            if (end < 0) {
                val (ln, col) = lineColAt(text, i)
                issues += SyntaxIssue(ln, col, i, (i + 2).coerceAtMost(n), "Unclosed block comment /*")
                break
            }
            i = end + 2
            continue
        }
        // Triple-quoted strings (Kotlin/Python)
        if ((c == '"' || c == '\'') && i + 2 < n && text[i + 1] == c && text[i + 2] == c) {
            val delim = "$c$c$c"
            val end = text.indexOf(delim, i + 3)
            if (end < 0) {
                val (ln, col) = lineColAt(text, i)
                issues += SyntaxIssue(ln, col, i, (i + 3).coerceAtMost(n), "Unclosed multi-line string $delim")
                break
            }
            i = end + 3
            continue
        }
        // Single-line strings (skip backtick template literals spanning lines)
        if (c == '"' || (c == '\'' && ext !in setOf("rs", "ml"))) {
            val start = i
            i++
            var closed = false
            while (i < n) {
                val ch = text[i]
                if (ch == '\\') {
                    i += 2
                    continue
                }
                if (ch == c) {
                    closed = true
                    i++
                    break
                }
                if (ch == '\n') break
                i++
            }
            if (!closed) {
                val (ln, col) = lineColAt(text, start)
                issues += SyntaxIssue(ln, col, start, (start + 1).coerceAtMost(n), "Unclosed string literal")
            }
            continue
        }
        if (c == '`') {
            val start = i
            i++
            var closed = false
            while (i < n) {
                val ch = text[i]
                if (ch == '\\') {
                    i += 2
                    continue
                }
                if (ch == '`') {
                    closed = true
                    i++
                    break
                }
                i++
            }
            if (!closed) {
                val (ln, col) = lineColAt(text, start)
                issues += SyntaxIssue(ln, col, start, (start + 1).coerceAtMost(n), "Unclosed template literal `")
            }
            continue
        }
        when (c) {
            '(', '{', '[' -> stack.addLast(c to i)
            ')', '}', ']' -> {
                val expectedOpen = when (c) {
                    ')' -> '('
                    '}' -> '{'
                    else -> '['
                }
                if (stack.isEmpty()) {
                    val (ln, col) = lineColAt(text, i)
                    issues += SyntaxIssue(ln, col, i, (i + 1).coerceAtMost(n), "Unmatched closing '$c'")
                } else {
                    val top = stack.last()
                    if (top.first == expectedOpen) {
                        stack.removeLast()
                    } else {
                        val (ln, col) = lineColAt(text, i)
                        issues += SyntaxIssue(ln, col, i, (i + 1).coerceAtMost(n), "Mismatched '$c' (expected closing for '${top.first}')")
                    }
                }
            }
        }
        i++
    }
    while (stack.isNotEmpty() && issues.size < 20) {
        val (ch, pos) = stack.removeLast()
        val (ln, col) = lineColAt(text, pos)
        issues += SyntaxIssue(ln, col, pos, (pos + 1).coerceAtMost(n), "Unclosed '$ch'")
    }
    return issues.sortedBy { it.line }
}

@Composable
fun CodeEditorScreen(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    val isDarkTheme = colors.background.luminance() < 0.5f
    val editorState = state.editorFile
    val isMarkdown = remember(editorState.fileName) { isMarkdownFileName(editorState.fileName) }

    var editorRef by remember { mutableStateOf<CodeEditor?>(null) }
    var savedContent by remember(editorState.path, editorState.version) { mutableStateOf(editorState.content) }
    var liveContent by remember(editorState.path, editorState.version) { mutableStateOf(editorState.content) }
    val isDirty = liveContent != savedContent
    var isMarkdownPreview by remember(editorState.path, editorState.version) { mutableStateOf(isMarkdown) }

    var canUndo by remember { mutableStateOf(false) }
    var canRedo by remember { mutableStateOf(false) }
    var wordWrap by remember { mutableStateOf(false) }
    var ctrlActive by remember { mutableStateOf(false) }
    var shiftActive by remember { mutableStateOf(false) }
    var altActive by remember { mutableStateOf(false) }
    val repeatScope = rememberCoroutineScope()
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var matchCount by remember { mutableIntStateOf(0) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var syntaxIssues by remember(editorState.path, editorState.version) { mutableStateOf<List<SyntaxIssue>>(emptyList()) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }

    val applyThemeToEditor: (CodeEditor) -> Unit = { ed ->
        val scheme = EditorColorScheme()
        val bg = colors.background.toArgb()
        val surf = colors.surface.toArgb()
        val surfVar = colors.surfaceVariant.toArgb()
        val onBg = colors.onBackground.toArgb()
        val onSurfVar = colors.onSurfaceVariant.toArgb()
        val primary = colors.primary.toArgb()
        val outline = colors.outline.toArgb()
        val primaryCont = colors.primaryContainer.toArgb()

        scheme.setColor(EditorColorScheme.WHOLE_BACKGROUND, bg)
        scheme.setColor(EditorColorScheme.LINE_NUMBER_BACKGROUND, surf)
        scheme.setColor(EditorColorScheme.LINE_DIVIDER, outline)
        scheme.setColor(EditorColorScheme.LINE_NUMBER, onSurfVar)
        scheme.setColor(EditorColorScheme.LINE_NUMBER_CURRENT, primary)
        scheme.setColor(EditorColorScheme.TEXT_NORMAL, onBg)
        scheme.setColor(EditorColorScheme.CURRENT_LINE, surfVar)
        scheme.setColor(EditorColorScheme.SELECTION_INSERT, primary)
        scheme.setColor(EditorColorScheme.SELECTION_HANDLE, primary)
        scheme.setColor(EditorColorScheme.SELECTED_TEXT_BACKGROUND, primaryCont)
        scheme.setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND, primaryCont)
        scheme.setColor(EditorColorScheme.SCROLL_BAR_THUMB, onSurfVar)
        scheme.setColor(EditorColorScheme.SCROLL_BAR_THUMB_PRESSED, primary)
        scheme.setColor(EditorColorScheme.SCROLL_BAR_TRACK, surf)
        scheme.setColor(EditorColorScheme.BLOCK_LINE, outline)
        scheme.setColor(EditorColorScheme.BLOCK_LINE_CURRENT, primary)
        scheme.setColor(EditorColorScheme.LINE_NUMBER_PANEL, surfVar)
        scheme.setColor(EditorColorScheme.LINE_NUMBER_PANEL_TEXT, onBg)
        scheme.setColor(EditorColorScheme.TEXT_ACTION_WINDOW_BACKGROUND, surfVar)
        scheme.setColor(EditorColorScheme.TEXT_ACTION_WINDOW_ICON_COLOR, onBg)

        if (isDarkTheme) {
            scheme.setColor(EditorColorScheme.KEYWORD, 0xFFC792EA.toInt())
            scheme.setColor(EditorColorScheme.LITERAL, 0xFFC3E88D.toInt())
            scheme.setColor(EditorColorScheme.COMMENT, 0xFF6A7394.toInt())
            scheme.setColor(EditorColorScheme.FUNCTION_NAME, 0xFF82AAFF.toInt())
            scheme.setColor(EditorColorScheme.ANNOTATION, 0xFFFFCB6B.toInt())
            scheme.setColor(EditorColorScheme.IDENTIFIER_VAR, 0xFFF78C6C.toInt())
            scheme.setColor(EditorColorScheme.HTML_TAG, 0xFFF07178.toInt())
            scheme.setColor(EditorColorScheme.ATTRIBUTE_NAME, 0xFFFFCB6B.toInt())
            scheme.setColor(EditorColorScheme.ATTRIBUTE_VALUE, 0xFF89DDFF.toInt())
            scheme.setColor(EditorColorScheme.OPERATOR, 0xFF89DDFF.toInt())
        } else {
            scheme.setColor(EditorColorScheme.KEYWORD, 0xFF7C3AED.toInt())
            scheme.setColor(EditorColorScheme.LITERAL, 0xFF15803D.toInt())
            scheme.setColor(EditorColorScheme.COMMENT, 0xFF6B7280.toInt())
            scheme.setColor(EditorColorScheme.FUNCTION_NAME, 0xFF1D4ED8.toInt())
            scheme.setColor(EditorColorScheme.ANNOTATION, 0xFFB45309.toInt())
            scheme.setColor(EditorColorScheme.IDENTIFIER_VAR, 0xFFC2410C.toInt())
            scheme.setColor(EditorColorScheme.HTML_TAG, 0xFFBE123C.toInt())
            scheme.setColor(EditorColorScheme.ATTRIBUTE_NAME, 0xFF0369A1.toInt())
            scheme.setColor(EditorColorScheme.ATTRIBUTE_VALUE, 0xFF0F766E.toInt())
            scheme.setColor(EditorColorScheme.OPERATOR, 0xFF0284C7.toInt())
        }
        ed.colorScheme = scheme
    }

    fun requestClose() {
        val latest = editorRef?.text?.toString() ?: liveContent
        if (latest != savedContent) {
            liveContent = latest
            showUnsavedDialog = true
        } else {
            vm.closeEditor()
        }
    }

    BackHandler(enabled = true) {
        requestClose()
    }

    LaunchedEffect(editorState.path, editorState.version, editorRef, isMarkdownPreview) {
        if (isMarkdownPreview) return@LaunchedEffect
        val ed = editorRef ?: return@LaunchedEffect
        if (!editorState.isLoading && editorState.error == null) {
            ed.setEditorLanguage(UniversalCodeLanguage(editorState.fileName))
            if (ed.text.toString() != liveContent) {
                ed.setText(liveContent)
            }
            canUndo = ed.canUndo()
            canRedo = ed.canRedo()
        }
    }

    LaunchedEffect(wordWrap, editorRef) {
        editorRef?.isWordwrap = wordWrap
    }

    // Real-time debounced syntax error checker + Sora wavy underline diagnostics
    LaunchedEffect(liveContent, editorState.fileName, isMarkdownPreview, editorRef) {
        if (isMarkdownPreview || editorState.isLoading || editorState.error != null) return@LaunchedEffect
        delay(350L)
        val found = withContext(Dispatchers.Default) {
            checkSyntaxIssues(liveContent, editorState.fileName)
        }
        syntaxIssues = found
        val ed = editorRef
        if (ed != null) {
            val container = DiagnosticsContainer()
            if (found.isNotEmpty()) {
                val regions = found.map { issue ->
                    DiagnosticRegion(
                        issue.startIndex,
                        issue.endIndex.coerceAtLeast(issue.startIndex + 1),
                        DiagnosticRegion.SEVERITY_ERROR,
                    )
                }
                container.addDiagnostics(regions)
            }
            runCatching { ed.setDiagnostics(container) }
        }
    }

    LaunchedEffect(searchQuery, showSearchBar, isMarkdownPreview, editorRef, liveContent) {
        if (!showSearchBar || searchQuery.isEmpty()) {
            runCatching { editorRef?.searcher?.stopSearch() }
            matchCount = 0
        } else if (isMarkdownPreview) {
            matchCount = withContext(Dispatchers.Default) {
                Regex(Regex.escape(searchQuery), RegexOption.IGNORE_CASE).findAll(liveContent).count()
            }
        } else {
            val ed = editorRef ?: return@LaunchedEffect
            runCatching {
                ed.searcher.search(
                    searchQuery,
                    EditorSearcher.SearchOptions(true, false),
                )
                matchCount = ed.searcher.matchedPositionCount
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { editorRef?.release() }
            editorRef = null
        }
    }

    // Notepad-style 3-button Unsaved Changes dialog: Cancel / Don't Save / Save
    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            title = { Text("Save changes?") },
            text = {
                Text(
                    text = "Do you want to save changes to \"${editorState.fileName}\" before leaving?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnsavedDialog = false
                        val text = editorRef?.text?.toString() ?: liveContent
                        savedContent = text
                        liveContent = text
                        vm.saveEditorFile(text, closeAfter = true)
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showUnsavedDialog = false }) { Text("Cancel") }
                    TextButton(
                        onClick = {
                            showUnsavedDialog = false
                            vm.closeEditor()
                        },
                    ) { Text("Don't Save", color = colors.error) }
                }
            },
        )
    }

    // Syntax Diagnostics list dialog (tap any issue to jump straight to that line)
    if (showDiagnosticsDialog) {
        AlertDialog(
            onDismissRequest = { showDiagnosticsDialog = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            title = { Text("Syntax Issues (${syntaxIssues.size})") },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(syntaxIssues) { issue ->
                        Surface(
                            onClick = {
                                showDiagnosticsDialog = false
                                runCatching {
                                    val targetLine = (issue.line - 1).coerceAtLeast(0)
                                    val targetCol = (issue.column - 1).coerceAtLeast(0)
                                    editorRef?.setSelection(targetLine, targetCol, true)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = colors.errorContainer.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = "Line ${issue.line}, Col ${issue.column}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.error,
                                )
                                Text(
                                    text = issue.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurface,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDiagnosticsDialog = false }) { Text("Close") }
            },
        )
    }

    val parentPath = remember(editorState.path) {
        val idx = maxOf(editorState.path.lastIndexOf('/'), editorState.path.lastIndexOf('\\'))
        if (idx > 0) shortenHomePath(editorState.path.substring(0, idx)) else ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .imePadding()
            .navigationBarsPadding(),
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            CircularChromeButton(onClick = { requestClose() }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = editorState.fileName.ifBlank { "Editor" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isDirty) {
                        Text(
                            text = "●",
                            color = colors.primary,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                if (parentPath.isNotBlank()) {
                    Text(
                        text = parentPath,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (isMarkdownPreview) {
                // Markdown Reader Header: Search + Edit
                IconButton(
                    onClick = { showSearchBar = !showSearchBar },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = if (showSearchBar) colors.primary else colors.onSurface,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Surface(
                    onClick = { isMarkdownPreview = false },
                    shape = RoundedCornerShape(10.dp),
                    color = colors.primary,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Edit",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onPrimary,
                        )
                    }
                }
            } else {
                // Code Editor Header: Optional Syntax Error Pill + Preview (for .md) + Undo/Redo + Search + Wrap + Save
                if (syntaxIssues.isNotEmpty()) {
                    Surface(
                        onClick = { showDiagnosticsDialog = true },
                        shape = RoundedCornerShape(9.dp),
                        color = colors.errorContainer.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.6f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = "Syntax issues",
                                tint = colors.error,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "${syntaxIssues.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.error,
                            )
                        }
                    }
                }
                if (isMarkdown) {
                    IconButton(
                        onClick = {
                            liveContent = editorRef?.text?.toString() ?: liveContent
                            isMarkdownPreview = true
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = "Preview Markdown",
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(
                    onClick = {
                        editorRef?.undo()
                        liveContent = editorRef?.text?.toString() ?: liveContent
                        canUndo = editorRef?.canUndo() == true
                        canRedo = editorRef?.canRedo() == true
                    },
                    enabled = canUndo,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = if (canUndo) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = {
                        editorRef?.redo()
                        liveContent = editorRef?.text?.toString() ?: liveContent
                        canUndo = editorRef?.canUndo() == true
                        canRedo = editorRef?.canRedo() == true
                    },
                    enabled = canRedo,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = if (canRedo) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = { showSearchBar = !showSearchBar },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Find & Replace",
                        tint = if (showSearchBar) colors.primary else colors.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = { wordWrap = !wordWrap },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.WrapText,
                        contentDescription = "Word Wrap",
                        tint = if (wordWrap) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Surface(
                    onClick = {
                        if (!editorState.isSaving) {
                            val text = editorRef?.text?.toString() ?: liveContent
                            savedContent = text
                            liveContent = text
                            vm.saveEditorFile(text, closeAfter = false)
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDirty) colors.primary else colors.surfaceVariant,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (editorState.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = if (isDirty) colors.onPrimary else colors.primary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = "Save",
                                tint = if (isDirty) colors.onPrimary else colors.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        Text(
                            text = if (editorState.isSaving) "Saving" else "Save",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDirty) colors.onPrimary else colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Collapsible Search Bar (works in BOTH Markdown Reader & Code Editor!)
        AnimatedVisibility(visible = showSearchBar) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Find...", style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            if (!isMarkdownPreview) {
                                runCatching { editorRef?.searcher?.gotoNext() }
                            }
                        }),
                        modifier = Modifier.weight(1f),
                    )
                    if (searchQuery.isNotEmpty()) {
                        Text(
                            text = "$matchCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (isMarkdownPreview) {
                        if (searchQuery.isNotEmpty() && matchCount > 0) {
                            TextButton(
                                onClick = { isMarkdownPreview = false },
                            ) { Text("Jump") }
                        }
                    } else {
                        IconButton(
                            onClick = { runCatching { editorRef?.searcher?.gotoPrevious() } },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, "Previous", tint = colors.onSurface)
                        }
                        IconButton(
                            onClick = { runCatching { editorRef?.searcher?.gotoNext() } },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, "Next", tint = colors.onSurface)
                        }
                    }
                    IconButton(
                        onClick = {
                            showSearchBar = false
                            searchQuery = ""
                            replaceQuery = ""
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(Icons.Rounded.Close, "Close Search", tint = colors.onSurfaceVariant)
                    }
                }
                if (!isMarkdownPreview) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = replaceQuery,
                            onValueChange = { replaceQuery = it },
                            placeholder = { Text("Replace with...", style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                runCatching {
                                    editorRef?.searcher?.replaceThis(replaceQuery)
                                    liveContent = editorRef?.text?.toString() ?: liveContent
                                }
                            },
                            enabled = searchQuery.isNotEmpty(),
                        ) { Text("Replace") }
                        TextButton(
                            onClick = {
                                runCatching {
                                    editorRef?.searcher?.replaceAll(replaceQuery)
                                    liveContent = editorRef?.text?.toString() ?: liveContent
                                }
                            },
                            enabled = searchQuery.isNotEmpty(),
                        ) { Text("All") }
                    }
                }
            }
        }

        HorizontalDivider(color = colors.outline)

        // Main Body: Responsive Markdown Reader OR Sora Code Editor
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                editorState.isLoading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.5.dp,
                            color = colors.primary,
                        )
                        Text(
                            text = "Opening ${editorState.fileName}...",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                editorState.error != null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Could not open file",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.error,
                        )
                        Text(
                            text = editorState.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Button(onClick = { vm.closeEditor() }) { Text("Back") }
                    }
                }
                isMarkdownPreview -> {
                    // Responsive Markdown Reader (clickable URLs, horizontally scrollable tables & code boxes, selectable text)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        SelectionContainer {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 820.dp)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                MarkdownText(
                                    markdown = liveContent.ifBlank { "_Empty Markdown file_" },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
                else -> {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            CodeEditor(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                typefaceText = Typeface.MONOSPACE
                                typefaceLineNumber = Typeface.MONOSPACE
                                setTextSize(13.5f)
                                isLineNumberEnabled = true
                                val dp = ctx.resources.displayMetrics.density
                                setDividerMargin(6f * dp, 10f * dp)
                                setLineSpacing(4f * dp, 1.25f)
                                isWordwrap = wordWrap
                                applyThemeToEditor(this)
                                setEditorLanguage(UniversalCodeLanguage(editorState.fileName))
                                subscribeEvent(ContentChangeEvent::class.java) { _, _ ->
                                    liveContent = this.text.toString()
                                    canUndo = this.canUndo()
                                    canRedo = this.canRedo()
                                }
                                setText(liveContent)
                                editorRef = this
                            }
                        },
                        update = { ed ->
                            if (ed.isWordwrap != wordWrap) {
                                ed.isWordwrap = wordWrap
                            }
                        },
                    )
                }
            }
        }

        // Two-Row Center-Wide Bottom Toolbar (ONLY in Code Edit mode):
        // Row 1 (Top): Smart Context-Aware Symbols
        // Row 2 (Bottom): Esc · Tab · Ctrl · Shift · Alt · ← ↑ ↓ → · Home · End · PgUp · PgDn · Del
        if (!isMarkdownPreview && !editorState.isLoading && editorState.error == null) {
            val latestCtrl by rememberUpdatedState(ctrlActive)
            val latestShift by rememberUpdatedState(shiftActive)
            val latestAlt by rememberUpdatedState(altActive)
            val latestEditor by rememberUpdatedState(editorRef)
            val smartSymbols = remember(editorState.fileName) { smartSymbolsFor(editorState.fileName) }

            fun performArrow(baseDir: String) {
                val ed = latestEditor ?: return
                val extend = latestShift
                val movement = when (baseDir) {
                    "LEFT" -> when {
                        latestAlt -> SelectionMovement.LINE_START
                        latestCtrl -> SelectionMovement.PREVIOUS_WORD_BOUNDARY
                        else -> SelectionMovement.LEFT
                    }
                    "RIGHT" -> when {
                        latestAlt -> SelectionMovement.LINE_END
                        latestCtrl -> SelectionMovement.NEXT_WORD_BOUNDARY
                        else -> SelectionMovement.RIGHT
                    }
                    "UP" -> when {
                        latestAlt -> SelectionMovement.TEXT_START
                        latestCtrl -> SelectionMovement.PAGE_UP
                        else -> SelectionMovement.UP
                    }
                    else -> when {
                        latestAlt -> SelectionMovement.TEXT_END
                        latestCtrl -> SelectionMovement.PAGE_DOWN
                        else -> SelectionMovement.DOWN
                    }
                }
                runCatching { ed.moveOrExtendSelection(movement, extend) }
            }

            // Optional Ctrl Quick Shortcut Bar
            AnimatedVisibility(visible = ctrlActive) {
                Column {
                    HorizontalDivider(color = colors.outline)
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceVariant.copy(alpha = 0.65f)),
                    ) {
                        val minW = maxWidth
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .widthIn(min = minW)
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val ctrlActions: List<Pair<String, () -> Unit>> = listOf(
                                "Select All" to { runCatching { editorRef?.selectAll() } },
                                "Copy" to { runCatching { editorRef?.copyText() } },
                                "Cut" to {
                                    runCatching {
                                        editorRef?.cutText()
                                        liveContent = editorRef?.text?.toString() ?: liveContent
                                    }
                                },
                                "Paste" to {
                                    runCatching {
                                        editorRef?.pasteText()
                                        liveContent = editorRef?.text?.toString() ?: liveContent
                                    }
                                },
                                "Find" to { showSearchBar = true },
                                "Save" to {
                                    if (!editorState.isSaving) {
                                        val text = editorRef?.text?.toString() ?: liveContent
                                        savedContent = text
                                        liveContent = text
                                        vm.saveEditorFile(text, closeAfter = false)
                                    }
                                },
                            )
                            ctrlActions.forEach { (label, action) ->
                                Surface(
                                    onClick = {
                                        action()
                                        ctrlActive = false
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = colors.primaryContainer,
                                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.outline)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .padding(vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                // ROW 1 (TOP): Smart Context-Aware Symbols (center-wide responsive!)
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val minW = maxWidth
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .widthIn(min = minW)
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        smartSymbols.forEach { sym ->
                            Surface(
                                onClick = {
                                    editorRef?.let { ed ->
                                        ed.insertText(sym, sym.length)
                                        liveContent = ed.text.toString()
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surfaceVariant,
                                border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.4f)),
                                modifier = Modifier.height(32.dp),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 11.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = sym,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }

                // ROW 2 (BOTTOM): Esc · Tab · Ctrl · Shift · Alt · ← ↑ ↓ → · Home · End · PgUp · PgDn · Del
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val minW = maxWidth
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .widthIn(min = minW)
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 1. Esc
                        Surface(
                            onClick = {
                                ctrlActive = false
                                shiftActive = false
                                altActive = false
                                if (showSearchBar) {
                                    showSearchBar = false
                                    searchQuery = ""
                                    replaceQuery = ""
                                } else {
                                    runCatching {
                                        editorRef?.let { ed ->
                                            val c = ed.cursor
                                            ed.setSelection(c.rightLine, c.rightColumn)
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.55f)),
                            modifier = Modifier.height(34.dp),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Esc",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface,
                                )
                            }
                        }

                        // 2. Tab (Shift+Tab unindents)
                        Surface(
                            onClick = {
                                editorRef?.let { ed ->
                                    if (shiftActive) {
                                        runCatching {
                                            val cursor = ed.cursor
                                            val line = cursor.leftLine
                                            val lineStr = ed.text.getLineString(line)
                                            val removeCount = when {
                                                lineStr.startsWith("\t") -> 1
                                                lineStr.startsWith("    ") -> 4
                                                lineStr.startsWith("  ") -> 2
                                                lineStr.startsWith(" ") -> 1
                                                else -> 0
                                            }
                                            if (removeCount > 0) {
                                                ed.text.delete(line, 0, line, removeCount)
                                                liveContent = ed.text.toString()
                                            }
                                        }
                                    } else {
                                        ed.insertText("    ", 4)
                                        liveContent = ed.text.toString()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.55f)),
                            modifier = Modifier.height(34.dp),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Tab",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface,
                                )
                            }
                        }

                        // 3. Ctrl / Shift / Alt
                        val modKeys = listOf(
                            Triple("Ctrl", ctrlActive) { ctrlActive = !ctrlActive },
                            Triple("Shift", shiftActive) { shiftActive = !shiftActive },
                            Triple("Alt", altActive) { altActive = !altActive },
                        )
                        modKeys.forEach { (label, active, onToggle) ->
                            Surface(
                                onClick = onToggle,
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) colors.primary else colors.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (active) colors.primary else colors.outline.copy(alpha = 0.55f),
                                ),
                                modifier = Modifier.height(34.dp),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (active) colors.onPrimary else colors.onSurface,
                                    )
                                }
                            }
                        }

                        // 4. Arrow Keys (← ↑ ↓ →) — tap + long-press repeat
                        val arrowButtons = listOf(
                            Triple(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Left", "LEFT"),
                            Triple(Icons.Rounded.KeyboardArrowUp, "Up", "UP"),
                            Triple(Icons.Rounded.KeyboardArrowDown, "Down", "DOWN"),
                            Triple(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Right", "RIGHT"),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            arrowButtons.forEach { (icon, desc, dir) ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (shiftActive) colors.primaryContainer else colors.primaryContainer.copy(alpha = 0.65f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (shiftActive) colors.primary else colors.primary.copy(alpha = 0.4f),
                                    ),
                                    modifier = Modifier
                                        .size(34.dp)
                                        .pointerInput(dir) {
                                            awaitEachGesture {
                                                awaitFirstDown(requireUnconsumed = false)
                                                performArrow(dir)
                                                val repeatJob = repeatScope.launch {
                                                    delay(360)
                                                    while (true) {
                                                        performArrow(dir)
                                                        delay(55)
                                                    }
                                                }
                                                waitForUpOrCancellation()
                                                repeatJob.cancel()
                                            }
                                        },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = desc,
                                            tint = colors.primary,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // 5. Home / End / PgUp / PgDn / Del
                        val navKeys: List<Pair<String, () -> Unit>> = listOf(
                            "Home" to {
                                runCatching {
                                    val mv = if (latestCtrl) SelectionMovement.TEXT_START else SelectionMovement.LINE_START
                                    latestEditor?.moveOrExtendSelection(mv, latestShift)
                                }
                            },
                            "End" to {
                                runCatching {
                                    val mv = if (latestCtrl) SelectionMovement.TEXT_END else SelectionMovement.LINE_END
                                    latestEditor?.moveOrExtendSelection(mv, latestShift)
                                }
                            },
                            "PgUp" to {
                                runCatching {
                                    latestEditor?.moveOrExtendSelection(SelectionMovement.PAGE_UP, latestShift)
                                }
                            },
                            "PgDn" to {
                                runCatching {
                                    latestEditor?.moveOrExtendSelection(SelectionMovement.PAGE_DOWN, latestShift)
                                }
                            },
                            "Del" to {
                                runCatching {
                                    latestEditor?.let { ed ->
                                        if (ed.cursor.isSelected) {
                                            ed.deleteText()
                                        } else {
                                            val curLine = ed.cursor.leftLine
                                            val curCol = ed.cursor.leftColumn
                                            val lineLen = ed.text.getColumnCount(curLine)
                                            if (curCol < lineLen) {
                                                ed.text.delete(curLine, curCol, curLine, curCol + 1)
                                            } else if (curLine + 1 < ed.text.lineCount) {
                                                ed.text.delete(curLine, curCol, curLine + 1, 0)
                                            }
                                        }
                                        liveContent = ed.text.toString()
                                    }
                                }
                            },
                        )
                        navKeys.forEach { (label, action) ->
                            Surface(
                                onClick = action,
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surfaceVariant,
                                border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.45f)),
                                modifier = Modifier.height(34.dp),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 9.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.onSurface,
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
