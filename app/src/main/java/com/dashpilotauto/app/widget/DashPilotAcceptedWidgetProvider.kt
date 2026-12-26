package com.dashpilotauto.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import com.dashpilotauto.app.MainActivity
import com.dashpilotauto.app.R
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.DashPilotStateHolder
import com.dashpilotauto.app.engine.UiDesignStyle
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DashPilotAcceptedWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val realSnap = com.dashpilotauto.app.engine.WidgetRealDataBridge.loadSnapshot(context)
        AppPrefs.init(context)
        DashPilotStateHolder.initContext(context)
        appWidgetIds.forEach { id ->
            val opts = appWidgetManager.getAppWidgetOptions(id)
            renderWidget(context, appWidgetManager, id, opts)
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
        renderWidget(context, appWidgetManager, appWidgetId, newOptions)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        AppPrefs.init(context)
        DashPilotStateHolder.initContext(context)
        when (intent.action) {
            ACTION_WIDGET_PAUSE -> {
                DashPilotStateHolder.toggleKillSwitchPause()
                val pausedNow = DashPilotStateHolder.state.value.isPausedByKillSwitch
                AppPrefs.setBotPaused(context, pausedNow)
                Toast.makeText(
                    context,
                    if (pausedNow) "Piloto pausado desde widget" else "Piloto activo desde widget",
                    Toast.LENGTH_SHORT
                ).show()
            }
            ACTION_WIDGET_RAIN -> {
                DashPilotStateHolder.toggleRainNightMode()
                Toast.makeText(context, "Modo Lluvia/Noche alternado", Toast.LENGTH_SHORT).show()
            }
            ACTION_WIDGET_GATE -> {
                val topCode = DashPilotStateHolder.state.value.gateRecords.firstOrNull()?.gateCode
                    ?: DashPilotAdvancedStore.getAllSavedGatePins(context).firstOrNull()?.pinCode
                if (!topCode.isNullOrBlank() && topCode != "N/A") {
                    DashPilotStateHolder.copyGateCodeToClipboard(context, topCode)
                    if (!AppPrefs.bubbleSilentAllFlow.value && AppPrefs.isAutoReadVoiceEnabled(context)) {
                        DashPilotStateHolder.speak("Portón $topCode copiado")
                    }
                    Toast.makeText(context, "Portón $topCode copiado", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Sin código de portón guardado", Toast.LENGTH_SHORT).show()
                }
            }
        }
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, DashPilotAcceptedWidgetProvider::class.java))
        if (ids.isNotEmpty()) {
            onUpdate(context, mgr, ids)
        }
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.dashpilotauto.app.action.REFRESH_WIDGET"
        const val ACTION_WIDGET_PAUSE = "com.dashpilotauto.app.action.WIDGET_PAUSE"
        const val ACTION_WIDGET_RAIN = "com.dashpilotauto.app.action.WIDGET_RAIN"
        const val ACTION_WIDGET_GATE = "com.dashpilotauto.app.action.WIDGET_GATE"

        fun triggerGlobalUpdate(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, DashPilotAcceptedWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, DashPilotAcceptedWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
                DashPilotGateWidgetProvider.triggerGlobalUpdate(context)
                DashPilotTelemetryWidgetProvider.triggerGlobalUpdate(context)
            }
        }

        fun renderWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle? = null
        ) {
            val ui = DashPilotStateHolder.state.value
            val widgetStyle = ui.theme.widgetDesignStyle
            val isIos = widgetStyle == UiDesignStyle.IPHONE_IOS
            val isLight = ui.theme.isLightMode

            val minHeightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140) ?: 140
            val minWidthDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) ?: 250
            val isSmallHeight = minHeightDp < 115
            val isNarrowWidth = minWidthDp < 210

            val views = RemoteViews(context.packageName, R.layout.widget_accepted_orders)

            val bgHex = when {
                isIos && isLight -> Color.parseColor("#F8FAFC")
                isIos && !isLight -> Color.parseColor("#111318")
                !isIos && isLight -> Color.parseColor("#EEF2FF")
                else -> Color.parseColor("#090D16")
            }
            val titleColor = if (isIos) Color.parseColor("#EA580C") else Color.parseColor("#38BDF8")
            val amountColor = if (isLight) Color.parseColor("#15803D") else Color.parseColor("#22C55E")
            val textColor = if (isLight) Color.parseColor("#0F172A") else Color.parseColor("#F1F5F9")
            val metaColor = if (isLight) Color.parseColor("#475569") else Color.parseColor("#94A3B8")

            views.setInt(R.id.widget_root, "setBackgroundColor", bgHex)
            views.setTextColor(R.id.widget_brand_title, titleColor)
            views.setTextColor(R.id.widget_theme_badge, metaColor)
            views.setTextColor(R.id.widget_total_amount, amountColor)
            views.setTextColor(R.id.widget_orders_count, textColor)
            views.setTextColor(R.id.widget_orders_list, textColor)
            views.setTextColor(R.id.widget_footer_meta, metaColor)

            views.setTextViewText(
                R.id.widget_brand_title,
                if (isIos) "DASHPILOT • iOS" else "DASHPILOT • ONE UI 9"
            )
            views.setTextViewText(
                R.id.widget_theme_badge,
                if (ui.isPausedByKillSwitch) "PAUSADO" else "ACTIVO"
            )
            views.setTextViewText(
                R.id.widget_total_amount,
                "$${String.format(Locale.US, "%.2f", ui.dailyAutoAcceptedEarnings)}"
            )
            views.setTextViewText(
                R.id.widget_orders_count,
                "${ui.dailyAutoAcceptedCount} aceptadas"
            )

            val maxItems = when {
                isSmallHeight -> 1
                ui.theme.widgetCompactMode -> 3
                minHeightDp >= 210 -> 7
                else -> 5
            }
            val fmt = SimpleDateFormat("HH:mm", Locale.US)
            val acceptedList = ui.decisionHistory
                .filter { it.actionLabel == "ACEPTADA" }
                .take(maxItems)

            views.setViewVisibility(
                R.id.widget_orders_list,
                if (!ui.theme.widgetShowList) View.GONE else View.VISIBLE
            )
            views.setViewVisibility(
                R.id.widget_actions_bar,
                if (isSmallHeight && isNarrowWidth) View.GONE else View.VISIBLE
            )

            val listText = if (acceptedList.isEmpty()) {
                "Aún no hay órdenes aceptadas."
            } else {
                acceptedList.mapIndexed { idx, item ->
                    val payStr = item.payout?.let { "$${String.format(Locale.US, "%.2f", it)}" } ?: "--"
                    val miStr = item.miles?.let { "${String.format(Locale.US, "%.1f", it)}mi" } ?: ""
                    val hr = fmt.format(Date(item.timestampMillis))
                    "${idx + 1}. ${item.merchantName} • $payStr $miStr ($hr)"
                }.joinToString("\n")
            }
            views.setTextViewText(R.id.widget_orders_list, listText)
            views.setTextViewText(
                R.id.widget_footer_meta,
                "Neto: $${String.format(Locale.US, "%.2f", ui.estimatedDailyNetProfit)} • AR100: ${ui.rolling100ArPercent}%"
            )

            val openAppIntent = PendingIntent.getActivity(
                context,
                301,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppIntent)

            fun broadcastPi(actionName: String, reqCode: Int): PendingIntent {
                val intent = Intent(context, DashPilotAcceptedWidgetProvider::class.java).apply {
                    action = actionName
                }
                return PendingIntent.getBroadcast(
                    context,
                    reqCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }

            views.setOnClickPendingIntent(R.id.widget_pause_btn, broadcastPi(ACTION_WIDGET_PAUSE, 303))
            views.setOnClickPendingIntent(R.id.widget_rain_btn, broadcastPi(ACTION_WIDGET_RAIN, 304))
            views.setOnClickPendingIntent(R.id.widget_gate_btn, broadcastPi(ACTION_WIDGET_GATE, 305))
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, broadcastPi(ACTION_REFRESH_WIDGET, 302))

            val realSnap = com.dashpilotauto.app.engine.WidgetRealDataBridge.loadSnapshot(context)
            views.setTextViewText(R.id.widget_brand_title, realSnap.earningsFormatted() + " · " + realSnap.rankBadge())
            views.setTextViewText(R.id.widget_theme_badge, "${realSnap.todayAcceptedCount} órd. · " + realSnap.dpmFormatted() + " · " + realSnap.activePresetLabel)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}