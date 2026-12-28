package com.dashpilotauto.app
import android.content.Context
import android.content.ClipboardManager
import android.content.ClipData
import com.dashpilotauto.app.widget.ShiftControlWidget
import com.dashpilotauto.app.widget.QuickModeWidget
import com.dashpilotauto.app.engine.PhasesIntegrationBridge
import android.widget.Toast
import com.dashpilotauto.app.engine.OtaGlobalUpdateDialog

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.DashPilotStateHolder
import com.dashpilotauto.app.service.FloatingOfferBubbleService
import com.dashpilotauto.app.ui.DashPilotScreen
import com.dashpilotauto.app.update.AppUpdateManager
import com.dashpilotauto.app.update.UpdateAvailablePopupDialog

class MainActivity : ComponentActivity() {

    private var resumeCheckTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        handleWidgetAction(intent)
        super.onCreate(savedInstanceState)
        com.dashpilotauto.app.billing.CoreNotificationRouter.capture(intent)
        AppPrefs.init(applicationContext)
        AppPrefs.rolloverDailyExpensesIfNewDay(applicationContext)
        DashPilotStateHolder.initContext(applicationContext)
        if (packageName != "com.dashpilotauto.app.lab") {
            AppUpdateManager.startBackgroundMonitor(applicationContext)
        }

        setContent {
            val _tick = resumeCheckTick
            MaterialTheme {
                UpdateAvailablePopupDialog()
                DashPilotScreen(
                    onOpenAccessibilitySettings = {
                        try {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        } catch (_: Exception) {}
                    },
                    onToggleBubbleService = { enabled ->
                        val svc = Intent(this, FloatingOfferBubbleService::class.java)
                        if (enabled) {
                            if (!Settings.canDrawOverlays(this)) {
                                AppPrefs.setBubbleEnabled(applicationContext, false)
                                try {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:$packageName")
                                    )
                                    startActivity(intent)
                                } catch (_: Exception) {}
                            } else {
                                AppPrefs.setBubbleEnabled(applicationContext, true)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    startForegroundService(svc)
                                } else {
                                    startService(svc)
                                }
                            }
                        } else {
                            AppPrefs.setBubbleEnabled(applicationContext, false)
                            stopService(svc)
                        }
                    }
                )
            }
        
            OtaGlobalUpdateDialog()
        }
    }

    override fun onResume() {
        super.onResume()
        try { syncSamsungWidgets() } catch (_: Exception) {}
        AppPrefs.init(applicationContext)
        AppPrefs.rolloverDailyExpensesIfNewDay(applicationContext)
        if (!Settings.canDrawOverlays(this) && AppPrefs.isBubbleEnabled(applicationContext)) {

            AppPrefs.setBubbleEnabled(
                applicationContext,
                false
            )

        } else if (
            Settings.canDrawOverlays(this) &&
            AppPrefs.isBubbleEnabled(applicationContext)
        ) {

            // PRO_BUBBLE_RESTORE
            runCatching {

                val restoreIntent = android.content.Intent(
                    this,
                    com.dashpilotauto.app.service
                        .FloatingOfferBubbleService::class.java
                )

                if (
                    android.os.Build.VERSION.SDK_INT >=
                    android.os.Build.VERSION_CODES.O
                ) {

                    startForegroundService(restoreIntent)

                } else {

                    startService(restoreIntent)
                }

            }.onFailure {

                android.util.Log.w(
                    "DashPilotBubblePRO",
                    "restore_error=" +
                        it.javaClass.simpleName
                )
            }
        }
        resumeCheckTick++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.dashpilotauto.app.billing.CoreNotificationRouter.capture(intent)
        handleWidgetAction(intent)
    }

    private fun syncSamsungWidgets() {
        val st = DashPilotStateHolder.state.value
        val active = st.autoPilotEnabled && !st.isPausedByKillSwitch
        PhasesIntegrationBridge.refreshAllWidgets(
            context = this,
            grossEarned = st.dashEarningsDollars,
            totalMiles = st.totalAcceptedMiles,
            elapsedMinutes = 60.0,
            dailyGoal = 200.0,
            isShiftActive = active
        )
    }

    private fun handleWidgetAction(intent: Intent?) {
        when (intent?.action) {
            ShiftControlWidget.ACTION_TOGGLE_SHIFT -> {
                val nextEnabled = !DashPilotStateHolder.state.value.autoPilotEnabled
                DashPilotStateHolder.setAutoPilotEnabled(nextEnabled)
                syncSamsungWidgets()
                Toast.makeText(
                    this,
                    if (nextEnabled) "DashPilotAuto: Piloto ACTIVO" else "DashPilotAuto: Piloto DETENIDO",
                    Toast.LENGTH_SHORT
                ).show()
            }
            QuickModeWidget.ACTION_QUICK_PAUSE -> {
                DashPilotStateHolder.toggleKillSwitchPause()
                syncSamsungWidgets()
                val paused = DashPilotStateHolder.state.value.isPausedByKillSwitch
                Toast.makeText(
                    this,
                    if (paused) "DashPilotAuto: Motor en PAUSA" else "DashPilotAuto: Motor REANUDADO",
                    Toast.LENGTH_SHORT
                ).show()
            }
            QuickModeWidget.ACTION_QUICK_HOME -> {
                DashPilotStateHolder.speak("Modo regreso a casa activado")
                syncSamsungWidgets()
                Toast.makeText(this, "DashPilotAuto: Modo Regreso a Casa activado", Toast.LENGTH_SHORT).show()
            }
            QuickModeWidget.ACTION_QUICK_PANIC -> {
                val msg = com.dashpilotauto.app.engine.VoiceCommandEngine.defaultPanicMessage()
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Alerta SOS", msg))
                DashPilotStateHolder.speak("Alerta de emergencia copiada")
                Toast.makeText(this, "SOS DashPilotAuto: mensaje de emergencia copiado", Toast.LENGTH_LONG).show()
            }
        }
    }

}
