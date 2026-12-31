package com.darkboyjyoti.opencode.ui

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileUploadPolicyTest {
    @Test fun safeUploadNameRemovesSeparatorsAndTraversal() {
        assertEquals("report.pdf", safeUploadName("  report.pdf  "))
        assertEquals(".._secret", safeUploadName("../secret"))
        assertEquals("file", safeUploadName(".."))
        assertEquals("file", safeUploadName(""))
        assertEquals("a_b_c", safeUploadName("a/b\\c", fallback = "x"))
        assertEquals("line_break", safeUploadName("line\nbreak"))
    }

    @Test fun joinUploadPathHandlesPosixAndWindowsRoots() {
        assertEquals("/home/u/proj/assets/a.png", joinUploadPath("/home/u/proj", listOf("assets", "a.png"), false))
        assertEquals("/home/u/proj/a.png", joinUploadPath("/home/u/proj/", listOf("a.png"), false))
        assertEquals("/a.png", joinUploadPath("/", listOf("a.png"), false))
        assertEquals("C:\\proj\\assets\\a.png", joinUploadPath("C:\\proj", listOf("assets", "a.png"), true))
        assertEquals("C:\\a.png", joinUploadPath("C:\\", listOf("a.png"), true))
        assertEquals("relative/a.png", joinUploadPath("", listOf("relative", "a.png"), false))
    }

    @Test fun uniqueUploadNamePreservesExtension() {
        assertEquals("report (1).pdf", uniqueUploadName("report.pdf", false, 1))
        assertEquals("report (2).pdf", uniqueUploadName("report.pdf", false, 2))
        assertEquals("archive.tar (1).gz", uniqueUploadName("archive.tar.gz", false, 1))
        assertEquals(".env (1)", uniqueUploadName(".env", false, 1))
        assertEquals("Makefile (1)", uniqueUploadName("Makefile", false, 1))
        assertEquals("assets (1)", uniqueUploadName("assets", true, 1))
        assertEquals("assets", uniqueUploadName("assets", true, 0))
    }

    @Test fun uploadLabelsShowFilesAndFolderWithoutSubfolderCount() {
        assertEquals("1 file", uploadFileCountLabel(1))
        assertEquals("3 files", uploadFileCountLabel(3))
        assertEquals("a, b, c +1 more", uploadFileNamesPreview(listOf("a", "b", "c", "d"), maxNames = 3))
        assertEquals("a, b", uploadFileNamesPreview(listOf("a", "b")))
        assertEquals("1 folder: assets", uploadFolderSummary("assets"))
    }

    @Test fun resolveUploadTargetPathHonorsPolicyAndCandidateOrder() = runBlocking {
        val existing = setOf("/p/a.txt", "/p/a (1).txt")
        val probes = mutableListOf<String>()
        val exists: suspend (String) -> Boolean = { path ->
            probes += path
            path in existing
        }
        assertEquals(
            "/p/a.txt",
            resolveUploadTargetPath("/p", "a.txt", UploadConflictPolicy.REPLACE, false, false, exists),
        )
        assertNull(resolveUploadTargetPath("/p", "a.txt", UploadConflictPolicy.SKIP, false, false, exists))
        assertEquals(
            "/p/a (2).txt",
            resolveUploadTargetPath("/p", "a.txt", UploadConflictPolicy.KEEP_BOTH, false, false, exists),
        )
        assertEquals(
            listOf("/p/a.txt", "/p/a.txt", "/p/a.txt", "/p/a (1).txt", "/p/a (2).txt"),
            probes,
        )
    }

    @Test fun resolveUploadTargetPathReturnsDirectPathWhenMissing() = runBlocking {
        val probes = mutableListOf<String>()
        val exists: suspend (String) -> Boolean = { path ->
            probes += path
            false
        }
        assertEquals(
            "/p/new.txt",
            resolveUploadTargetPath("/p", "new.txt", UploadConflictPolicy.SKIP, false, false, exists),
        )
        assertEquals(listOf("/p/new.txt"), probes)
    }

    @Test fun existingFolderRootGetsUniqueNameOnlyForKeepBoth() = runBlocking {
        val existing = setOf("/p/assets", "/p/assets (1)")
        val exists: suspend (String) -> Boolean = { it in existing }
        assertEquals(
            UploadRootResolution("/p/assets", true),
            resolveUploadRootDir("/p", "assets", UploadConflictPolicy.REPLACE, false, exists),
        )
        assertEquals(
            UploadRootResolution("/p/assets", true),
            resolveUploadRootDir("/p", "assets", UploadConflictPolicy.SKIP, false, exists),
        )
        assertEquals(
            UploadRootResolution("/p/assets (2)", false),
            resolveUploadRootDir("/p", "assets", UploadConflictPolicy.KEEP_BOTH, false, exists),
        )
        assertEquals(
            UploadRootResolution("/p/new", false),
            resolveUploadRootDir("/p", "new", UploadConflictPolicy.KEEP_BOTH, false, exists),
        )
    }

    @Test fun chunkLimitIsSmallerForWindows() {
        assertEquals(64 * 1024, uploadChunkLimitBytes(false))
        assertEquals(4 * 1024, uploadChunkLimitBytes(true))
    }

    @Test fun tempPathStaysBesideFinalFile() {
        assertEquals("/p/.opencode-upload-token.part", uploadTempPath("/p/a.txt", false, "token"))
        assertEquals("C:\\p\\.opencode-upload-token.part", uploadTempPath("C:\\p\\a.txt", true, "token"))
        assertEquals(".opencode-upload-token.part", uploadTempPath("a.txt", false, "token"))
    }

    @Test fun posixCommandsQuoteSpacesAndSingleQuotes() {
        val path = "/home/me/proj/it's here"
        val quoted = "'/home/me/proj/it'\\''s here'"
        assertTrue(posixExistsCommand(path).contains(quoted))
        assertTrue(posixMkdirCommand(path).contains("mkdir -p -- $quoted && [ -d $quoted ]"))
        assertTrue(
            posixUploadChunkCommand("/tmp/.part", "QUJD", append = false)
                .contains("printf '%s' 'QUJD' | base64 -d > '/tmp/.part'"),
        )
        assertTrue(
            posixUploadChunkCommand("/tmp/.part", "QUJD", append = true)
                .contains(">> '/tmp/.part'"),
        )
        assertTrue(
            posixFinalizeUploadCommand("/tmp/.part", "/p/a b.txt")
                .contains("mv -f -- '/tmp/.part' '/p/a b.txt'"),
        )
        assertEquals("rm -f -- '/tmp/.part'", posixCleanupUploadCommand("/tmp/.part"))
        assertEquals(": > '/tmp/.part'", posixCreateEmptyUploadCommand("/tmp/.part"))
    }

    @Test fun windowsCommandsUsePowerShellSingleQuotes() {
        assertEquals("'C:\\p\\O''Brien.txt'", powershellSingleQuote("C:\\p\\O'Brien.txt"))
        val exists = windowsExistsCommand("C:\\p\\O'Brien.txt")
        assertTrue(exists.startsWith("powershell -NoProfile -Command \""))
        assertTrue(exists.contains("Test-Path -LiteralPath 'C:\\p\\O''Brien.txt'"))
        assertTrue(exists.contains(UPLOAD_EXISTS_MARKER))

        val append = uploadChunkCommand("C:\\t.part", "QUJD", append = true, isWindows = true)
        assertTrue(append.contains("[IO.FileMode]::Append"))
        assertTrue(append.contains("[Convert]::FromBase64String('QUJD')"))
        assertTrue(
            windowsFinalizeUploadCommand("C:\\t.part", "C:\\a.txt")
                .contains("[IO.File]::Copy('C:\\t.part', 'C:\\a.txt', \\\$true)"),
        )
        assertTrue(windowsCreateEmptyUploadCommand("C:\\t.part").contains("[byte[]]@()"))
    }

    @Test fun uploadResultMessageReportsOutcome() {
        assertEquals("Upload cancelled", uploadResultMessage(UploadKind.FILES, null, 1, 0, 0, cancelled = true))
        assertTrue(uploadResultMessage(UploadKind.FILES, null, 2, 1, 0, cancelled = false).contains("Uploaded 2"))
        assertTrue(uploadResultMessage(UploadKind.FOLDER, "assets", 3, 0, 0, cancelled = false).contains("assets"))
        assertEquals("Upload failed: denied", uploadResultMessage(UploadKind.FILES, null, 0, 0, 0, cancelled = false, error = "denied"))
    }
}
