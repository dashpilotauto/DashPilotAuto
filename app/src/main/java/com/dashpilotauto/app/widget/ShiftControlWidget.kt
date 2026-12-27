package com.dashpilotauto.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.dashpilotauto.app.MainActivity
import com.dashpilotauto.app.R

class ShiftControlWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        const val ACTION_TOGGLE_SHIFT = "com.dashpilotauto.app.widget.ACTION_TOGGLE_SHIFT"

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            statsText: String = "$0.00 neto · 0.0 mi · LISTO"
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_shift_control)
            views.setTextViewText(R.id.tvShiftStats, statsText)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context, 101, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btnShiftOpen, openPi)

            val toggleIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_TOGGLE_SHIFT
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val togglePi = PendingIntent.getActivity(
                context, 102, toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btnShiftToggle, togglePi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
