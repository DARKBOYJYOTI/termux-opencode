package com.darkboyjyoti.opencode.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SafeFileDeletionTest {
    @Test fun recursiveDeleteDoesNotFollowSymlinksToExternalTarget() {
        val tempRoot = Files.createTempDirectory("safe-delete-test").toFile()
        val externalTarget = File(tempRoot, "external-target").apply { mkdirs() }
        val sentinel = File(externalTarget, "keep.txt").apply { writeText("keep") }
        val tree = File(tempRoot, "rootfs").apply { mkdirs() }
        val storageDir = File(tree, "root/storage").apply { mkdirs() }
        val nested = File(storageDir, "shared")
        Files.createSymbolicLink(nested.toPath(), externalTarget.toPath())

        try {
            deleteRecursivelyNoFollow(tree)

            assertFalse("tree should be deleted", tree.exists())
            assertTrue("external target must survive", externalTarget.isDirectory)
            assertTrue("external sentinel must survive", sentinel.exists())
            assertFalse("symlink itself should be deleted", nested.exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
