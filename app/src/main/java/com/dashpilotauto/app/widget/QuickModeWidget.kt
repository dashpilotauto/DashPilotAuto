package com.dashpilotauto.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.dashpilotauto.app.MainActivity
import com.dashpilotauto.app.R

class QuickModeWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        const val ACTION_QUICK_PAUSE = "com.dashpilotauto.app.widget.ACTION_QUICK_PAUSE"
        const val ACTION_QUICK_HOME = "com.dashpilotauto.app.widget.ACTION_QUICK_HOME"
        const val ACTION_QUICK_PANIC = "com.dashpilotauto.app.widget.ACTION_QUICK_PANIC"

        fun updateWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_mode)

            fun bindAction(viewId: Int, action: String, reqCode: Int) {
                val intent = Intent(context, MainActivity::class.java).apply {
                    this.action = action
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                val pi = PendingIntent.getActivity(
                    context, reqCode, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(viewId, pi)
            }

            bindAction(R.id.btnQuickPause, ACTION_QUICK_PAUSE, 301)
            bindAction(R.id.btnQuickHome, ACTION_QUICK_HOME, 302)
            bindAction(R.id.btnQuickPanic, ACTION_QUICK_PANIC, 303)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
