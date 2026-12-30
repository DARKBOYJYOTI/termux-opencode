package com.darkboyjyoti.opencode.ui

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URI

internal const val MAX_PICKED_FILES = 20
internal const val MAX_DRAFT_DATA = 24 * 1024 * 1024

internal fun InputStream.readAttachmentBytes(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = read(buffer, 0, minOf(buffer.size, limit - out.size() + 1))
        if (n < 0) break
        require(n > 0 && n <= limit - out.size()) { "File exceeds ${limit / 1024 / 1024} MB limit" }
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}

internal fun serverFileUri(directory: String, path: String): String {
    val raw = path.trim()
    require(raw.isNotEmpty()) { "Enter a file path" }
    if (raw.startsWith("file://")) {
        val uri = URI(raw.replace(" ", "%20"))
        require(!uri.path.isNullOrBlank()) { "Invalid file URI" }
        return uri.toASCIIString()
    }
    val drive = Regex("^[A-Za-z]:[/\\\\]")
    val absolute = when {
        raw.startsWith("/") || drive.containsMatchIn(raw) -> raw
        directory.isBlank() -> error("Select a project or enter an absolute path")
        else -> "${directory.trimEnd('/', '\\')}/$raw"
    }
    val normalized = if (drive.containsMatchIn(absolute)) "/" + absolute.replace('\\', '/') else absolute
    require(normalized.startsWith("/")) { "Enter an absolute server path" }
    return URI("file", "", normalized, null, null).toASCIIString()
}
