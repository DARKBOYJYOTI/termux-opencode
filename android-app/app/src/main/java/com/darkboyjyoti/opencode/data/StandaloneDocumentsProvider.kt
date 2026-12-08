package com.darkboyjyoti.opencode.data

import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileNotFoundException

/**
 * Storage Access Framework (SAF) DocumentsProvider exposing the standalone app's
 * embedded Termux home directory to other Android apps (Files, MT Manager, Acode, etc.),
 * matching Termux's TermuxDocumentsProvider experience.
 */
class StandaloneDocumentsProvider : DocumentsProvider() {

    companion object {
        private const val ROOT_ID = "opencode_home"
        private val DEFAULT_ROOT_PROJECTION = arrayOf(
            Root.COLUMN_ROOT_ID,
            Root.COLUMN_MIME_TYPES,
            Root.COLUMN_FLAGS,
            Root.COLUMN_ICON,
            Root.COLUMN_TITLE,
            Root.COLUMN_SUMMARY,
            Root.COLUMN_DOCUMENT_ID,
            Root.COLUMN_AVAILABLE_BYTES,
        )
        private val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS,
            Document.COLUMN_SIZE,
        )
    }

    private fun baseDir(): File {
        val dir = File(context!!.filesDir, "debian-rootfs/root")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    override fun onCreate(): Boolean = true

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_ROOT_PROJECTION)
        val home = baseDir()
        result.newRow().apply {
            add(Root.COLUMN_ROOT_ID, ROOT_ID)
            add(Root.COLUMN_DOCUMENT_ID, home.absolutePath)
            add(Root.COLUMN_TITLE, "OpenCode")
            add(Root.COLUMN_SUMMARY, "Debian Linux Home")
            add(
                Root.COLUMN_FLAGS,
                Root.FLAG_SUPPORTS_CREATE or Root.FLAG_LOCAL_ONLY or Root.FLAG_SUPPORTS_IS_CHILD,
            )
            add(Root.COLUMN_MIME_TYPES, "*/*")
            add(Root.COLUMN_AVAILABLE_BYTES, home.freeSpace)
            add(Root.COLUMN_ICON, context!!.applicationInfo.icon)
        }
        return result
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        includeFile(result, File(documentId))
        return result
    }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val parent = File(parentDocumentId)
        parent.listFiles()
            ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
            ?.forEach { includeFile(result, it) }
        return result
    }

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?,
    ): ParcelFileDescriptor {
        val file = File(documentId)
        if (!file.exists() && !mode.contains('w')) {
            throw FileNotFoundException("Missing file: $documentId")
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        val target = File(parentDocumentId, displayName)
        if (mimeType == Document.MIME_TYPE_DIR) {
            if (!target.mkdirs() && !target.isDirectory) {
                throw FileNotFoundException("Failed to create directory: $displayName")
            }
        } else {
            target.parentFile?.mkdirs()
            if (!target.exists() && !target.createNewFile()) {
                throw FileNotFoundException("Failed to create file: $displayName")
            }
        }
        return target.absolutePath
    }

    override fun deleteDocument(documentId: String) {
        val file = File(documentId)
        val base = baseDir().canonicalPath
        if (file.canonicalPath == base) return
        if (file.isDirectory) file.deleteRecursively() else file.delete()
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        val src = File(documentId)
        val dst = File(src.parentFile, displayName)
        if (!src.renameTo(dst)) throw FileNotFoundException("Failed to rename $documentId")
        return dst.absolutePath
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean {
        return runCatching {
            val parent = File(parentDocumentId).canonicalPath
            val child = File(documentId).canonicalPath
            child == parent || child.startsWith("$parent/")
        }.getOrDefault(false)
    }

    private fun includeFile(result: MatrixCursor, file: File) {
        var flags = 0
        if (file.isDirectory) {
            if (file.canWrite()) flags = flags or Document.FLAG_DIR_SUPPORTS_CREATE
        } else if (file.canWrite()) {
            flags = flags or Document.FLAG_SUPPORTS_WRITE
        }
        if (file.parentFile?.canWrite() == true) {
            flags = flags or Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME
        }
        val mime = if (file.isDirectory) {
            Document.MIME_TYPE_DIR
        } else {
            val ext = file.extension.lowercase()
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
        result.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, file.absolutePath)
            add(Document.COLUMN_DISPLAY_NAME, file.name.ifBlank { "OpenCode" })
            add(Document.COLUMN_SIZE, if (file.isFile) file.length() else 0L)
            add(Document.COLUMN_MIME_TYPE, mime)
            add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
            add(Document.COLUMN_FLAGS, flags)
        }
    }
}
