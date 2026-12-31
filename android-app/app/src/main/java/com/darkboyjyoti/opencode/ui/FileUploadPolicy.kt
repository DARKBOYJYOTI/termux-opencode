package com.darkboyjyoti.opencode.ui

enum class UploadKind { FILES, FOLDER }

enum class UploadConflictPolicy { REPLACE, KEEP_BOTH, SKIP }

data class PickedUploadFile(
    val uri: String,
    val name: String,
    val sizeBytes: Long? = null,
)

data class PendingUpload(
    val kind: UploadKind,
    val destinationPath: String,
    val files: List<PickedUploadFile> = emptyList(),
    val folderTreeUri: String? = null,
    val folderName: String = "",
)

data class UploadProgress(
    val kind: UploadKind,
    val destinationPath: String = "",
    val folderName: String = "",
    val currentFileName: String = "",
    val completedFiles: Int = 0,
    val totalFiles: Int = 0,
    val currentFileUploadedBytes: Long = 0L,
    val currentFileTotalBytes: Long = 0L,
    val fraction: Float? = null,
)

internal data class UploadRootResolution(
    val path: String,
    val existed: Boolean,
)

internal const val UPLOAD_EXISTS_MARKER = "OPENCODE_UPLOAD_EXISTS="

internal fun isWindowsUploadPath(path: String): Boolean {
    val trimmed = path.trim()
    return trimmed.contains("\\") || Regex("^[A-Za-z]:[/\\\\]").containsMatchIn(trimmed)
}

internal fun safeUploadName(raw: String, fallback: String = "file"): String {
    val cleaned = buildString {
        raw.trim().forEach { ch ->
            when {
                ch == '/' || ch == '\\' -> append('_')
                ch.code < 0x20 || ch.code == 0x7F -> append('_')
                else -> append(ch)
            }
        }
    }
    return cleaned.trim().takeIf { it.isNotEmpty() && it != "." && it != ".." } ?: fallback
}

internal fun joinUploadPath(root: String, segments: List<String>, isWindows: Boolean): String {
    val sep = if (isWindows) "\\" else "/"
    val tail = segments.filter { it.isNotBlank() }.joinToString(sep)
    val cleanRoot = root.trim()
    if (cleanRoot.isBlank()) return tail
    val trimmedRoot = cleanRoot.trimEnd('/', '\\')
    val base = when {
        trimmedRoot.isEmpty() -> sep
        isWindows && trimmedRoot.length == 2 && trimmedRoot[1] == ':' -> "$trimmedRoot$sep"
        else -> trimmedRoot
    }
    if (tail.isEmpty()) return base
    return if (base.endsWith(sep)) "$base$tail" else "$base$sep$tail"
}

internal fun uniqueUploadName(name: String, isDir: Boolean, index: Int): String {
    if (index <= 0) return name
    val dot = if (isDir) -1 else name.lastIndexOf('.')
    return if (dot > 0) {
        val base = name.substring(0, dot)
        val ext = name.substring(dot)
        "$base ($index)$ext"
    } else {
        "$name ($index)"
    }
}

internal fun uploadFileCountLabel(count: Int): String =
    if (count == 1) "1 file" else "$count files"

internal fun uploadFileNamesPreview(names: List<String>, maxNames: Int = 3): String {
    val limit = maxNames.coerceAtLeast(1)
    val shown = names.take(limit).joinToString(", ")
    val remaining = names.size - limit
    return if (remaining > 0) "$shown +$remaining more" else shown
}

internal fun uploadFolderSummary(folderName: String): String = "1 folder: $folderName"

internal suspend fun resolveUploadTargetPath(
    parentPath: String,
    fileName: String,
    policy: UploadConflictPolicy,
    isWindows: Boolean,
    isDir: Boolean,
    exists: suspend (String) -> Boolean,
): String? {
    val direct = joinUploadPath(parentPath, listOf(fileName), isWindows)
    if (!exists(direct)) return direct
    return when (policy) {
        UploadConflictPolicy.REPLACE -> direct
        UploadConflictPolicy.SKIP -> null
        UploadConflictPolicy.KEEP_BOTH -> {
            var index = 1
            var candidateName = uniqueUploadName(fileName, isDir, index)
            var candidate = joinUploadPath(parentPath, listOf(candidateName), isWindows)
            while (exists(candidate)) {
                index++
                candidateName = uniqueUploadName(fileName, isDir, index)
                candidate = joinUploadPath(parentPath, listOf(candidateName), isWindows)
            }
            candidate
        }
    }
}

internal suspend fun resolveUploadRootDir(
    parentPath: String,
    folderName: String,
    policy: UploadConflictPolicy,
    isWindows: Boolean,
    exists: suspend (String) -> Boolean,
): UploadRootResolution {
    val direct = joinUploadPath(parentPath, listOf(folderName), isWindows)
    if (!exists(direct)) return UploadRootResolution(direct, existed = false)
    return when (policy) {
        UploadConflictPolicy.REPLACE, UploadConflictPolicy.SKIP -> UploadRootResolution(direct, existed = true)
        UploadConflictPolicy.KEEP_BOTH -> {
            var index = 1
            var candidateName = uniqueUploadName(folderName, true, index)
            var candidate = joinUploadPath(parentPath, listOf(candidateName), isWindows)
            while (exists(candidate)) {
                index++
                candidateName = uniqueUploadName(folderName, true, index)
                candidate = joinUploadPath(parentPath, listOf(candidateName), isWindows)
            }
            UploadRootResolution(candidate, existed = false)
        }
    }
}

