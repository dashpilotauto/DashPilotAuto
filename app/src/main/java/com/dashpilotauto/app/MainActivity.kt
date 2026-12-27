package com.dashpilotauto.app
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
        handleWidgetAction(intent)
    }

    private fun handleWidgetAction(intent: Intent?) {
        when (intent?.action) {
            ShiftControlWidget.ACTION_TOGGLE_SHIFT -> {
                Toast.makeText(this, "DashPilotAuto: Turno alternado desde Widget", Toast.LENGTH_SHORT).show()
                PhasesIntegrationBridge.refreshAllWidgets(
                    context = this,
                    grossEarned = 0.0,
                    totalMiles = 0.0,
                    elapsedMinutes = 60.0,
                    dailyGoal = 200.0,
                    isShiftActive = true
                )
            }
            QuickModeWidget.ACTION_QUICK_PAUSE -> {
                Toast.makeText(this, "DashPilotAuto: Motor en pausa (Widget)", Toast.LENGTH_SHORT).show()
            }
            QuickModeWidget.ACTION_QUICK_HOME -> {
                Toast.makeText(this, "DashPilotAuto: Modo Regreso a Casa activado", Toast.LENGTH_SHORT).show()
            }
            QuickModeWidget.ACTION_QUICK_PANIC -> {
                Toast.makeText(this, "SOS DashPilotAuto activado", Toast.LENGTH_LONG).show()
            }
        }
    }

}
