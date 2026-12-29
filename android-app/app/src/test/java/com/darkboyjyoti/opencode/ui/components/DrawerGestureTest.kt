package com.darkboyjyoti.opencode.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerGestureTest {
    @Test fun openingMovesOnTheFirstDragSample() {
        assertEquals(9f, drawerStartDelta(31f, 3f, 22f, false)!!, 0.001f)
    }

    @Test fun closingKeepsTheSignedDistancePastSlop() {
        assertEquals(-14f, drawerStartDelta(-36f, 4f, 22f, true)!!, 0.001f)
    }

    @Test fun tapsVerticalMovesAndWrongDirectionsAreIgnored() {
        assertNull(drawerStartDelta(22f, 0f, 22f, false))
        assertNull(drawerStartDelta(25f, 20f, 22f, false))
        assertNull(drawerStartDelta(-27f, 40f, 22f, true))
        assertNull(drawerStartDelta(-45f, 0f, 22f, false))
        assertNull(drawerStartDelta(45f, 0f, 22f, true))
    }

    @Test fun slowReleaseUsesMidpointAndFastReleaseUsesDirection() {
        assertFalse(shouldOpenDrawer(0.49f, 200f, 700f))
        assertTrue(shouldOpenDrawer(0.5f, -200f, 700f))
        assertTrue(shouldOpenDrawer(0.1f, 700f, 700f))
        assertFalse(shouldOpenDrawer(0.9f, -700f, 700f))
    }
}
