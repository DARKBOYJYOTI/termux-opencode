package com.darkboyjyoti.opencode.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachmentPolicyTest {
    @Test fun readStopsAtPerFileLimit() {
        val source = ByteArray(24).inputStream()
        assertTrue(runCatching { source.readAttachmentBytes(5) }.isFailure)
        assertEquals(18, source.available())
        assertEquals(5, ByteArray(5).inputStream().readAttachmentBytes(5).size)
    }

    @Test fun pathsResolveAgainstSessionAndEncodeReservedCharactersOnce() {
        assertEquals("file:///project/src/a%20%23.kt", serverFileUri("/project", "src/a #.kt"))
        assertEquals("file:///tmp/a%20b", serverFileUri("/project", "file:///tmp/a%20b"))
        assertEquals("file:///tmp/x", serverFileUri("/project", "/tmp/x"))
        assertEquals("file:///C:/work/main.kt", serverFileUri("C:\\work", "main.kt"))
        assertTrue(runCatching { serverFileUri("", "relative") }.isFailure)
    }
}
