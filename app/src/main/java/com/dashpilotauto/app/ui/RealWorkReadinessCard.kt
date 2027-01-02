package com.dashpilotauto.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.BuildConfig
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.DashPilotHealthRuntime
import com.dashpilotauto.app.data.RealOperationSettings
import com.dashpilotauto.app.data.RealWorkRuntime

@Composable
fun RealWorkReadinessCard() {
    val context = LocalContext.current
    val health by DashPilotHealthRuntime.state.collectAsState()
    val config by RealOperationSettings.state.collectAsState()
    val last by RealWorkRuntime.state.collectAsState()
    var details by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val overlay = Settings.canDrawOverlays(context)
    val mode = when {
        config.simulatorEnabled -> "Simulador"
        config.offersAllowed || config.messagesAllowed -> "Operativo real · verificación activa"
        config.armed -> "Indicaciones reales habilitadas"
        else -> "Solo lectura"
    }
    HorizontalDivider()
    Text("Preparar turno real", style = MaterialTheme.typography.titleSmall)
    Text("Modo: " + mode, color = MaterialTheme.colorScheme.primary)
    Text(
        if (health.accessibilityConnected && overlay && health.bubbleAttached)
            "Accesibilidad, permiso de superposición y burbuja conectados."
        else "Comprueba accesibilidad, permiso de superposición y burbuja antes de empezar.",
        style = MaterialTheme.typography.bodySmall
    )
    OutlinedButton(
        onClick = { confirm = true },
        modifier = Modifier.fillMaxWidth()
    ) { Text("Preparar DoorDash · solo lectura") }
    TextButton(onClick = { details = !details }, modifier = Modifier.fillMaxWidth()) {
        Text(if (details) "Ocultar comprobación" else "Ver comprobación y registro")
    }
    if (details) {
        Text("Accesibilidad: " + if (health.accessibilityConnected) "Conectada" else "Desconectada")
        Text("Superposición: " + if (overlay) "Permitida" else "No permitida")
        Text("Burbuja: " + if (health.bubbleAttached) "Activa" else "Inactiva")
        Text("Mensajes reales: " + if (config.messagesAllowed) "Habilitados con verificación" else "Manuales")
        Text("Ofertas reales: " + if (config.offersAllowed) "Habilitadas según filtros" else "Manuales")
        Text("Última observación real de esta sesión (no necesariamente actual)",
            style = MaterialTheme.typography.titleSmall)
        if (last.observedAtMs == 0L) {
            Text("Todavía no se ha observado una pantalla real.")
        } else {
            Text("Etapa: ${last.stage} · chat: ${last.chatEntryCount} · indicaciones: ${last.directionsCount}")
            Text("Lectura: " + if (last.treeComplete && !last.ambiguous) "Árbol completo" else "Ambigua o incompleta")
            Text(last.offerStatus)
            Text(last.routeStatus)
            Text(last.messageStatus, style = MaterialTheme.typography.bodySmall)
        }
        OutlinedButton(onClick = {
            val age = if (last.observedAtMs > 0L)
                ((SystemClock.elapsedRealtime() - last.observedAtMs).coerceAtLeast(0L) / 1000L).toString()
                else "sin observación"
            val report = listOf(
                "DashPilotAuto PRO ${BuildConfig.VERSION_NAME} · informe turno real",
                "Modo: $mode",
                "Accesibilidad: ${health.accessibilityConnected}",
                "Superposición: ${Settings.canDrawOverlays(context)}",
                "Burbuja: ${health.bubbleAttached}",
                "Edad de última observación (s): $age",
                "Etapa: ${last.stage}",
                "Árbol completo: ${last.treeComplete}; ambigua: ${last.ambiguous}",
                "Chat: ${last.chatEntryCount}; indicaciones: ${last.directionsCount}",
                "Oferta: ${last.offerStatus}",
                "Ruta: ${last.routeStatus}",
                "Mensajes: ${if (config.messagesAllowed) last.messageStatus.removePrefix("SOLO OBSERVACION: ") else last.messageStatus}",
                "Ofertas automáticas: ${config.offersAllowed}; mensajes: ${config.messagesAllowed}",
                "Botones de chat sin reconocer: " +
                    com.dashpilotauto.app.data.RealDiagnosticJournal.chatHint(context).ifBlank { "ninguno" },
                "Registro persistente (últimos 15):",
                com.dashpilotauto.app.data.RealDiagnosticJournal.recent(context)
            ).joinToString("\n")
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("DashPilot informe", report))
            Toast.makeText(context, "Informe sin datos de clientes copiado", Toast.LENGTH_SHORT).show()
        }, modifier = Modifier.fillMaxWidth()) { Text("Copiar informe de prueba") }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Preparar DoorDash real") },
        text = { Text("Se desactiva el simulador y se desarman las acciones de ruta. Se conservan los filtros y las plantillas. Abre DoorDash manualmente cuando estés listo. Las ofertas y los mensajes se gestionan manualmente; puedes habilitar indicaciones desde el control operativo.") },
        confirmButton = {
            TextButton(onClick = {
                val saved = RealOperationSettings.prepareReadOnly(context)
                if (saved) {
                    RealWorkRuntime.clear()
                    AppPrefs.requestImmediateScan()
                    Toast.makeText(context, "Modo solo lectura preparado. Abre DoorDash.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(context, "No se pudo guardar. Verifica el modo antes de trabajar.", Toast.LENGTH_LONG).show()
                }
                confirm = false
            }) { Text("Preparar") }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancelar") } }
    )
}