internal fun uploadChunkLimitBytes(isWindows: Boolean): Int =
    if (isWindows) 4 * 1024 else 64 * 1024

internal fun uploadTempPath(finalPath: String, isWindows: Boolean, token: String): String {
    val idx = maxOf(finalPath.lastIndexOf('/'), finalPath.lastIndexOf('\\'))
    val tempName = ".opencode-upload-$token.part"
    return if (idx >= 0) finalPath.substring(0, idx + 1) + tempName else tempName
}

internal fun posixSingleQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

internal fun powershellSingleQuote(value: String): String = "'" + value.replace("'", "''") + "'"

internal fun posixExistsCommand(path: String): String {
    val quoted = posixSingleQuote(path)
    return "if [ -e $quoted ] || [ -L $quoted ]; then printf '%s1\\n' '$UPLOAD_EXISTS_MARKER'; else printf '%s0\\n' '$UPLOAD_EXISTS_MARKER'; fi"
}

internal fun posixMkdirCommand(path: String): String {
    val quoted = posixSingleQuote(path)
    return "mkdir -p -- $quoted && [ -d $quoted ]"
}

internal fun posixUploadChunkCommand(tempPath: String, base64Chunk: String, append: Boolean): String {
    val redir = if (append) ">>" else ">"
    return "printf '%s' '$base64Chunk' | base64 -d $redir ${posixSingleQuote(tempPath)}"
}

internal fun posixFinalizeUploadCommand(tempPath: String, finalPath: String): String =
    "mv -f -- ${posixSingleQuote(tempPath)} ${posixSingleQuote(finalPath)}"

internal fun posixCleanupUploadCommand(tempPath: String): String =
    "rm -f -- ${posixSingleQuote(tempPath)}"

internal fun posixCreateEmptyUploadCommand(tempPath: String): String =
    ": > ${posixSingleQuote(tempPath)}"

internal fun windowsExistsCommand(path: String): String {
    val quoted = powershellSingleQuote(path)
    return "powershell -NoProfile -Command \"if (Test-Path -LiteralPath $quoted) { " +
        "Write-Output '${UPLOAD_EXISTS_MARKER}1' } else { Write-Output '${UPLOAD_EXISTS_MARKER}0' }\""
}

internal fun windowsMkdirCommand(path: String): String {
    val quoted = powershellSingleQuote(path)
    return "powershell -NoProfile -Command \"New-Item -ItemType Directory -Force -Path $quoted | Out-Null; " +
        "if (-not (Test-Path -LiteralPath $quoted -PathType Container)) { exit 1 }\""
}

internal fun windowsUploadChunkCommand(tempPath: String, base64Chunk: String, append: Boolean): String {
    val quotedPath = powershellSingleQuote(tempPath)
    val mode = if (append) "[IO.FileMode]::Append" else "[IO.FileMode]::Create"
    return "powershell -NoProfile -Command \"\\\$p=$quotedPath; " +
        "\\\$b=[Convert]::FromBase64String('$base64Chunk'); " +
        "\\\$fs=[IO.File]::Open(\\\$p,$mode,[IO.FileAccess]::Write); " +
        "try { \\\$fs.Write(\\\$b,0,\\\$b.Length) } finally { \\\$fs.Dispose() }\""
}

internal fun uploadChunkCommand(
    tempPath: String,
    base64Chunk: String,
    append: Boolean,
    isWindows: Boolean,
): String = if (isWindows) {
    windowsUploadChunkCommand(tempPath, base64Chunk, append)
} else {
    posixUploadChunkCommand(tempPath, base64Chunk, append)
}

internal fun windowsFinalizeUploadCommand(tempPath: String, finalPath: String): String {
    val source = powershellSingleQuote(tempPath)
    val target = powershellSingleQuote(finalPath)
    return "powershell -NoProfile -Command \"[IO.File]::Copy($source, $target, \\\$true)\""
}

internal fun windowsCleanupUploadCommand(tempPath: String): String {
    val quoted = powershellSingleQuote(tempPath)
    return "powershell -NoProfile -Command \"if (Test-Path -LiteralPath $quoted) { Remove-Item -LiteralPath $quoted -Force }\""
}

internal fun windowsCreateEmptyUploadCommand(tempPath: String): String {
    val quoted = powershellSingleQuote(tempPath)
    return "powershell -NoProfile -Command \"[IO.File]::WriteAllBytes($quoted,[byte[]]@())\""
}

internal fun uploadResultMessage(
    kind: UploadKind,
    folderName: String?,
    succeeded: Int,
    skipped: Int,
    failed: Int,
    cancelled: Boolean,
    error: String? = null,
): String {
    if (cancelled) return "Upload cancelled"
    if (!error.isNullOrBlank()) return "Upload failed: $error"
    val parts = mutableListOf<String>()
    if (succeeded > 0) {
        parts += if (kind == UploadKind.FOLDER) {
            val name = folderName?.takeIf { it.isNotBlank() } ?: "folder"
            "Uploaded folder $name ($succeeded ${if (succeeded == 1) "file" else "files"})"
        } else {
            "Uploaded $succeeded ${if (succeeded == 1) "file" else "files"}"
        }
    } else if (kind == UploadKind.FOLDER && skipped == 0 && failed == 0) {
        val name = folderName?.takeIf { it.isNotBlank() } ?: "folder"
        parts += "Uploaded folder $name"
    }
    if (skipped > 0) parts += "skipped $skipped"
    if (failed > 0) parts += "failed $failed"
    if (parts.isEmpty()) return "No files uploaded"
    return parts.joinToString(" • ")
}
