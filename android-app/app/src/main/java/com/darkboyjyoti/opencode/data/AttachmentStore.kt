package com.darkboyjyoti.opencode.data

import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okio.BufferedSink

internal const val DIRECT_ATTACHMENT_BYTES = 20 * 1024 * 1024
internal fun <T> selectedFiles(uris: List<T>) = uris.distinct()

// Only draft/optimistic records created locally carry a blob key. Remote message
// URIs must never cause the app to open a private file.
internal fun PromptAttachment.localFile(dir: File): File? = blobKey?.let {
    require(it.matches(Regex("[0-9a-f]{64}"))) { "Invalid draft attachment" }
    File(dir, it)
}

private fun detectType(file: File, imageOnly: Boolean, check: () -> Unit): String {
    val header = file.inputStream().use { input ->
        val bytes = ByteArray(512)
        String(bytes, 0, input.read(bytes).coerceAtLeast(0), Charsets.ISO_8859_1)
    }
    when {
        header.startsWith("\u0089PNG\r\n\u001a\n") -> return "image/png"
        header.startsWith("\u00ff\u00d8\u00ff") -> return "image/jpeg"
        header.startsWith("GIF87a") || header.startsWith("GIF89a") -> return "image/gif"
        header.startsWith("RIFF") && header.startsWith("WEBP", 8) -> return "image/webp"
        !imageOnly && header.startsWith("%PDF-") -> return "application/pdf"
    }
    require(!imageOnly || header.contains("<svg", ignoreCase = true)) {
        "Unsupported image. Choose PNG, JPEG, GIF or WebP."
    }
    try {
        java.io.InputStreamReader(file.inputStream(), Charsets.UTF_8.newDecoder()).use { reader ->
            val chars = CharArray(8192)
            while (true) {
                check()
                val count = reader.read(chars)
                if (count < 0) break
                for (i in 0 until count) require(chars[i] != '\u0000') { "Unsupported binary file" }
            }
        }
    } catch (e: java.nio.charset.CharacterCodingException) {
        throw IllegalArgumentException("Choose UTF-8 text, PDF or a supported image", e)
    }
    return "text/plain"
}

internal fun stageAttachment(
    dir: File, input: InputStream, name: String, imageOnly: Boolean, check: () -> Unit = {},
): PromptAttachment {
    if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create attachment storage")
    val temp = File.createTempFile("pick-", ".part", dir)
    try {
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0
        temp.outputStream().buffered().use { output ->
            val buffer = ByteArray(32768)
            while (true) {
                check()
                val n = input.read(buffer, 0, minOf(buffer.size, DIRECT_ATTACHMENT_BYTES - size + 1))
                if (n < 0) break
                require(n > 0) { "Could not read $name" }
                size += n
                require(size <= DIRECT_ATTACHMENT_BYTES) {
                    "$name exceeds 20 MiB. Reduce its size or read a server file in pages."
                }
                digest.update(buffer, 0, n)
                output.write(buffer, 0, n)
            }
        }
        require(size > 0) { "$name is empty" }
        val mime = detectType(temp, imageOnly, check)
        val key = digest.digest().joinToString("") { "%02x".format(it) }
        val target = File(dir, key)
        check()
        if (!target.exists() && !temp.renameTo(target)) throw IOException("Cannot store $name")
        return PromptAttachment(
            UUID.randomUUID().toString(), "draft:$key", name,
            if (mime.startsWith("image/")) "image" else "file", key, mime,
        )
    } finally {
        if (temp.exists()) temp.delete()
    }
}

// Stream each data URL independently. Closing the encoder flushes its final
// Base64 group, but the HTTP sink belongs to OkHttp.
internal fun promptBody(dir: File, text: String, files: List<PromptAttachment>) = object : RequestBody() {
    override fun contentType() = "application/json; charset=utf-8".toMediaType()

    override fun writeTo(sink: BufferedSink) {
        sink.writeUtf8("{\"text\":${JsonPrimitive(text)}")
        if (files.isNotEmpty()) {
            sink.writeUtf8(",\"files\":[")
            files.forEachIndexed { index, file ->
                if (index > 0) sink.writeUtf8(",")
                sink.writeUtf8("{\"uri\":")
                val local = file.localFile(dir)
                if (local == null) {
                    sink.writeUtf8(JsonPrimitive(file.uri).toString())
                } else {
                    if (!local.isFile || local.length() !in 1L..DIRECT_ATTACHMENT_BYTES.toLong()) {
                        throw IOException("Reattach ${file.name}: local copy unavailable")
                    }
                    sink.writeUtf8("\"data:${file.localMime};base64,")
                    val stream = object : FilterOutputStream(sink.outputStream()) {
                        override fun close() = Unit
                        override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
                    }
                    Base64.getEncoder().wrap(stream).use { encoder ->
                        local.inputStream().use { it.copyTo(encoder, 32768) }
                    }
                    sink.writeUtf8("\"")
                }
                if (file.name.isNotBlank()) sink.writeUtf8(",\"name\":${JsonPrimitive(file.name)}")
                sink.writeUtf8("}")
            }
            sink.writeUtf8("]")
        }
        sink.writeUtf8("}")
    }
}
