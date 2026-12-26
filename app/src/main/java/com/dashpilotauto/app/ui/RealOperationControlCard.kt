package com.dashpilotauto.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.data.RealOperationSettings
import java.text.DateFormat
import java.util.Date

@Composable
fun RealOperationControlCard() {
    val context = LocalContext.current
    val config by RealOperationSettings.state.collectAsState()
    val history by RealOperationSettings.history.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    var confirmAll by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    LaunchedEffect(context) { RealOperationSettings.init(context) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Control operativo PRO", style = MaterialTheme.typography.titleMedium)
        Text(if (config.simulatorEnabled) "Dasher Sim Pro habilitado" else if (config.offersAllowed || config.messagesAllowed) "Modo operativo real · verificación activa" else if (config.armed) "Modo operativo: indicaciones" else "Modo diagnóstico: sin acciones",
            color = MaterialTheme.colorScheme.primary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Dasher Sim Pro (funciones de prueba)", modifier = Modifier.weight(1f))
            Switch(checked = config.simulatorEnabled, onCheckedChange = {
                RealOperationSettings.setSimulator(context, it)
                if (it) {
                    com.dashpilotauto.app.data.AppPrefs.setExternalPackagesEnabled(context, true)
                    com.dashpilotauto.app.data.AppPrefs.setDasherSimProEnabled(context, true)
                }
                com.dashpilotauto.app.data.AppPrefs.requestImmediateScan()
            })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Permitir operación en DoorDash real", modifier = Modifier.weight(1f))
            Switch(checked = config.master, enabled = !config.simulatorEnabled, onCheckedChange = {
                RealOperationSettings.setOptions(context, it, config.route, config.messagesRequested)
            })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Habilitar ruta real", modifier = Modifier.weight(1f))
            Switch(checked = config.route, enabled = !config.simulatorEnabled, onCheckedChange = {
                RealOperationSettings.setOptions(context, config.master, it, config.messagesRequested)
            })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Permitir aceptación y rechazo reales", modifier = Modifier.weight(1f))
            Switch(checked = config.offersRequested, enabled = !config.simulatorEnabled, onCheckedChange = {
                RealOperationSettings.setOffersRequested(context, it)
            })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Permitir mensajería real", modifier = Modifier.weight(1f))
            Switch(checked = config.messagesRequested, enabled = !config.simulatorEnabled, onCheckedChange = {
                RealOperationSettings.setOptions(context, config.master, config.route, it)
            })
        }
        if (config.simulatorEnabled) Text(
            "Simulador habilitado: usa los filtros, rutas y siete etapas de la app principal. DETENER también lo desactiva.",
            style = MaterialTheme.typography.bodySmall
        )
        Text("Las reglas y filtros guardados se respetan. La activación explícita se recupera al reconectar; DETENER y cambiar opciones cancelan esa autorización. Si falta evidencia, la acción queda manual.",
            style = MaterialTheme.typography.bodySmall)
        Button(onClick = { confirmAll = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Activar todas las funciones reales")
        }
        OutlinedButton(onClick = { confirm = true }, enabled = config.master && (config.route || (config.fullAdapterOptIn && (config.offersRequested || config.messagesRequested))) && !config.armed && !config.simulatorEnabled,
            modifier = Modifier.fillMaxWidth()) { Text("Activar modo operativo") }
        Button(onClick = { RealOperationSettings.stop(context) }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError)) {
            Text("DETENER AUTOMATIZACIONES")
        }
        RealWorkReadinessCard()
        TextButton(onClick = { showHistory = !showHistory }, modifier = Modifier.fillMaxWidth()) {
            Text(if (showHistory) "Ocultar registro de navegación" else "Ver registro de navegación")
        }
        if (showHistory) {
            Text("Últimos eventos de navegación", style = MaterialTheme.typography.titleSmall)
            if (history.isEmpty()) Text("Sin acciones registradas.", style = MaterialTheme.typography.bodySmall)
            history.takeLast(5).asReversed().forEach { entry ->
                val millis = entry.substringBefore(" ").toLongOrNull()
                val date = millis?.let { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(it)) }.orEmpty()
                Text("$date · ${entry.substringAfter(" ")}", style = MaterialTheme.typography.bodySmall)
            }
            Text("CLICK_REQUESTED indica solicitud al sistema, no navegación confirmada.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
    if (confirmAll) {
        AlertDialog(onDismissRequest = { confirmAll = false },
            title = { Text("Activar operación real") },
            text = { Text("Habilita aceptación, rechazo, ambas indicaciones, autoenvío y las siete etapas de mensajes. Conserva umbrales, plantillas y retrasos. Es una integración nueva aún no validada con pedidos reales. Puede omitir acciones si faltan controles, datos o identidad. DETENER suspende todo.") },
            confirmButton = { TextButton(onClick = {
                if (RealOperationSettings.enableAllReal(context)) {
                    com.dashpilotauto.app.data.AppPrefs.setMasterAppActive(context, true)
                    com.dashpilotauto.app.data.AppPrefs.setBotPaused(context, false)
                    com.dashpilotauto.app.data.AppPrefs.setAutoAcceptEnabled(context, true)
                    com.dashpilotauto.app.data.AppPrefs.setAutoRejectStep1Enabled(context, true)
                    com.dashpilotauto.app.data.AppPrefs.setAutoRejectStep2Enabled(context, true)
                    com.dashpilotauto.app.data.AppPrefs.setStoreDirectionsAutoEnabled(context, true)
                    com.dashpilotauto.app.data.AppPrefs.setPickupRouteAutoEnabled(context, true)
                    com.dashpilotauto.app.data.AppPrefs.setAutoMessagesMasterEnabled(context, true)
                    com.dashpilotauto.app.data.AppPrefs.setMsgAutoPressSendEnabled(context, true)
                    com.dashpilotauto.app.engine.AutoMessageProStage.values().forEach { stage ->
                        val rule = com.dashpilotauto.app.data.AutoMessageProSettings.read(context, stage)
                        if (!rule.enabled) com.dashpilotauto.app.data.AutoMessageProSettings.save(context, stage, rule.copy(enabled = true))
                    }
                    com.dashpilotauto.app.data.AppPrefs.requestImmediateScan()
                    android.widget.Toast.makeText(context, "Modo real activado según filtros", android.widget.Toast.LENGTH_LONG).show()
                } else android.widget.Toast.makeText(context, "No se pudo guardar la activación", android.widget.Toast.LENGTH_LONG).show()
                confirmAll = false
            }) { Text("Activar") } },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Cancelar") } })
    }
    if (confirm) {
        AlertDialog(onDismissRequest = { confirm = false },
            title = { Text("Activar opciones seleccionadas") },
            text = { Text("Se activarán las opciones autorizadas en el control operativo. La operación real necesita controles e identidad verificados.") },
            confirmButton = { TextButton(onClick = {
                RealOperationSettings.arm(context)
                confirm = false
            }) { Text("Activar") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancelar") } })
    }
}
