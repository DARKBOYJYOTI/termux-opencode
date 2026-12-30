package com.darkboyjyoti.opencode.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTimelineLayoutTest {
    @Test fun timelineNodeCentersOnRowHeight() {
        assertEquals(48f, activityTimelineNodeCenterY(96f), 0.001f)
        assertEquals(22f, activityTimelineNodeCenterY(44f), 0.001f)
    }

    @Test fun timelineRowsUseSymmetricVerticalPadding() {
        assertTrue(ACTIVITY_TIMELINE_ROW_VERTICAL_PADDING_DP > 0)
        assertEquals(ACTIVITY_TIMELINE_ROW_VERTICAL_PADDING_DP, activityTimelineContentTopPaddingDp())
        assertEquals(ACTIVITY_TIMELINE_ROW_VERTICAL_PADDING_DP, activityTimelineContentBottomPaddingDp())
    }

    @Test fun timelineHeaderKeepsOriginalStartWhileRowsShareTextColumn() {
        assertEquals(34, ACTIVITY_TIMELINE_HEADER_START_DP)
        assertEquals(
            ACTIVITY_TIMELINE_TEXT_START_DP,
            ACTIVITY_TIMELINE_RAIL_WIDTH_DP +
                ACTIVITY_TIMELINE_TEXT_GAP_DP +
                ACTIVITY_TIMELINE_INNER_HORIZONTAL_PADDING_DP,
        )
    }
}
