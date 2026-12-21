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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayInputStream
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking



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

private fun isHtmlFileName(fileName: String): Boolean {
    val ext = fileName.lowercase().substringAfterLast('.', "")
    return ext in setOf("html", "htm", "xhtml", "xht")
}

private fun isMhtmlFileName(fileName: String): Boolean {
    val ext = fileName.lowercase().substringAfterLast('.', "")
    return ext in setOf("mht", "mhtml")
}

private fun isWebPreviewFileName(fileName: String): Boolean =
    isHtmlFileName(fileName) || isMhtmlFileName(fileName)

private data class MhtmlResource(
    val bytes: ByteArray,
    val mimeType: String,
    val charset: String?,
)

private data class MhtmlDocument(
    val html: String,
    val baseUrl: String,
    val resources: Map<String, MhtmlResource>,
)

private fun decodeQuotedPrintableBytes(input: String): ByteArray {
    val cleaned = input.replace(Regex("=\r?\n"), "")
    val out = java.io.ByteArrayOutputStream(cleaned.length)
    var i = 0
    while (i < cleaned.length) {
        val ch = cleaned[i]
        if (ch == '=' && i + 2 < cleaned.length) {
            val hex = cleaned.substring(i + 1, i + 3)
            val b = hex.toIntOrNull(16)
            if (b != null) {
                out.write(b)
                i += 3
                continue
            }
        }
        out.write(ch.code and 0xFF)
        i++
    }
    return out.toByteArray()
}

private fun parseMimeHeaders(headerBlock: String): Map<String, String> {
    val unfolded = headerBlock.replace(Regex("\r?\n[ \t]+"), " ")
    val map = LinkedHashMap<String, String>()
    for (line in unfolded.split(Regex("\r?\n"))) {
        val idx = line.indexOf(':')
        if (idx > 0) {
            val k = line.substring(0, idx).trim().lowercase()
            val v = line.substring(idx + 1).trim()
            map[k] = v
        }
    }
    return map
}

private fun parseMhtmlArchive(raw: String, fallbackBaseUrl: String): MhtmlDocument {
    val headerSplit = Regex("\r?\n\r?\n").find(raw)
        ?: return MhtmlDocument(html = raw, baseUrl = fallbackBaseUrl, resources = emptyMap())
    val topHeaders = parseMimeHeaders(raw.substring(0, headerSplit.range.first))
    val topCt = topHeaders["content-type"].orEmpty()
    val boundary = Regex("""boundary\s*=\s*"?([^";\s]+)"?""", RegexOption.IGNORE_CASE)
        .find(topCt)?.groupValues?.getOrNull(1)
        ?: return MhtmlDocument(html = raw, baseUrl = fallbackBaseUrl, resources = emptyMap())

    val delim = "--$boundary"
    val bodyAll = raw.substring(headerSplit.range.last + 1)
    val rawParts = bodyAll.split(delim)

    var rootHtml: String? = null
    var rootBaseUrl: String? = null
    val resources = LinkedHashMap<String, MhtmlResource>()

    for (part in rawParts) {
        val trimmed = part.trimStart('\r', '\n')
        if (trimmed.isBlank() || trimmed.startsWith("--")) continue
        val split = Regex("\r?\n\r?\n").find(trimmed) ?: continue
        val headers = parseMimeHeaders(trimmed.substring(0, split.range.first))
        val partBody = trimmed.substring(split.range.last + 1).trimEnd('\r', '\n')

        val ctRaw = headers["content-type"] ?: "application/octet-stream"
        val mime = ctRaw.substringBefore(';').trim().lowercase()
        val charset = Regex("""charset\s*=\s*"?([^";\s]+)"?""", RegexOption.IGNORE_CASE)
            .find(ctRaw)?.groupValues?.getOrNull(1)
        val encoding = headers["content-transfer-encoding"]?.trim()?.lowercase().orEmpty()
        val location = headers["content-location"]?.trim().orEmpty()
        val contentId = headers["content-id"]?.trim()?.trim('<', '>').orEmpty()

        val bytes: ByteArray = when (encoding) {
            "base64" -> runCatching {
                android.util.Base64.decode(partBody.replace(Regex("\\s+"), ""), android.util.Base64.DEFAULT)
            }.getOrElse { ByteArray(0) }
            "quoted-printable" -> decodeQuotedPrintableBytes(partBody)
            else -> partBody.toByteArray(Charsets.UTF_8)
        }

        if (rootHtml == null && (mime == "text/html" || mime == "application/xhtml+xml")) {
            val cs = runCatching { java.nio.charset.Charset.forName(charset ?: "UTF-8") }.getOrElse { Charsets.UTF_8 }
            rootHtml = String(bytes, cs)
            if (location.startsWith("http://", ignoreCase = true) || location.startsWith("https://", ignoreCase = true)) {
                rootBaseUrl = location
            }
        } else {
            val res = MhtmlResource(bytes = bytes, mimeType = mime, charset = charset)
            if (location.isNotBlank()) {
                resources[location] = res
                resources[location.substringBefore('?').substringBefore('#')] = res
                val pathOnly = runCatching { Uri.parse(location).path?.trimStart('/').orEmpty() }.getOrDefault("")
                if (pathOnly.isNotBlank()) resources[pathOnly] = res
            }
            if (contentId.isNotBlank()) {
                resources["cid:$contentId"] = res
            }
        }
    }

    return MhtmlDocument(
        html = rootHtml ?: raw,
        baseUrl = rootBaseUrl ?: fallbackBaseUrl,
        resources = resources,
    )
}

