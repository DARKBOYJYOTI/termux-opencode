package com.darkboyjyoti.opencode.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationNavigationTest {
    @Test fun openAppIntentReusesExistingMainActivity() {
        // Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP
        assertEquals(0x20000000 or 0x04000000, OPEN_APP_LAUNCH_FLAGS)
    }
}
