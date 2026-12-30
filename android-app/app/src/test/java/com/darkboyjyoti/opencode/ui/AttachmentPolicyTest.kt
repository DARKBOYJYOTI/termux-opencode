package com.darkboyjyoti.opencode.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachmentPolicyTest {
    @Test fun pathsResolveAgainstSessionAndEncodeReservedCharactersOnce() {
        assertEquals("file:///project/src/a%20%23.kt", serverFileUri("/project", "src/a #.kt"))
        assertEquals("file:///tmp/a%20b", serverFileUri("/project", "file:///tmp/a%20b"))
        assertEquals("file:///tmp/x", serverFileUri("/project", "/tmp/x"))
        assertEquals("file:///C:/work/main.kt", serverFileUri("C:\\work", "main.kt"))
        assertTrue(runCatching { serverFileUri("", "relative") }.isFailure)
    }
}