private fun prepareHtmlForWebView(
    rawHtml: String,
    isXhtml: Boolean,
    bgHex: String,
    textHex: String,
): String {
    if (rawHtml.isBlank()) {
        return """<!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1.0"></head><body style="background:$bgHex;color:$textHex;font-family:sans-serif;padding:24px;opacity:0.65;"><em>Empty HTML file</em></body></html>"""
    }
    var html = rawHtml
    // Strip leading <?xml ...?> prolog so Android WebView renders XHTML cleanly with HTML5 parser
    if (isXhtml) {
        html = html.replaceFirst(Regex("""^\uFEFF?\s*<\?xml[^>]*\?>\s*""", RegexOption.IGNORE_CASE), "")
    }
    return html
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
        ext in setOf("html", "htm", "xml", "svg", "xhtml", "xht", "mht", "mhtml", "vue", "svelte") -> listOf(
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

private fun escapeHtml(s: String): String = buildString(s.length + 16) {
    for (c in s) {
        when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            else -> append(c)
        }
    }
}

private fun colorToHex(argb: Int): String = String.format("#%06X", argb and 0xFFFFFF)

private fun renderInlineMarkdown(raw: String): String {
    // Preserve raw inline HTML tags (<img ...>, <a ...>, <br>, <b>, <i>, <code>, <kbd>, <sub>, <sup>, <span>, etc.)
    // while converting Markdown inline syntax outside HTML tags and code spans.
    val out = StringBuilder(raw.length + 32)
    var i = 0
    val n = raw.length
    while (i < n) {
        val c = raw[i]
        // 1. Inline code span `...`
        if (c == '`') {
            val end = raw.indexOf('`', i + 1)
            if (end > i) {
                out.append("<code>").append(escapeHtml(raw.substring(i + 1, end))).append("</code>")
                i = end + 1
                continue
            }
        }
        // 2. Raw HTML tag <...>
        if (c == '<' && i + 1 < n && (raw[i + 1].isLetter() || raw[i + 1] == '/' || raw[i + 1] == '!')) {
            val end = raw.indexOf('>', i + 1)
            if (end > i) {
                out.append(raw.substring(i, end + 1))
                i = end + 1
                continue
            }
        }
        // 3. Linked image [![alt](imgUrl)](linkUrl)
        if (c == '[' && i + 1 < n && raw[i + 1] == '!') {
            val m = Regex("""^\[!\[([^\]]*)\]\(([^)\s]+)(?:\s+"([^"]*)")?\)\]\(([^)\s]+)\)""").find(raw.substring(i))
            if (m != null) {
                val alt = escapeHtml(m.groupValues[1])
                val imgSrc = m.groupValues[2]
                val href = m.groupValues[4]
                out.append("""<a href="$href"><img src="$imgSrc" alt="$alt" /></a>""")
                i += m.value.length
                continue
            }
        }
        // 4. Image ![alt](url)
        if (c == '!' && i + 1 < n && raw[i + 1] == '[') {
            val m = Regex("""^!\[([^\]]*)\]\(([^)\s]+)(?:\s+"([^"]*)")?\)""").find(raw.substring(i))
            if (m != null) {
                val alt = escapeHtml(m.groupValues[1])
                val imgSrc = m.groupValues[2]
                out.append("""<img src="$imgSrc" alt="$alt" />""")
                i += m.value.length
                continue
            }
        }
        // 5. Link [label](url)
        if (c == '[') {
            val m = Regex("""^\[([^\]]+)\]\(([^)\s]+)\)""").find(raw.substring(i))
            if (m != null) {
                val label = renderInlineMarkdown(m.groupValues[1])
                val href = m.groupValues[2]
                out.append("""<a href="$href">$label</a>""")
                i += m.value.length
                continue
            }
        }
        // 6. Bold **...** or __...__
        if ((c == '*' && i + 1 < n && raw[i + 1] == '*') || (c == '_' && i + 1 < n && raw[i + 1] == '_')) {
            val delim = "$c$c"
            val end = raw.indexOf(delim, i + 2)
            if (end > i + 2) {
                out.append("<strong>").append(renderInlineMarkdown(raw.substring(i + 2, end))).append("</strong>")
                i = end + 2
                continue
            }
        }
        // 7. Strikethrough ~~...~~
        if (c == '~' && i + 1 < n && raw[i + 1] == '~') {
            val end = raw.indexOf("~~", i + 2)
            if (end > i + 2) {
                out.append("<del>").append(renderInlineMarkdown(raw.substring(i + 2, end))).append("</del>")
                i = end + 2
                continue
            }
        }
        // 8. Italic *...*
        if (c == '*' && (i == 0 || !raw[i - 1].isLetterOrDigit())) {
            val end = raw.indexOf('*', i + 1)
            if (end > i + 1 && !raw[i + 1].isWhitespace()) {
                out.append("<em>").append(renderInlineMarkdown(raw.substring(i + 1, end))).append("</em>")
                i = end + 1
                continue
            }
        }
        // 9. Bare URL https://... or http://...
        if (raw.startsWith("https://", i) || raw.startsWith("http://", i)) {
            var end = i
            while (end < n && !raw[end].isWhitespace() && raw[end] !in "<>\"'") end++
            while (end > i && raw[end - 1] in ".,;:!?)") end--
            val url = raw.substring(i, end)
            out.append("""<a href="$url">${escapeHtml(url)}</a>""")
            i = end
            continue
        }
        out.append(c)
        i++
    }
    return out.toString()
}

private fun renderMarkdownToHtml(
    markdown: String,
    bgHex: String,
    surfaceHex: String,
    textHex: String,
    mutedHex: String,
    primaryHex: String,
    borderHex: String,
): String {
    val lines = markdown.replace("\r\n", "\n").split('\n')
    val body = StringBuilder(markdown.length * 2 + 256)
    var i = 0
    val n = lines.size
    val htmlBlockOpen = Regex("^\\s*<(?:p|div|h[1-6]|table|thead|tbody|tr|td|th|ul|ol|li|details|summary|blockquote|hr|br|img|a|center|section|article|header|footer|figure|figcaption|pre|code|!--)\\b", RegexOption.IGNORE_CASE)

    fun isTableSep(line: String): Boolean {
        val t = line.trim().trim('|')
        if (!t.contains('-')) return false
        return t.split('|').all { cell -> cell.trim().matches(Regex("^:?-{2,}:?$")) }
    }

    fun splitCells(line: String): List<String> =
        line.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

    while (i < n) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // 1. Fenced code block ```
        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
            val fence = if (trimmed.startsWith("```")) "```" else "~~~"
            val lang = trimmed.removePrefix(fence).trim()
            i++
            val codeBuf = StringBuilder()
            while (i < n && !lines[i].trim().startsWith(fence)) {
                if (codeBuf.isNotEmpty()) codeBuf.append('\n')
                codeBuf.append(lines[i])
                i++
            }
            if (i < n) i++
            val langBadge = if (lang.isNotBlank()) """<div class="code-lang">${escapeHtml(lang)}</div>""" else ""
            body.append("""<div class="code-box">$langBadge<pre><code>${escapeHtml(codeBuf.toString())}</code></pre></div>""")
            continue
        }

        // 2. Raw HTML block (pass through cleanly so <p align="center">, <img>, <h1>, <a href>, <details> render natively!)
        if (htmlBlockOpen.containsMatchIn(line)) {
            val htmlBuf = StringBuilder()
            while (i < n && lines[i].trim().isNotEmpty()) {
                htmlBuf.append(lines[i]).append('\n')
                i++
            }
            body.append(htmlBuf.toString())
            continue
        }

        // 3. ATX Heading # .. ######
        val hMatch = Regex("^(#{1,6})\\s+(.+?)(?:\\s+#+)?$").find(trimmed)
        if (hMatch != null) {
            val level = hMatch.groupValues[1].length
            body.append("<h$level>").append(renderInlineMarkdown(hMatch.groupValues[2])).append("</h$level>\n")
            i++
            continue
        }

        // 4. Horizontal Rule
        if (trimmed.matches(Regex("^([-*_]\\s*){3,}$"))) {
            body.append("<hr />\n")
            i++
            continue
        }

        // 5. GFM Table
        if (line.contains('|') && i + 1 < n && isTableSep(lines[i + 1])) {
            val headers = splitCells(line)
            i += 2
            body.append("""<div class="table-wrap"><table><thead><tr>""")
            headers.forEach { h -> body.append("<th>").append(renderInlineMarkdown(h)).append("</th>") }
            body.append("</tr></thead><tbody>")
            while (i < n && lines[i].contains('|') && lines[i].trim().isNotEmpty()) {
                val cells = splitCells(lines[i])
                body.append("<tr>")
                for (cIdx in headers.indices) {
                    val cellText = cells.getOrElse(cIdx) { "" }
                    body.append("<td>").append(renderInlineMarkdown(cellText)).append("</td>")
                }
                body.append("</tr>")
                i++
            }
            body.append("</tbody></table></div>\n")
            continue
        }

        // 6. Blockquote >
        if (trimmed.startsWith(">")) {
            val qLines = mutableListOf<String>()
            while (i < n && lines[i].trim().startsWith(">")) {
                qLines += lines[i].trim().removePrefix(">").trimStart()
                i++
            }
            body.append("<blockquote>").append(qLines.joinToString("<br/>") { renderInlineMarkdown(it) }).append("</blockquote>\n")
            continue
        }

        // 7. Unordered list (- / * / +) including task checkboxes [x] / [ ]
        if (trimmed.matches(Regex("^[-*+]\\s+.*"))) {
            body.append("<ul>\n")
            while (i < n && lines[i].trim().matches(Regex("^[-*+]\\s+.*"))) {
                val itemRaw = lines[i].trim().replaceFirst(Regex("^[-*+]\\s+"), "")
                val rendered = when {
                    itemRaw.startsWith("[x] ", ignoreCase = true) ->
                        """<input type="checkbox" checked disabled /> ${renderInlineMarkdown(itemRaw.drop(4))}"""
                    itemRaw.startsWith("[ ] ") ->
                        """<input type="checkbox" disabled /> ${renderInlineMarkdown(itemRaw.drop(4))}"""
                    else -> renderInlineMarkdown(itemRaw)
                }
                body.append("<li>").append(rendered).append("</li>\n")
                i++
            }
            body.append("</ul>\n")
            continue
        }

        // 8. Ordered list (1. / 2.)
        if (trimmed.matches(Regex("^\\d+\\.\\s+.*"))) {
            body.append("<ol>\n")
            while (i < n && lines[i].trim().matches(Regex("^\\d+\\.\\s+.*"))) {
                val itemRaw = lines[i].trim().replaceFirst(Regex("^\\d+\\.\\s+"), "")
                body.append("<li>").append(renderInlineMarkdown(itemRaw)).append("</li>\n")
                i++
            }
            body.append("</ol>\n")
            continue
        }

        // 9. Paragraph
        val pLines = mutableListOf<String>()
        while (
            i < n &&
            lines[i].trim().isNotEmpty() &&
            !lines[i].trim().startsWith("#") &&
            !lines[i].trim().startsWith("```") &&
            !lines[i].trim().startsWith("~~~") &&
            !lines[i].trim().startsWith(">") &&
            !lines[i].trim().matches(Regex("^[-*+]\\s+.*")) &&
            !lines[i].trim().matches(Regex("^\\d+\\.\\s+.*")) &&
            !htmlBlockOpen.containsMatchIn(lines[i])
        ) {
            pLines += lines[i].trim()
            i++
        }
        body.append("<p>").append(pLines.joinToString(" ") { renderInlineMarkdown(it) }).append("</p>\n")
    }

    return """<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<style>
  * { box-sizing: border-box; }
  html, body {
    margin: 0;
    padding: 0;
    background: $bgHex;
    color: $textHex;
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    font-size: 15px;
    line-height: 1.65;
    word-wrap: break-word;
    overflow-wrap: break-word;
  }
  .md-container {
    max-width: 820px;
    margin: 0 auto;
    padding: 16px 16px 36px 16px;
  }
  h1, h2, h3, h4, h5, h6 {
    color: $textHex;
    margin: 1.15em 0 0.5em 0;
    line-height: 1.3;
    font-weight: 600;
  }
  h1 { font-size: 1.65em; border-bottom: 1px solid $borderHex; padding-bottom: 0.3em; }
  h2 { font-size: 1.35em; border-bottom: 1px solid $borderHex; padding-bottom: 0.25em; }
  h3 { font-size: 1.15em; }
  p { margin: 0.7em 0; }
  a { color: $primaryHex; text-decoration: none; }
  a:hover { text-decoration: underline; }
  img {
    max-width: 100%;
    height: auto;
    vertical-align: middle;
    border-radius: 6px;
  }
  p[align="center"] img, center img { margin: 3px; }
  code {
    font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
    font-size: 0.88em;
    background: $surfaceHex;
    padding: 2px 6px;
    border-radius: 6px;
    border: 1px solid $borderHex;
  }
  .code-box {
    background: $surfaceHex;
    border: 1px solid $borderHex;
    border-radius: 10px;
    margin: 12px 0;
    overflow: hidden;
  }
  .code-lang {
    font-family: ui-monospace, monospace;
    font-size: 11px;
    color: $mutedHex;
    padding: 5px 12px;
    border-bottom: 1px solid $borderHex;
  }
  pre {
    margin: 0;
    padding: 12px;
    overflow-x: auto;
    -webkit-overflow-scrolling: touch;
  }
  pre code {
    background: transparent;
    border: none;
    padding: 0;
    font-size: 13px;
    line-height: 1.5;
    white-space: pre;
  }
  .table-wrap {
    width: 100%;
    overflow-x: auto;
    -webkit-overflow-scrolling: touch;
    margin: 12px 0;
    border-radius: 10px;
    border: 1px solid $borderHex;
  }
  table {
    border-collapse: collapse;
    width: max-content;
    min-width: 100%;
    font-size: 13.5px;
  }
  th, td {
    padding: 8px 12px;
    border: 1px solid $borderHex;
    text-align: left;
  }
  th {
    background: $surfaceHex;
    font-weight: 600;
  }
  blockquote {
    margin: 10px 0;
    padding: 6px 14px;
    border-left: 3px solid $primaryHex;
    background: $surfaceHex;
    color: $mutedHex;
    border-radius: 0 8px 8px 0;
  }
  ul, ol { padding-left: 22px; margin: 8px 0; }
  li { margin: 4px 0; }
  hr { border: none; border-top: 1px solid $borderHex; margin: 16px 0; }
  details {
    background: $surfaceHex;
    border: 1px solid $borderHex;
    border-radius: 10px;
    padding: 8px 12px;
    margin: 10px 0;
  }
  summary { cursor: pointer; font-weight: 600; }
  mark.md-hit {
    background: rgba(250, 204, 21, 0.38);
    color: inherit;
    border-radius: 3px;
    padding: 0 2px;
  }
  mark.md-hit.active {
    background: #F59E0B;
    color: #111827;
    box-shadow: 0 0 0 2px rgba(245, 158, 11, 0.45);
  }
</style>
</head>
<body>
<div class="md-container">
$body
</div>
<script>
(function() {
  var hits = [];
  var idx = -1;
  function clearHits() {
    for (var i = 0; i < hits.length; i++) {
      var m = hits[i];
      var p = m.parentNode;
      if (p) {
        p.replaceChild(document.createTextNode(m.textContent), m);
        p.normalize();
      }
    }
    hits = [];
    idx = -1;
  }
  function activate(newIdx) {
    if (!hits.length) return '0/0';
    if (idx >= 0 && idx < hits.length) hits[idx].classList.remove('active');
    idx = ((newIdx % hits.length) + hits.length) % hits.length;
    var el = hits[idx];
    el.classList.add('active');
    el.scrollIntoView({ behavior: 'smooth', block: 'center' });
    return (idx + 1) + '/' + hits.length;
  }
  window.__mdFind = function(q) {
    clearHits();
    if (!q) return '0/0';
    var qLow = q.toLowerCase();
    var qLen = q.length;
    var root = document.querySelector('.md-container') || document.body;
    var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null, false);
    var nodes = [];
    var n;
    while ((n = walker.nextNode())) {
      var tag = n.parentNode && n.parentNode.nodeName;
      if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'MARK') continue;
      if (n.nodeValue && n.nodeValue.toLowerCase().indexOf(qLow) !== -1) nodes.push(n);
    }
    for (var i = 0; i < nodes.length; i++) {
      var node = nodes[i];
      var text = node.nodeValue;
      var low = text.toLowerCase();
      var pos = 0, matchAt;
      var frag = document.createDocumentFragment();
      while ((matchAt = low.indexOf(qLow, pos)) !== -1) {
        if (matchAt > pos) frag.appendChild(document.createTextNode(text.slice(pos, matchAt)));
        var mark = document.createElement('mark');
        mark.className = 'md-hit';
        mark.textContent = text.slice(matchAt, matchAt + qLen);
        frag.appendChild(mark);
        hits.push(mark);
        pos = matchAt + qLen;
      }
      if (pos < text.length) frag.appendChild(document.createTextNode(text.slice(pos)));
      if (node.parentNode) node.parentNode.replaceChild(frag, node);
    }
    return hits.length ? activate(0) : '0/0';
  };
  window.__mdStep = function(delta) {
    if (!hits.length) return '0/0';
    return activate(idx + delta);
  };
})();
</script>
</body>
</html>"""
}

