package com.darkboyjyoti.opencode.data

import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

/**
 * Deletes a file or directory tree without following symbolic links.
 * Kotlin's File.deleteRecursively() follows links and can wipe external targets such as /sdcard.
 */
internal fun deleteRecursivelyNoFollow(file: File) {
    val start = file.toPath()
    if (!Files.exists(start, LinkOption.NOFOLLOW_LINKS)) return
    Files.walkFileTree(start, object : SimpleFileVisitor<Path>() {
        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
            Files.deleteIfExists(file)
            return FileVisitResult.CONTINUE
        }

        override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
            if (exc != null) throw exc
            Files.deleteIfExists(dir)
            return FileVisitResult.CONTINUE
        }
    })
}
