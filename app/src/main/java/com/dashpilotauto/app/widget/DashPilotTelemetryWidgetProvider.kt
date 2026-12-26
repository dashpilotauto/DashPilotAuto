package com.dashpilotauto.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.RemoteViews
import com.dashpilotauto.app.MainActivity
import com.dashpilotauto.app.R
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.DashPilotStateHolder
import com.dashpilotauto.app.engine.UiDesignStyle
import java.util.Locale

class DashPilotTelemetryWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val realSnap = com.dashpilotauto.app.engine.WidgetRealDataBridge.loadSnapshot(context)
        AppPrefs.init(context)
        DashPilotStateHolder.initContext(context)
        appWidgetIds.forEach { id ->
            renderWidget(context, appWidgetManager, id)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        AppPrefs.init(context)
        DashPilotStateHolder.initContext(context)
        renderWidget(context, appWidgetManager, appWidgetId)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        AppPrefs.init(context)
        DashPilotStateHolder.initContext(context)
        when (intent.action) {
            ACTION_TEL_WIDGET_PROFILE -> {
                val st = DashPilotStateHolder.state.value
                if (st.profiles.isNotEmpty()) {
                    val next = (st.activeProfileIndex + 1).mod(st.profiles.size)
                    DashPilotStateHolder.selectProfile(next)
                }
            }
            ACTION_TEL_WIDGET_TOGGLE -> {
                DashPilotStateHolder.toggleKillSwitchPause()
                val pausedNow = DashPilotStateHolder.state.value.isPausedByKillSwitch
                AppPrefs.setBotPaused(context, pausedNow)
            }
        }
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, DashPilotTelemetryWidgetProvider::class.java))
        if (ids.isNotEmpty()) {
            onUpdate(context, mgr, ids)
        }
    }

    companion object {
        const val ACTION_TEL_WIDGET_PROFILE = "com.dashpilotauto.app.action.TEL_WIDGET_PROFILE"
        const val ACTION_TEL_WIDGET_TOGGLE = "com.dashpilotauto.app.action.TEL_WIDGET_TOGGLE"

        fun triggerGlobalUpdate(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, DashPilotTelemetryWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, DashPilotTelemetryWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        }

        fun renderWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val ui = DashPilotStateHolder.state.value
            val isIos = ui.theme.widgetDesignStyle == UiDesignStyle.IPHONE_IOS
            val isLight = ui.theme.isLightMode

            val views = RemoteViews(context.packageName, R.layout.widget_shift_telemetry)
            views.setInt(
                R.id.tel_widget_root,
                "setBackgroundColor",
                if (isLight) Color.parseColor("#F8FAFC") else Color.parseColor("#090D16")
            )
            views.setTextColor(
                R.id.tel_widget_title,
                if (isIos) Color.parseColor("#EA580C") else Color.parseColor("#38BDF8")
            )
            views.setTextColor(
                R.id.tel_widget_stats,
                if (isLight) Color.parseColor("#0F172A") else Color.parseColor("#F8FAFC")
            )

            views.setTextViewText(
                R.id.tel_widget_title,
                if (isIos) "JORNADA • iOS" else "JORNADA • ONE UI 9"
            )
            views.setTextViewText(R.id.tel_widget_ar, "AR100: ${ui.rolling100ArPercent}%")
            views.setTextViewText(
                R.id.tel_widget_stats,
                "Aceptadas: ${ui.dailyAutoAcceptedCount} • Rechazadas: ${ui.dailyDeclinedCount}\n" +
                        "Millas: ${String.format(Locale.US, "%.1f", ui.totalAcceptedMiles)} mi • " +
                        "Neto: $${String.format(Locale.US, "%.2f", ui.estimatedDailyNetProfit)}"
            )
            views.setTextViewText(R.id.tel_widget_profile_btn, ui.activeProfile.name)
            views.setTextViewText(
                R.id.tel_widget_toggle_btn,
                if (ui.isPausedByKillSwitch) "Reanudar" else "Pausar"
            )

            val openPi = PendingIntent.getActivity(
                context,
                501,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.tel_widget_root, openPi)

            val profPi = PendingIntent.getBroadcast(
                context,
                502,
                Intent(context, DashPilotTelemetryWidgetProvider::class.java).apply { action = ACTION_TEL_WIDGET_PROFILE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.tel_widget_profile_btn, profPi)

            val togPi = PendingIntent.getBroadcast(
                context,
                503,
                Intent(context, DashPilotTelemetryWidgetProvider::class.java).apply { action = ACTION_TEL_WIDGET_TOGGLE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.tel_widget_toggle_btn, togPi)

            val realSnap = com.dashpilotauto.app.engine.WidgetRealDataBridge.loadSnapshot(context)
            views.setTextViewText(R.id.tel_widget_title, realSnap.earningsFormatted() + " · " + realSnap.rankBadge())
            views.setTextViewText(R.id.tel_widget_ar, "${realSnap.todayAcceptedCount} órd. · " + realSnap.dpmFormatted() + " · " + realSnap.activePresetLabel)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}