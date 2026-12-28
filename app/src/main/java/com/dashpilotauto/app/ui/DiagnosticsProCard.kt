package com.dashpilotauto.app.ui

import android.content.Context
import android.os.Debug
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.BuildConfig
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.DashPilotHealthRuntime
import com.dashpilotauto.app.data.SmartChatProRuntime
import com.dashpilotauto.app.data.RouteTelemetryProRuntime
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class DiagnosticsSettings(
    val overlayAllowed: Boolean,
    val masterActive: Boolean,
    val paused: Boolean,
    val bubbleConfigured: Boolean,
    val messagesConfigured: Boolean,
    val routesConfigured: Boolean,
    val memoryPssMb: Double
)

private fun readDiagnostics(
    context: Context
): DiagnosticsSettings {

    val memory = Debug.MemoryInfo()

    Debug.getMemoryInfo(memory)

    return DiagnosticsSettings(
        overlayAllowed =
            Settings.canDrawOverlays(context),

        masterActive =
            AppPrefs.isMasterAppActive(context),

        paused =
            AppPrefs.isBotPaused(context),

        bubbleConfigured =
            AppPrefs.isBubbleEnabled(context),

        messagesConfigured =
            AppPrefs.isAutoMessagesMasterEnabled(
                context
            ),

        routesConfigured =
            DashPilotAdvancedStore
                .isAutoDirectionsEnabled(context),

        memoryPssMb =
            memory.totalPss / 1024.0
    )
}

