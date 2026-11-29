package com.dashpilotauto.app

import com.dashpilotauto.app.ui.command.*
import com.dashpilotauto.app.domain.intelligence.*
import com.dashpilotauto.app.update.AppUpdateManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.ContextCompat
import com.dashpilotauto.app.data.DashPilotStateHolder
import com.dashpilotauto.app.overlay.FloatingBubbleService
import com.dashpilotauto.app.ui.DashPilotScreen

class MainActivity : ComponentActivity() {

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("open_update_tab", false)) {
            AppUpdateManager.requestOpenUpdateTab()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppUpdateManager.cleanupDownloadedApks(this)
        AppUpdateManager.startBackgroundMonitor(this)
        DashPilotStateHolder.initContext(this)

        if (intent?.getBooleanExtra("open_update_tab", false) == true) { AppUpdateManager.requestOpenUpdateTab() }
        setContent {
            DashPilotScreen(
                onOpenAccessibilitySettings = {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                onRequestOverlayAndStartBubble = {
                    if (!Settings.canDrawOverlays(this)) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                        startActivity(intent)
                    } else {
                        DashPilotStateHolder.setBubbleVisible(true)
                        val serviceIntent = Intent(this, FloatingBubbleService::class.java)
                        ContextCompat.startForegroundService(this, serviceIntent)
                    }
                }
            )
        }
    }
}