package com.darkboyjyoti.opencode.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.darkboyjyoti.opencode.MainActivity
import com.darkboyjyoti.opencode.R
import com.darkboyjyoti.opencode.assist.QuickAssistActivity

/**
 * Compact Home Screen Widget for OpenCode:
 * - Logo tap: opens full OpenCode app
 * - "Ask OpenCode…" bar tap: opens lightweight floating QuickAssist bottom-sheet with text keyboard ready
 * - Mic button tap: opens QuickAssist bottom-sheet and immediately starts voice recording
 */
class OpenCodeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_opencode_chat)

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPi = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 1,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val textChatIntent = Intent(context, QuickAssistActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(QuickAssistActivity.EXTRA_START_VOICE, false)
            }
            val textChatPi = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 2,
                textChatIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val voiceChatIntent = Intent(context, QuickAssistActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(QuickAssistActivity.EXTRA_START_VOICE, true)
            }
            val voiceChatPi = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 3,
                voiceChatIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            views.setOnClickPendingIntent(R.id.widget_logo, openAppPi)
            views.setOnClickPendingIntent(R.id.widget_ask_bar, textChatPi)
            views.setOnClickPendingIntent(R.id.widget_mic_btn, voiceChatPi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
