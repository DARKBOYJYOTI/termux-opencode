package com.darkboyjyoti.opencode.ui.screens

internal const val ACTIVITY_TIMELINE_RAIL_WIDTH_DP = 24
internal const val ACTIVITY_TIMELINE_TEXT_GAP_DP = 10
internal const val ACTIVITY_TIMELINE_INNER_HORIZONTAL_PADDING_DP = 4
internal const val ACTIVITY_TIMELINE_ROW_VERTICAL_PADDING_DP = 6
internal const val ACTIVITY_TIMELINE_CHEVRON_SLOT_DP = 22
internal const val ACTIVITY_TIMELINE_HEADER_START_DP = 34
internal const val ACTIVITY_TIMELINE_TEXT_START_DP =
    ACTIVITY_TIMELINE_RAIL_WIDTH_DP +
        ACTIVITY_TIMELINE_TEXT_GAP_DP +
        ACTIVITY_TIMELINE_INNER_HORIZONTAL_PADDING_DP

internal fun activityTimelineNodeCenterY(rowHeightPx: Float): Float =
    rowHeightPx.coerceAtLeast(0f) / 2f

internal fun activityTimelineContentTopPaddingDp(): Int =
    ACTIVITY_TIMELINE_ROW_VERTICAL_PADDING_DP

internal fun activityTimelineContentBottomPaddingDp(): Int =
    ACTIVITY_TIMELINE_ROW_VERTICAL_PADDING_DP
