package com.darkboyjyoti.opencode.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class PinnedSectionTest {
    @Test fun pinnedHeaderOwnsTheTopOfTheListOnlyWhenPinnedChatsExist() {
        assertEquals(
            DrawerListSection.PINNED,
            resolveDrawerListSection(
                hasPinned = true,
                activeDirBlank = false,
                hasOtherFolders = true,
                firstVisibleKey = "pin_ses_1",
                otherHeaderPassed = false,
            ),
        )
        assertEquals(
            DrawerListSection.FOLDER,
            resolveDrawerListSection(
                hasPinned = false,
                activeDirBlank = false,
                hasOtherFolders = false,
                firstVisibleKey = "fld_ses_1",
                otherHeaderPassed = false,
            ),
        )
    }

    @Test fun scrollingPastPinnedRowsRestoresFolderThenRecentHeaders() {
        assertEquals(
            DrawerListSection.FOLDER,
            resolveDrawerListSection(
                hasPinned = true,
                activeDirBlank = false,
                hasOtherFolders = true,
                firstVisibleKey = "pinned_section_divider",
                otherHeaderPassed = false,
            ),
        )
        assertEquals(
            DrawerListSection.RECENT,
            resolveDrawerListSection(
                hasPinned = true,
                activeDirBlank = false,
                hasOtherFolders = true,
                firstVisibleKey = "oth_ses_9",
                otherHeaderPassed = true,
            ),
        )
    }

    @Test fun blankActiveDirectoryUsesRecentForUnpinnedRows() {
        assertEquals(
            DrawerListSection.RECENT,
            resolveDrawerListSection(
                hasPinned = false,
                activeDirBlank = true,
                hasOtherFolders = false,
                firstVisibleKey = "fld_ses_2",
                otherHeaderPassed = false,
            ),
        )
        assertEquals(
            DrawerListSection.PINNED,
            resolveDrawerListSection(
                hasPinned = true,
                activeDirBlank = true,
                hasOtherFolders = false,
                firstVisibleKey = "pin_ses_2",
                otherHeaderPassed = false,
            ),
        )
    }
}
