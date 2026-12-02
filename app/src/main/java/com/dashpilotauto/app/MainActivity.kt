package com.dashpilotauto.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.dashpilotauto.app.ui.DashPilotRoot
import com.dashpilotauto.app.ui.theme.DashPilotTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // ESTA LÍNEA IGNORA TODO EL CÓDIGO VIEJO Y CARGA EL REDISEÑO
        setContent {
            DashPilotTheme {
                DashPilotRoot()
            }
        }
    }
}
