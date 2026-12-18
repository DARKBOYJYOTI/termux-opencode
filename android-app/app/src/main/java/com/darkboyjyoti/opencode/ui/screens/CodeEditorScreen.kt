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

@Composable
fun CodeEditorScreen(state: AppUiState, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    val isDarkTheme = colors.background.luminance() < 0.5f
    val editorState = state.editorFile

    var editorRef by remember { mutableStateOf<CodeEditor?>(null) }
    var isDirty by remember(editorState.path, editorState.version) { mutableStateOf(false) }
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
    var ignoreNextChange by remember { mutableStateOf(false) }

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

        // VS Code One Dark / Light+ inspired syntax token palette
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
        if (isDirty) {
            showUnsavedDialog = true
        } else {
            vm.closeEditor()
        }
    }

    BackHandler(enabled = true) {
        requestClose()
    }

    LaunchedEffect(editorState.path, editorState.version, editorRef) {
        val ed = editorRef ?: return@LaunchedEffect
        if (!editorState.isLoading && editorState.error == null) {
            ed.setEditorLanguage(UniversalCodeLanguage(editorState.fileName))
            ignoreNextChange = true
            ed.setText(editorState.content)
            isDirty = false
            canUndo = ed.canUndo()
            canRedo = ed.canRedo()
        }
    }

    LaunchedEffect(wordWrap, editorRef) {
        editorRef?.isWordwrap = wordWrap
    }

    LaunchedEffect(searchQuery, showSearchBar, editorRef) {
        val ed = editorRef ?: return@LaunchedEffect
        if (!showSearchBar || searchQuery.isEmpty()) {
            ed.searcher.stopSearch()
            matchCount = 0
        } else {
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

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = colors.surface,
            title = { Text("Unsaved Changes") },
            text = {
                Text(
                    text = "Save changes to \"${editorState.fileName}\" before closing?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnsavedDialog = false
                        val text = editorRef?.text?.toString() ?: editorState.content
                        vm.saveEditorFile(text, closeAfter = true)
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Save & Exit") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showUnsavedDialog = false }) { Text("Cancel") }
                    TextButton(
                        onClick = {
                            showUnsavedDialog = false
                            isDirty = false
                            vm.closeEditor()
                        },
                    ) { Text("Discard", color = colors.error) }
                }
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
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CircularChromeButton(onClick = { requestClose() }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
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
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary,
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

            IconButton(
                onClick = {
                    editorRef?.undo()
                    canUndo = editorRef?.canUndo() == true
                    canRedo = editorRef?.canRedo() == true
                },
                enabled = canUndo && !editorState.isLoading,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(19.dp),
                )
            }

            IconButton(
                onClick = {
                    editorRef?.redo()
                    canUndo = editorRef?.canUndo() == true
                    canRedo = editorRef?.canRedo() == true
                },
                enabled = canRedo && !editorState.isLoading,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(19.dp),
                )
            }

            IconButton(
                onClick = { showSearchBar = !showSearchBar },
                enabled = !editorState.isLoading,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Find & Replace",
                    tint = if (showSearchBar) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }

            IconButton(
                onClick = { wordWrap = !wordWrap },
                enabled = !editorState.isLoading,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.WrapText,
                    contentDescription = "Word Wrap",
                    tint = if (wordWrap) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }

            Surface(
                onClick = {
                    if (!editorState.isSaving && !editorState.isLoading) {
                        val text = editorRef?.text?.toString() ?: editorState.content
                        vm.saveEditorFile(text, closeAfter = false)
                        isDirty = false
                    }
                },
                shape = RoundedCornerShape(10.dp),
                color = if (isDirty) colors.primary else colors.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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

        // Collapsible Find & Replace Bar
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
                            runCatching { editorRef?.searcher?.gotoNext() }
                        }),
                        modifier = Modifier.weight(1f),
                    )
                    if (searchQuery.isNotEmpty()) {
                        Text(
                            text = "$matchCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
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
                                isDirty = true
                            }
                        },
                        enabled = searchQuery.isNotEmpty(),
                    ) { Text("Replace") }
                    TextButton(
                        onClick = {
                            runCatching {
                                editorRef?.searcher?.replaceAll(replaceQuery)
                                isDirty = true
                            }
                        },
                        enabled = searchQuery.isNotEmpty(),
                    ) { Text("All") }
                }
            }
        }

        HorizontalDivider(color = colors.outline)

        // Main Editor Body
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
                                isWordwrap = wordWrap
                                applyThemeToEditor(this)
                                setEditorLanguage(UniversalCodeLanguage(editorState.fileName))
                                subscribeEvent(ContentChangeEvent::class.java) { _, _ ->
                                    if (ignoreNextChange) {
                                        ignoreNextChange = false
                                    } else {
                                        isDirty = true
                                    }
                                    canUndo = this.canUndo()
                                    canRedo = this.canRedo()
                                }
                                ignoreNextChange = true
                                setText(editorState.content)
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

        // Bottom Toolbar: Optional Ctrl Quick Bar + Pinned [Tab] [← ↑ ↓ →] + Scrollable [Ctrl Shift Alt Home End + Symbols]
        if (!editorState.isLoading && editorState.error == null) {
            val latestCtrl by rememberUpdatedState(ctrlActive)
            val latestShift by rememberUpdatedState(shiftActive)
            val latestAlt by rememberUpdatedState(altActive)
            val latestEditor by rememberUpdatedState(editorRef)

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

            AnimatedVisibility(visible = ctrlActive) {
                Column {
                    HorizontalDivider(color = colors.outline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceVariant.copy(alpha = 0.65f))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val ctrlActions: List<Pair<String, () -> Unit>> = listOf(
                            "Select All" to { runCatching { editorRef?.selectAll() } },
                            "Copy" to { runCatching { editorRef?.copyText() } },
                            "Cut" to {
                                runCatching {
                                    editorRef?.cutText()
                                    isDirty = true
                                }
                            },
                            "Paste" to {
                                runCatching {
                                    editorRef?.pasteText()
                                    isDirty = true
                                }
                            },
                            "Find" to { showSearchBar = true },
                            "Save" to {
                                if (!editorState.isSaving) {
                                    val text = editorRef?.text?.toString() ?: editorState.content
                                    vm.saveEditorFile(text, closeAfter = false)
                                    isDirty = false
                                }
                            },
                        )
                        ctrlActions.forEach { (label, action) ->
                            Surface(
                                onClick = {
                                    action()
                                    ctrlActive = false
                                },
                                shape = RoundedCornerShape(7.dp),
                                color = colors.primaryContainer,
                                border = BorderStroke(0.8.dp, colors.primary.copy(alpha = 0.4f)),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.primary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                // 1. Pinned Tab button FIRST
                Surface(
                    onClick = {
                        editorRef?.let { ed ->
                            if (shiftActive) {
                                runCatching {
                                    val lineIdx = ed.cursor.leftLine
                                    val lineStr = ed.text.getLineString(lineIdx)
                                    val spacesToRemove = when {
                                        lineStr.startsWith("    ") -> 4
                                        lineStr.startsWith("\t") -> 1
                                        else -> lineStr.takeWhile { it == ' ' }.length.coerceAtMost(4)
                                    }
                                    if (spacesToRemove > 0) {
                                        ed.text.delete(lineIdx, 0, lineIdx, spacesToRemove)
                                        isDirty = true
                                    }
                                }
                            } else {
                                ed.insertText("    ", 4)
                                isDirty = true
                            }
                        }
                    },
                    shape = RoundedCornerShape(7.dp),
                    color = colors.surfaceVariant,
                    border = BorderStroke(0.8.dp, colors.outline.copy(alpha = 0.65f)),
                ) {
                    Text(
                        text = "Tab",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                        ),
                        color = colors.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }

                // 2. Compact, tightly-spaced pinned Arrow Keys (← ↑ ↓ →) with long-press repeat
                val arrows = listOf(
                    Triple(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Left", "LEFT"),
                    Triple(Icons.Rounded.KeyboardArrowUp, "Up", "UP"),
                    Triple(Icons.Rounded.KeyboardArrowDown, "Down", "DOWN"),
                    Triple(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Right", "RIGHT"),
                )
                arrows.forEach { (icon, desc, dirKey) ->
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = if (shiftActive || ctrlActive || altActive) {
                            colors.primaryContainer
                        } else {
                            colors.primaryContainer.copy(alpha = 0.55f)
                        },
                        border = BorderStroke(
                            0.8.dp,
                            colors.primary.copy(alpha = if (shiftActive || ctrlActive || altActive) 0.65f else 0.3f),
                        ),
                        modifier = Modifier
                            .size(width = 30.dp, height = 28.dp)
                            .pointerInput(dirKey) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    performArrow(dirKey)
                                    val job = repeatScope.launch {
                                        delay(320L)
                                        while (true) {
                                            performArrow(dirKey)
                                            delay(55L)
                                        }
                                    }
                                    waitForUpOrCancellation()
                                    job.cancel()
                                }
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = desc,
                                tint = colors.primary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .width(1.dp)
                        .height(20.dp)
                        .background(colors.outline),
                )

                // 3. Scrollable Modifiers (Ctrl / Shift / Alt) + Home / End + Coding Symbols
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val modifiers = listOf(
                        Triple("Ctrl", ctrlActive) { ctrlActive = !ctrlActive },
                        Triple("Shift", shiftActive) { shiftActive = !shiftActive },
                        Triple("Alt", altActive) { altActive = !altActive },
                    )
                    modifiers.forEach { (label, active, toggle) ->
                        Surface(
                            onClick = toggle,
                            shape = RoundedCornerShape(7.dp),
                            color = if (active) colors.primary else colors.surfaceVariant,
                            border = BorderStroke(
                                0.8.dp,
                                if (active) colors.primary else colors.outline.copy(alpha = 0.6f),
                            ),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp,
                                ),
                                color = if (active) colors.onPrimary else colors.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }

                    // Home / End quick cursor keys
                    listOf(
                        "Home" to SelectionMovement.LINE_START,
                        "End" to SelectionMovement.LINE_END,
                    ).forEach { (label, mov) ->
                        Surface(
                            onClick = {
                                runCatching { editorRef?.moveOrExtendSelection(mov, shiftActive) }
                            },
                            shape = RoundedCornerShape(7.dp),
                            color = colors.surfaceVariant,
                            border = BorderStroke(0.8.dp, colors.outline.copy(alpha = 0.6f)),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                ),
                                color = colors.onSurface,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                            )
                        }
                    }

                    CODING_SYMBOLS.forEach { (label, insert) ->
                        Surface(
                            onClick = {
                                editorRef?.let { ed ->
                                    ed.insertText(insert, insert.length)
                                    isDirty = true
                                }
                            },
                            shape = RoundedCornerShape(7.dp),
                            color = colors.surfaceVariant,
                            border = BorderStroke(0.8.dp, colors.outline.copy(alpha = 0.6f)),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.5.sp,
                                ),
                                color = colors.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
