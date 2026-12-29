package com.darkboyjyoti.opencode.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoFollowTest {
    @Test fun touchAndReleaseDoNotFollowEvenIfAlreadyAtEnd() {
        val follow = AutoFollow(true)
        follow.touch()
        assertFalse(follow.enabled)
        follow.release()
        follow.settle(atEnd = true)
        assertFalse(follow.enabled)
    }

    @Test fun manuallyReturningBetweenUpdatesResumesWithoutAnArrow() {
        val follow = AutoFollow(true)
        follow.touch()
        follow.drag(35f)
        follow.release()
        follow.settle(atEnd = false)
        assertFalse(follow.enabled)
        follow.touch()
        follow.drag(-92f)
        follow.release()
        follow.settle(atEnd = true)
        assertTrue(follow.enabled)
    }

    @Test fun flingReachingEndAfterReleaseResumes() {
        val follow = AutoFollow(false)
        follow.touch()
        follow.drag(-12f)
        follow.release()
        assertFalse(follow.enabled)
        follow.settle(atEnd = true)
        assertTrue(follow.enabled)
    }

    @Test fun reversingDirectionKeepsTheReaderPaused() {
        val follow = AutoFollow(true)
        follow.touch()
        follow.drag(-55f)
        follow.drag(22f)
        follow.release()
        follow.settle(atEnd = false)
        follow.settle(atEnd = true)
        assertFalse(follow.enabled)
    }

    @Test fun shortContentAndExactEndCountButOneHiddenPixelDoesNot() {
        assertTrue(contentEndReached(50, 260))
        assertTrue(contentEndReached(260, 260))
        assertFalse(contentEndReached(261, 260))
    }

    @Test fun newestFirstSheetStartsAtTopEvenWithLiveThinking() {
        assertEquals(0, summaryStartIndex(0, false))
        assertEquals(0, summaryStartIndex(27, false))
        assertEquals(0, summaryStartIndex(27, true))
    }

    @Test fun aTouchInOneViewDoesNotPauseAnotherView() {
        val chat = AutoFollow(true)
        val sheet = AutoFollow(true)
        sheet.touch()
        sheet.release()
        assertTrue(chat.enabled)
        assertFalse(sheet.enabled)
        sheet.resume()
        assertTrue(sheet.enabled)
    }

    @Test fun reachingTheEndWhileHeldWaitsForRelease() {
        val follow = AutoFollow(false)
        follow.touch()
        follow.drag(-10f)
        follow.moved(atEnd = true)
        assertFalse(follow.enabled)
        follow.release()
        assertTrue(follow.enabled)
    }

    @Test fun contentShrinkingAfterAnIncompleteFlingDoesNotResume() {
        val follow = AutoFollow(false)
        follow.touch()
        follow.drag(-12f)
        follow.release()
        follow.settle(atEnd = false)
        follow.moved(atEnd = true)
        assertFalse(follow.enabled)
    }

    @Test fun aNewTouchCancelsPendingResumeFromThePreviousFling() {
        val follow = AutoFollow(true)
        follow.touch()
        follow.drag(-32f)
        follow.release()
        follow.touch()
        follow.settle(atEnd = true)
        follow.release()
        assertFalse(follow.enabled)
    }

    @Test fun pausingForTextSelectionStopsFollowingUntilExplicitResume() {
        val follow = AutoFollow(true)
        follow.pause()
        follow.settle(atEnd = true)
        assertFalse(follow.enabled)
        follow.resume()
        assertTrue(follow.enabled)
    }

    @Test fun endingATurnPausesFollowUntilTheNextPromptResumesIt() {
        val follow = AutoFollow(false)
        follow.resume()
        assertTrue(follow.enabled)
        follow.pause()
        assertFalse(follow.enabled)
        follow.settle(atEnd = true)
        assertFalse(follow.enabled)
        follow.resume()
        assertTrue(follow.enabled)
    }
}
