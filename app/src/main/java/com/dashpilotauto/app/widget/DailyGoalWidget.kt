package com.dashpilotauto.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.dashpilotauto.app.MainActivity
import com.dashpilotauto.app.R

class DailyGoalWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            earned: Double = 0.0,
            goal: Double = 200.0
        ) {
            val pct = if (goal > 0.0) ((earned / goal) * 100.0).toInt().coerceIn(0, 999) else 0
            val views = RemoteViews(context.packageName, R.layout.widget_daily_goal)
            views.setTextViewText(R.id.tvGoalPercent, "$pct%")
            views.setTextViewText(R.id.tvGoalAmount, "$${"%.0f".format(earned)} / $${"%.0f".format(goal)}")

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context, 201, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_goal_root, openPi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
