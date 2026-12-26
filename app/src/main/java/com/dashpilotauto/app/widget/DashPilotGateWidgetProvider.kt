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
import android.widget.Toast
import com.dashpilotauto.app.MainActivity
import com.dashpilotauto.app.R
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.DashPilotStateHolder
import com.dashpilotauto.app.engine.UiDesignStyle
import com.dashpilotauto.app.util.DashPilotAdvancedStore

class DashPilotGateWidgetProvider : AppWidgetProvider() {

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
        if (intent.action == ACTION_GATE_WIDGET_COPY) {
            val topCode = DashPilotStateHolder.state.value.gateRecords.firstOrNull()?.gateCode
                ?: DashPilotAdvancedStore.getAllSavedGatePins(context).firstOrNull()?.pinCode
            if (!topCode.isNullOrBlank() && topCode != "N/A") {
                DashPilotStateHolder.copyGateCodeToClipboard(context, topCode)
                if (!AppPrefs.bubbleSilentAllFlow.value && AppPrefs.isAutoReadVoiceEnabled(context)) {
                    DashPilotStateHolder.speak("Portón $topCode copiado")
                }
                Toast.makeText(context, "Portón $topCode copiado", Toast.LENGTH_SHORT).show()
            }
        }
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, DashPilotGateWidgetProvider::class.java))
        if (ids.isNotEmpty()) {
            onUpdate(context, mgr, ids)
        }
    }

    companion object {
        const val ACTION_GATE_WIDGET_COPY = "com.dashpilotauto.app.action.GATE_WIDGET_COPY"

        fun triggerGlobalUpdate(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, DashPilotGateWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, DashPilotGateWidgetProvider::class.java).apply {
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
            val topGate = ui.gateRecords.firstOrNull()
            val fallbackPin = DashPilotAdvancedStore.getAllSavedGatePins(context).firstOrNull()

            val views = RemoteViews(context.packageName, R.layout.widget_gate_radar)
            views.setInt(
                R.id.gate_widget_root,
                "setBackgroundColor",
                if (isLight) Color.parseColor("#FFFFFF") else Color.parseColor("#0F172A")
            )
            views.setTextColor(
                R.id.gate_widget_header,
                if (isIos) Color.parseColor("#EA580C") else Color.parseColor("#FACC15")
            )
            views.setTextColor(
                R.id.gate_widget_code,
                if (isLight) Color.parseColor("#0F172A") else Color.parseColor("#FFFFFF")
            )
            views.setTextColor(
                R.id.gate_widget_address,
                if (isLight) Color.parseColor("#475569") else Color.parseColor("#CBD5E1")
            )

            views.setTextViewText(
                R.id.gate_widget_header,
                if (isIos) "PORTONES • iOS" else "PORTONES • ONE UI 9"
            )
            views.setTextViewText(
                R.id.gate_widget_code,
                topGate?.gateCode ?: fallbackPin?.pinCode ?: "Sin código"
            )
            views.setTextViewText(
                R.id.gate_widget_address,
                topGate?.address ?: fallbackPin?.displayAddress ?: "Toca para abrir DashPilot"
            )

            val openPi = PendingIntent.getActivity(
                context,
                401,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.gate_widget_root, openPi)

            val copyPi = PendingIntent.getBroadcast(
                context,
                402,
                Intent(context, DashPilotGateWidgetProvider::class.java).apply { action = ACTION_GATE_WIDGET_COPY },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.gate_widget_copy_btn, copyPi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}