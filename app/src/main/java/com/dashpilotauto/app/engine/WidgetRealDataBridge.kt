package com.dashpilotauto.app.engine

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.dashpilotauto.app.data.AppPrefs
import java.util.Calendar
import java.util.Locale

data class WidgetRealSnapshot(
    val todayEarnings: Double,
    val todayAcceptedCount: Int,
    val todayAvgDpm: Double,
    val level: Int,
    val tierSymbol: String,
    val tierTitle: String,
    val streak: Int,
    val activePresetLabel: String
) {
    fun earningsFormatted(): String = String.format(Locale.US, "$%.2f", todayEarnings)
    fun dpmFormatted(): String = String.format(Locale.US, "$%.2f/mi", todayAvgDpm)
    fun rankBadge(): String = "$tierSymbol Nv.$level · ${tierTitle.replace("Diamante ", "")}"
}

object WidgetRealDataBridge {
    fun loadSnapshot(context: Context): WidgetRealSnapshot {
        val ctx = context.applicationContext
        AppPrefs.init(ctx)
        DriverGamificationEngine.init(ctx)
        MasterConfigAndBackupEngine.init(ctx)

        val todayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val todayAccepted = AppPrefs.historyRecords.value.filter {
            it.accepted && it.timestampMs >= todayStart
        }
        val earnings = todayAccepted.sumOf { it.payout }
        val miles = todayAccepted.sumOf { it.miles }
        val avgDpm = if (miles > 0.05) earnings / miles else 0.0

        val gamif = DriverGamificationEngine.state.value
        val preset = MasterConfigAndBackupEngine.state.value.activePreset

        return WidgetRealSnapshot(
            todayEarnings = earnings,
            todayAcceptedCount = todayAccepted.size,
            todayAvgDpm = avgDpm,
            level = gamif.level,
            tierSymbol = gamif.tier.symbol,
            tierTitle = gamif.tier.title,
            streak = gamif.currentStreak,
            activePresetLabel = "${preset.emoji} ${preset.label}"
        )
    }

    fun requestAllWidgetsRefresh(context: Context) {
        val ctx = context.applicationContext
        val mgr = AppWidgetManager.getInstance(ctx)
        val providerClasses = listOf(
            "com.dashpilotauto.app.widget.DashPilotAcceptedWidgetProvider",
            "com.dashpilotauto.app.widget.DashPilotGateWidgetProvider",
            "com.dashpilotauto.app.widget.DashPilotTelemetryWidgetProvider"
        )
        providerClasses.forEach { clsName ->
            runCatching {
                val cls = Class.forName(clsName)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, cls))
                if (ids.isNotEmpty()) {
                    val intent = Intent(ctx, cls).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    ctx.sendBroadcast(intent)
                }
            }
        }
    }
}