@Composable
fun DiagnosticsProCard() {

    val context = LocalContext.current

    var expanded by remember {
        mutableStateOf(false)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {

        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement =
                Arrangement.spacedBy(9.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement =
                    Arrangement.SpaceBetween,
                verticalAlignment =
                    Alignment.CenterVertically
            ) {

                Column(
                    modifier = Modifier.weight(1f)
                ) {

                    Text(
                        text = "Centro de Diagnostico PRO",
                        style = MaterialTheme
                            .typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text =
                            "Servicios, permisos y motores",
                        style = MaterialTheme
                            .typography.bodySmall
                    )
                }

                TextButton(
                    onClick = {
                        expanded = !expanded
                    }
                ) {

                    Text(
                        if (expanded) {
                            "Ocultar"
                        } else {
                            "Abrir"
                        }
                    )
                }
            }

            if (expanded) {

                val health by
                    DashPilotHealthRuntime
                        .state.collectAsState()

                val chat by
                    SmartChatProRuntime
                        .state.collectAsState()

                val configurationRevision by
                    com.dashpilotauto.app.data
                        .AutoMessageProSettings
                        .configurationRevision.collectAsState()

                val configuredRules = remember(
                    context,
                    configurationRevision
                ) {
                    com.dashpilotauto.app.data
                        .AutoMessageProSettings.readAll(context)
                        .values.count { it.enabled }
                }


                val routes by
                    RouteTelemetryProRuntime
                        .state.collectAsState()

                var settings by remember {
                    mutableStateOf(
                        readDiagnostics(context)
                    )
                }

                var now by remember {
                    mutableStateOf(
                        SystemClock.elapsedRealtime()
                    )
                }

                var cpuPercent by remember { mutableStateOf<Double?>(null) }
                LaunchedEffect(Unit) {
                    var lastWall = SystemClock.elapsedRealtime()
                    var lastCpu = android.os.Process.getElapsedCpuTime()
                    var samples = 0
                    while (true) {
                        delay(3000L)
                        val newWall = SystemClock.elapsedRealtime()
                        val newCpu = android.os.Process.getElapsedCpuTime()
                        val elapsed = newWall - lastWall
                        if (elapsed > 0L) cpuPercent = ((newCpu - lastCpu).coerceAtLeast(0L) * 100.0 / elapsed)
                        lastWall = newWall
                        lastCpu = newCpu
                        now = newWall
                        samples++
                        if (samples % 4 == 0) {
                            val pss = withContext(Dispatchers.Default) {
                                runCatching {
                                    val info = Debug.MemoryInfo()
                                    Debug.getMemoryInfo(info)
                                    info.totalPss / 1024.0
                                }.getOrNull()
                            }
                            if (pss != null) settings = settings.copy(memoryPssMb = pss)
                        }
                    }
                }

                HorizontalDivider()
                var quiet by remember { mutableStateOf(com.dashpilotauto.app.billing.CoreNotificationRouter.quietEnabled(context)) }
                var membership by remember { mutableStateOf(com.dashpilotauto.app.billing.CoreNotificationRouter.categoryEnabled(context, "membership")) }
                var blitz by remember { mutableStateOf(com.dashpilotauto.app.billing.CoreNotificationRouter.categoryEnabled(context, "blitz")) }
                var pendingOps by remember { mutableStateOf(0L) }
                LaunchedEffect(Unit) {
                    while (true) {
                        pendingOps = withContext(Dispatchers.IO) {
                            com.dashpilotauto.app.billing.AutoclickTelemetry.pendingCount(context)
                        }
                        delay(10_000L)
                    }
                }
                Text("Core Foundation PRO", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                DiagnosticStatusRow("Eventos operativos / Pending", pendingOps.toString())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Silencio / Quiet hours 22:00–07:00", modifier = Modifier.weight(1f))
                    Switch(quiet, { quiet = it; com.dashpilotauto.app.billing.CoreNotificationRouter.setQuietEnabled(context, it) })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Membresía / Membership", modifier = Modifier.weight(1f))
                    Switch(membership, { membership = it; com.dashpilotauto.app.billing.CoreNotificationRouter.setCategoryEnabled(context, "membership", it) })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Weekend Blitz", modifier = Modifier.weight(1f))
                    Switch(blitz, { blitz = it; com.dashpilotauto.app.billing.CoreNotificationRouter.setCategoryEnabled(context, "blitz", it) })
                }

                HorizontalDivider()

                Text(
                    text = "Servicios y configuracion",
                    style = MaterialTheme
                        .typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                DiagnosticStatusRow(
                    "Accesibilidad",
                    if (health.accessibilityConnected) {
                        "Conectada"
                    } else {
                        "Sin conexion registrada"
                    }
                )

                DiagnosticStatusRow(
                    "Burbuja real",
                    if (health.bubbleAttached) {
                        "Adjunta a pantalla"
                    } else {
                        "No adjunta"
                    }
                )

                DiagnosticStatusRow(
                    "Permiso de overlay",
                    if (settings.overlayAllowed) {
                        "Concedido"
                    } else {
                        "No concedido"
                    }
                )

                DiagnosticStatusRow(
                    "Burbuja configurada",
                    if (settings.bubbleConfigured) {
                        "Activada"
                    } else {
                        "Desactivada"
                    }
                )

                DiagnosticStatusRow(
                    "Automatizacion",
                    when {
                        !settings.masterActive ->
                            "Desactivada"

                        settings.paused ->
                            "Pausada"

                        else ->
                            "Configurada como activa"
                    }
                )

                DiagnosticStatusRow(
                    "Reglas de mensajes",
                    if (settings.messagesConfigured) {
                        "Activadas"
                    } else {
                        "Desactivadas"
                    }
                )

                DiagnosticStatusRow(
                    "Transporte de mensajes",
                    "Revision"
                )

                DiagnosticStatusRow(
                    "Indicaciones",
                    if (settings.routesConfigured) {
                        "Configuradas"
                    } else {
                        "Desactivadas"
                    }
                )

                HorizontalDivider()

                Text(
                    text = "Ultimas lecturas",
                    style = MaterialTheme
                        .typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                val chatAge =
                    (
                        now - chat.observedAtMs
                    ).coerceAtLeast(0L)

                DiagnosticStatusRow(
                    "DoorDash",
                    if (chat.observedAtMs <= 0L) {

                        "Sin lectura"

                    } else {

                        "Hace ${chatAge / 1000L} s"
                    }
                )

                DiagnosticStatusRow(
                    "Etapa",
                    chat.stage
                )

                DiagnosticStatusRow(
                    "Chat",
                    chat.chatState
                )

                DiagnosticStatusRow(
                    "Identidad",
                    chat.identityState
                )

                DiagnosticStatusRow(
                    "Reglas configuradas",
                    "$configuredRules/7"
                )
                DiagnosticStatusRow(
                    "Mensaje candidato",
                    chat.candidateStage.ifBlank { "Ninguno" }
                )
                DiagnosticStatusRow(
                    "Ultimo bloqueo",
                    chat.dispatchReason
                )

                DiagnosticStatusRow(
                    "Sesiones observadas",
                    chat.activeSessions.toString()
                )

                val routeAge =
                    (
                        now -
                        routes.telemetry.observedAtMs
                    ).coerceAtLeast(0L)

                DiagnosticStatusRow(
                    "Pantalla de ruta",
                    if (
                        routes.telemetry.observedAtMs > 0L
                    ) {

                        routes.telemetry.phase.label +
                            " (${routeAge / 1000L} s)"

                    } else {

                        "Sin lectura"
                    }
                )

                HorizontalDivider()

                Text(
                    text = "Rendimiento",
                    style = MaterialTheme
                        .typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                DiagnosticStatusRow(
                    "Memoria PSS",
                    String.format(
                        Locale.US,
                        "%.1f MiB",
                        settings.memoryPssMb
                    )
                )

                DiagnosticStatusRow(
                    "CPU del proceso (100% = un núcleo)",
                    cpuPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "Midiendo..."
                )
                Text("Muestreo solo con el diagnóstico abierto. RAM cada 12 s.",
                    style = MaterialTheme.typography.bodySmall)
                DiagnosticStatusRow(
                    "Version",
                    BuildConfig.VERSION_NAME
                )

                DiagnosticStatusRow(
                    "VersionCode",
                    BuildConfig.VERSION_CODE.toString()
                )

                OutlinedButton(
                    onClick = {

                        settings =
                            readDiagnostics(context)

                        now =
                            SystemClock.elapsedRealtime()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Actualizar diagnostico")
                }

                Text(
                    text =
                        "Los estados de lectura son " +
                        "observaciones, no confirmaciones " +
                        "de acciones ejecutadas.",
                    style = MaterialTheme
                        .typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun DiagnosticStatusRow(
    label: String,
    value: String
) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement =
            Arrangement.spacedBy(8.dp),
        verticalAlignment =
            Alignment.CenterVertically
    ) {

        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme
                .typography.bodySmall
        )

        Text(
            text = value,
            modifier = Modifier.weight(1.15f),
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme
                .typography.bodySmall,
            textAlign =
                androidx.compose.ui.text.style
                    .TextAlign.End
        )
    }
}