private fun resolveRelativeFilePath(baseDir: String, relRaw: String): String {
    val cleanRel = URLDecoder.decode(relRaw.substringBefore('#').substringBefore('?'), "UTF-8").trim()
    val isWin = baseDir.contains("\\")
    val sep = if (isWin) "\\" else "/"
    val rawJoined = when {
        cleanRel.startsWith("/") -> cleanRel
        baseDir.isBlank() -> cleanRel
        else -> "${baseDir.trimEnd('/', '\\')}$sep${cleanRel.trimStart('/')}"
    }
    val parts = rawJoined.split('/', '\\')
    val resolved = ArrayDeque<String>()
    val leadingSlash = rawJoined.startsWith("/")
    for (p in parts) {
        when (p) {
            "", "." -> Unit
            ".." -> if (resolved.isNotEmpty()) resolved.removeLast()
            else -> resolved.addLast(p)
        }
    }
    val joined = resolved.joinToString(sep)
    return if (leadingSlash && !isWin) "/$joined" else joined
}

@Composable
fun CodeEditorScreen(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val isDarkTheme = colors.background.luminance() < 0.5f
    val editorState = state.editorFile
    val isMarkdown = remember(editorState.fileName) { isMarkdownFileName(editorState.fileName) }
    val isWebPreview = remember(editorState.fileName) { isWebPreviewFileName(editorState.fileName) }
    val isMhtml = remember(editorState.fileName) { isMhtmlFileName(editorState.fileName) }
    val isXhtml = remember(editorState.fileName) {
        val ext = editorState.fileName.lowercase().substringAfterLast('.', "")
        ext == "xhtml" || ext == "xht"
    }
    val supportsPreview = isMarkdown || isWebPreview

    var editorRef by remember { mutableStateOf<CodeEditor?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var savedContent by remember(editorState.path, editorState.version) { mutableStateOf(editorState.content) }
    var liveContent by remember(editorState.path, editorState.version) { mutableStateOf(editorState.content) }
    val isDirty = liveContent != savedContent
    var isMarkdownPreview by remember(editorState.path, editorState.version) { mutableStateOf(supportsPreview) }

    var canUndo by remember { mutableStateOf(false) }
    var canRedo by remember { mutableStateOf(false) }
    var wordWrap by remember { mutableStateOf(false) }
    var ctrlActive by remember { mutableStateOf(false) }
    var shiftActive by remember { mutableStateOf(false) }
    var altActive by remember { mutableStateOf(false) }
    val ctrlActiveRef = remember { AtomicBoolean(false) }
    SideEffect { ctrlActiveRef.set(ctrlActive) }

    val repeatScope = rememberCoroutineScope()
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var showSearchBar by remember { mutableStateOf(false) }
    var searchBarWasOpened by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var matchCount by remember { mutableIntStateOf(0) }
    var activeMatchIndex by remember { mutableIntStateOf(0) }

    fun parseMdSearchResult(raw: String?) {
        val clean = raw?.trim()?.trim('"').orEmpty()
        val parts = clean.split('/')
        if (parts.size == 2) {
            activeMatchIndex = parts[0].toIntOrNull() ?: 0
            matchCount = parts[1].toIntOrNull() ?: 0
        } else {
            activeMatchIndex = 0
            matchCount = 0
        }
    }

    fun runMdFind(wv: WebView?, query: String) {
        if (wv == null) return
        val quoted = org.json.JSONObject.quote(query)
        runCatching {
            wv.evaluateJavascript("window.__mdFind ? window.__mdFind($quoted) : '0/0'") { res ->
                parseMdSearchResult(res)
            }
        }
    }

    fun stepMdFind(wv: WebView?, delta: Int) {
        if (wv == null) return
        runCatching {
            wv.evaluateJavascript("window.__mdStep ? window.__mdStep($delta) : '0/0'") { res ->
                parseMdSearchResult(res)
            }
        }
    }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var syntaxIssues by remember(editorState.path, editorState.version) { mutableStateOf<List<SyntaxIssue>>(emptyList()) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    val mdAssetCache = remember(editorState.path) { ConcurrentHashMap<String, Pair<ByteArray, String>>() }

    val fullParentDir = remember(editorState.path) {
        val idx = maxOf(editorState.path.lastIndexOf('/'), editorState.path.lastIndexOf('\\'))
        if (idx > 0) editorState.path.substring(0, idx) else ""
    }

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

    LaunchedEffect(showSearchBar) {
        if (showSearchBar) {
            searchBarWasOpened = true
            delay(80L)
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        } else if (searchBarWasOpened) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    LaunchedEffect(searchQuery, showSearchBar, isMarkdownPreview, editorRef, webViewRef) {
        if (!showSearchBar || searchQuery.isEmpty()) {
            runCatching { editorRef?.searcher?.stopSearch() }
            runMdFind(webViewRef, "")
            matchCount = 0
            activeMatchIndex = 0
        } else if (isMarkdownPreview) {
            runMdFind(webViewRef, searchQuery)
        } else {
            val ed = editorRef ?: return@LaunchedEffect
            runCatching {
                ed.searcher.search(
                    searchQuery,
                    EditorSearcher.SearchOptions(true, false),
                )
                matchCount = ed.searcher.matchedPositionCount
                activeMatchIndex = if (matchCount > 0) 1 else 0
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { editorRef?.release() }
            editorRef = null
            runCatching { webViewRef?.destroy() }
            webViewRef = null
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

    val parentPath = remember(fullParentDir) {
        if (fullParentDir.isNotBlank()) shortenHomePath(fullParentDir) else ""
    }

    val parsedMhtml = remember(liveContent, isMhtml, isMarkdownPreview) {
        if (isMarkdownPreview && isMhtml) {
            parseMhtmlArchive(liveContent, fallbackBaseUrl = "https://local-md.opencode/")
        } else null
    }
    val latestParsedMhtmlState = rememberUpdatedState(parsedMhtml)
    val latestFullParentDirState = rememberUpdatedState(fullParentDir)
    val previewBaseUrl = parsedMhtml?.baseUrl ?: "https://local-md.opencode/"
    val renderedMdHtml = remember(liveContent, isDarkTheme, isMarkdownPreview, isMarkdown, isMhtml, isXhtml, parsedMhtml) {
        if (!isMarkdownPreview) ""
        else if (isMarkdown) {
            renderMarkdownToHtml(
                markdown = liveContent.ifBlank { "_Empty Markdown file_" },
                bgHex = colorToHex(colors.background.toArgb()),
                surfaceHex = colorToHex(colors.surfaceVariant.toArgb()),
                textHex = colorToHex(colors.onBackground.toArgb()),
                mutedHex = colorToHex(colors.onSurfaceVariant.toArgb()),
                primaryHex = colorToHex(colors.primary.toArgb()),
                borderHex = colorToHex(colors.outline.toArgb()),
            )
        } else {
            prepareHtmlForWebView(
                rawHtml = parsedMhtml?.html ?: liveContent,
                isXhtml = isXhtml,
                bgHex = colorToHex(colors.background.toArgb()),
                textHex = colorToHex(colors.onBackground.toArgb()),
            )
        }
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
                if (supportsPreview) {
                    IconButton(
                        onClick = {
                            liveContent = editorRef?.text?.toString() ?: liveContent
                            isMarkdownPreview = true
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = if (isMarkdown) "Preview Markdown" else "Preview HTML",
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

        // Collapsible Search Bar (live Prev/Next highlight in BOTH Markdown Reader & Code Editor!)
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
                            if (searchQuery.isNotEmpty()) {
                                if (isMarkdownPreview) {
                                    stepMdFind(webViewRef, 1)
                                } else {
                                    runCatching { editorRef?.searcher?.gotoNext() }
                                }
                            }
                        }),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(searchFocusRequester),
                    )
                    if (searchQuery.isNotEmpty()) {
                        Text(
                            text = if (isMarkdownPreview) "$activeMatchIndex/$matchCount" else "$matchCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    IconButton(
                        onClick = {
                            if (isMarkdownPreview) {
                                stepMdFind(webViewRef, -1)
                            } else {
                                runCatching { editorRef?.searcher?.gotoPrevious() }
                            }
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowUp, "Previous", tint = colors.onSurface)
                    }
                    IconButton(
                        onClick = {
                            if (isMarkdownPreview) {
                                stepMdFind(webViewRef, 1)
                            } else {
                                runCatching { editorRef?.searcher?.gotoNext() }
                            }
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, "Next", tint = colors.onSurface)
                    }
                    IconButton(
                        onClick = {
                            showSearchBar = false
                            searchQuery = ""
                            replaceQuery = ""
                            matchCount = 0
                            activeMatchIndex = 0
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
                                    @Suppress("DEPRECATION")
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

        // Main Body: GitHub-Grade WebView Markdown Reader OR Sora Code Editor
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
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { wCtx ->
                            WebView(wCtx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                setBackgroundColor(colors.background.toArgb())
                                @Suppress("SetJavaScriptEnabled")
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = isWebPreview
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                @Suppress("DEPRECATION")
                                settings.allowFileAccessFromFileURLs = false
                                @Suppress("DEPRECATION")
                                settings.allowUniversalAccessFromFileURLs = false
                                settings.loadsImagesAutomatically = true
                                settings.blockNetworkImage = false
                                settings.useWideViewPort = isWebPreview
                                settings.loadWithOverviewMode = isWebPreview
                                settings.builtInZoomControls = isWebPreview
                                settings.displayZoomControls = false
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        if (showSearchBar && searchQuery.isNotEmpty()) {
                                            runMdFind(view, searchQuery)
                                        }
                                    }
                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): WebResourceResponse? {
                                        val url = request?.url ?: return null
                                        val urlStr = url.toString()
                                        val mhtmlRes = latestParsedMhtmlState.value?.resources?.let { map ->
                                            map[urlStr]
                                                ?: map[urlStr.substringBefore('?').substringBefore('#')]
                                                ?: url.path?.trimStart('/')?.takeIf { it.isNotBlank() }?.let { map[it] }
                                        }
                                        if (mhtmlRes != null) {
                                            return WebResourceResponse(
                                                mhtmlRes.mimeType,
                                                mhtmlRes.charset,
                                                ByteArrayInputStream(mhtmlRes.bytes),
                                            )
                                        }
                                        if (url.host == "local-md.opencode") {
                                            val relPath = url.encodedPath?.trimStart('/').orEmpty()
                                            if (relPath.isBlank()) return null
                                            val resolvedPath = resolveRelativeFilePath(latestFullParentDirState.value, relPath)
                                            val cached = mdAssetCache[resolvedPath] ?: runBlocking {
                                                vm.readLocalAssetBytes(resolvedPath)
                                            }?.also { mdAssetCache[resolvedPath] = it }
                                            if (cached != null) {
                                                return WebResourceResponse(
                                                    cached.second,
                                                    null,
                                                    ByteArrayInputStream(cached.first),
                                                )
                                            }
                                            return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                                        }
                                        return super.shouldInterceptRequest(view, request)
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val uri = request?.url ?: return false
                                        val urlStr = uri.toString()
                                        if (uri.host == "local-md.opencode") {
                                            val relPath = uri.encodedPath?.trimStart('/').orEmpty()
                                            if (relPath.isBlank()) {
                                                // Allow in-page #anchor links to scroll normally
                                                return false
                                            }
                                            val target = resolveRelativeFilePath(latestFullParentDirState.value, relPath)
                                            val name = target.substringAfterLast('/').substringAfterLast('\\')
                                            vm.openFileInBrowser(target, name, forceExternal = false, share = false)
                                            return true
                                        }
                                        if (urlStr.startsWith("http://", ignoreCase = true) || urlStr.startsWith("https://", ignoreCase = true)) {
                                            runCatching {
                                                ctx.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(urlStr))
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }
                                            return true
                                        }
                                        return true
                                    }
                                }
                                val loadSig = (previewBaseUrl to renderedMdHtml).hashCode()
                                tag = loadSig
                                loadDataWithBaseURL(previewBaseUrl, renderedMdHtml, "text/html", "UTF-8", null)
                                webViewRef = this
                            }
                        },
                        update = { wv ->
                            wv.setBackgroundColor(colors.background.toArgb())
                            wv.settings.domStorageEnabled = isWebPreview
                            wv.settings.useWideViewPort = isWebPreview
                            wv.settings.loadWithOverviewMode = isWebPreview
                            wv.settings.builtInZoomControls = isWebPreview
                            val loadSig = (previewBaseUrl to renderedMdHtml).hashCode()
                            if (wv.tag != loadSig) {
                                wv.tag = loadSig
                                wv.loadDataWithBaseURL(previewBaseUrl, renderedMdHtml, "text/html", "UTF-8", null)
                            }
                        },
                    )
                }
                else -> {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { edCtx ->
                            var handlingCtrlShortcut = false
                            CodeEditor(edCtx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                typefaceText = Typeface.MONOSPACE
                                typefaceLineNumber = Typeface.MONOSPACE
                                setTextSize(13.5f)
                                isLineNumberEnabled = true
                                val dp = edCtx.resources.displayMetrics.density
                                setDividerMargin(6f * dp, 10f * dp)
                                setLineSpacing(4f * dp, 1.25f)
                                isWordwrap = wordWrap
                                applyThemeToEditor(this)
                                setEditorLanguage(UniversalCodeLanguage(editorState.fileName))
                                subscribeEvent(ContentChangeEvent::class.java) { event, _ ->
                                    if (!handlingCtrlShortcut &&
                                        ctrlActiveRef.get() &&
                                        !event.isCausedByUndoManager &&
                                        event.action == ContentChangeEvent.ACTION_INSERT
                                    ) {
                                        val inserted = event.changedText.toString()
                                        if (inserted.length == 1) {
                                            val key = inserted[0].lowercaseChar()
                                            if (key in setOf('a', 'c', 'x', 'v', 'z', 'y', 's', 'f')) {
                                                handlingCtrlShortcut = true
                                                runCatching {
                                                    this.text.delete(
                                                        event.changeStart.line,
                                                        event.changeStart.column,
                                                        event.changeEnd.line,
                                                        event.changeEnd.column,
                                                    )
                                                }
                                                ctrlActive = false
                                                ctrlActiveRef.set(false)
                                                when (key) {
                                                    'a' -> runCatching { this.selectAll() }
                                                    'c' -> runCatching { this.copyText() }
                                                    'x' -> runCatching { this.cutText() }
                                                    'v' -> runCatching { this.pasteText() }
                                                    'z' -> runCatching { this.undo() }
                                                    'y' -> runCatching { this.redo() }
                                                    'f' -> showSearchBar = true
                                                    's' -> {
                                                        val txtNow = this.text.toString()
                                                        savedContent = txtNow
                                                        liveContent = txtNow
                                                        vm.saveEditorFile(txtNow, closeAfter = false)
                                                    }
                                                }
                                                handlingCtrlShortcut = false
                                                liveContent = this.text.toString()
                                                canUndo = this.canUndo()
                                                canRedo = this.canRedo()
                                                return@subscribeEvent
                                            }
                                        }
                                    }
                                    if (!handlingCtrlShortcut) {
                                        liveContent = this.text.toString()
                                        canUndo = this.canUndo()
                                        canRedo = this.canRedo()
                                    }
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
        // Row 2 (Bottom): Uniform-spaced & uniform-styled Esc · Tab · Ctrl · Shift · Alt · ← ↑ ↓ → · Home · End · PgUp · PgDn · Del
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

            // Optional Ctrl Quick Shortcut Bar (works alongside Ctrl+A/C/X/V/Z/Y/S/F on soft keyboard!)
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
                    .padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // ROW 1 (TOP): Smart Context-Aware Symbols (uniform 6dp gap, center-wide responsive)
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val minW = maxWidth
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .widthIn(min = minW)
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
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
                                border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.5f)),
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

                // ROW 2 (BOTTOM): Uniform 6dp spacing & uniform color for ALL soft keys!
                // Order: Esc · Tab · Ctrl · Shift · Alt · ← · ↑ · ↓ · → · Home · End · PgUp · PgDn · Del
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val minW = maxWidth
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .widthIn(min = minW)
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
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

                        // 4. Arrow Keys (← ↑ ↓ →) — SAME color & uniform 6dp gap as other keys,
                        //    swipe-safe (touchSlop check so scrolling NEVER triggers arrow press!)
                        val arrowButtons = listOf(
                            Triple(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Left", "LEFT"),
                            Triple(Icons.Rounded.KeyboardArrowUp, "Up", "UP"),
                            Triple(Icons.Rounded.KeyboardArrowDown, "Down", "DOWN"),
                            Triple(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Right", "RIGHT"),
                        )
                        arrowButtons.forEach { (icon, desc, dir) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surfaceVariant,
                                border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .width(36.dp)
                                    .height(34.dp)
                                    .pointerInput(dir) {
                                        val slop = viewConfiguration.touchSlop
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            var moved = false
                                            var repeating = false
                                            val repeatJob = repeatScope.launch {
                                                delay(340)
                                                if (!moved) {
                                                    repeating = true
                                                    while (true) {
                                                        performArrow(dir)
                                                        delay(55)
                                                    }
                                                }
                                            }
                                            while (true) {
                                                val ev = awaitPointerEvent()
                                                val change = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                if (!change.pressed) {
                                                    repeatJob.cancel()
                                                    if (!moved && !repeating) {
                                                        performArrow(dir)
                                                    }
                                                    break
                                                }
                                                if ((change.position - down.position).getDistance() > slop) {
                                                    moved = true
                                                    repeatJob.cancel()
                                                    break
                                                }
                                            }
                                            repeatJob.cancel()
                                        }
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = desc,
                                        tint = colors.onSurface,
                                        modifier = Modifier.size(19.dp),
                                    )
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
                                border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.55f)),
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
