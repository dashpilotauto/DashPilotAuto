package com.dashpilotauto.app.engine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun OtaGlobalUpdateDialog() {
    val context = LocalContext.current
    val otaState by OtaAutoUpdaterEngine.state.collectAsState()

    LaunchedEffect(Unit) {
        OtaAutoUpdaterEngine.checkForUpdatesOnLaunch(context)
    }

    val pending = otaState.updateAvailable
    if (pending != null && otaState.showModal) {
        AlertDialog(
            onDismissRequest = { OtaAutoUpdaterEngine.dismissModal() },
            containerColor = Color(0xFF0A101F),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFE2E8F0),
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("🚀 Nueva actualización disponible", fontWeight = FontWeight.Black, fontSize = 17.sp, color = Color(0xFF38BDF8))
                    Text("v${otaState.installedVersionName}  →  v${pending.versionName}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF4ADE80))
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pending.changelog.take(5).forEach { line ->
                        Text("• $line", fontSize = 12.sp, color = Color(0xFFCBD5E1))
                    }
                    if (otaState.isDownloading) {
                        LinearProgressIndicator(
                            progress = { otaState.progress },
                            color = Color(0xFF38BDF8),
                            trackColor = Color(0xFF1E293B),
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                        )
                    }
                    if (otaState.statusMessage.isNotBlank()) {
                        Text(otaState.statusMessage, fontSize = 12.sp, color = Color(0xFF7DD3FC), fontWeight = FontWeight.SemiBold)
                    }
                    if (otaState.errorMessage.isNotBlank()) {
                        Text(otaState.errorMessage, fontSize = 12.sp, color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                if (otaState.downloadCompleted) {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        onClick = { OtaAutoUpdaterEngine.installDownloadedApk(context) }
                    ) {
                        Text("📲 Instalar ahora", color = Color.White, fontWeight = FontWeight.Black)
                    }
                } else {
                    Button(
                        enabled = !otaState.isDownloading,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        onClick = { OtaAutoUpdaterEngine.downloadUpdate(context) }
                    ) {
                        Text(if (otaState.isDownloading) "Descargando ${(otaState.progress * 100).toInt()}%" else "⬇️ Actualizar ahora", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                if (!pending.forceUpdate && !otaState.isDownloading) {
                    TextButton(onClick = { OtaAutoUpdaterEngine.dismissModal() }) {
                        Text("Más tarde", color = Color(0xFF94A3B8))
                    }
                }
            }
        )
    }
}
