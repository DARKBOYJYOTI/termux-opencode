package com.darkboyjyoti.opencode.data

import android.content.Context
import android.content.Intent
import com.darkboyjyoti.opencode.MainActivity

/** Reuse the existing MainActivity instead of stacking a second app instance. */
internal const val OPEN_APP_LAUNCH_FLAGS =
    Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP

internal fun openMainActivityIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = OPEN_APP_LAUNCH_FLAGS
    }
