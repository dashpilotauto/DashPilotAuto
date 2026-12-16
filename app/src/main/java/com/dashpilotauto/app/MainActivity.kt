package com.dashpilotauto.app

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
import com.dashpilotauto.app.service.FloatingOfferBubbleService
import com.dashpilotauto.app.ui.DashPilotScreen

class MainActivity : ComponentActivity() {

    private var resumeCheckTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppPrefs.init(applicationContext)
        setContent {
            val _tick = resumeCheckTick
            MaterialTheme {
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
        }
    }

    override fun onResume() {
        super.onResume()
        AppPrefs.init(applicationContext)
        if (!Settings.canDrawOverlays(this) && AppPrefs.isBubbleEnabled(applicationContext)) {
            AppPrefs.setBubbleEnabled(applicationContext, false)
        }
        resumeCheckTick++
    }
}
