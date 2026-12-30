package com.darkboyjyoti.opencode.ui

import java.net.URI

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
