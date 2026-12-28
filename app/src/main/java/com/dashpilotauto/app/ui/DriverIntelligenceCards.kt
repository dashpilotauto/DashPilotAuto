package com.dashpilotauto.app.ui

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.RemoteFeatureManager
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.DashPilotHealthRuntime
import com.dashpilotauto.app.data.DriverIntelligenceRuntime
import com.dashpilotauto.app.engine.*
import com.dashpilotauto.app.service.DriverQuickActions
import kotlinx.coroutines.delay
import java.util.Locale

private fun reviewMoney(value: Double?): String = value?.let { String.format(Locale.US, "$%.2f", it) } ?: "—"
private fun reviewNumber(value: Double?): String = value?.let { String.format(Locale.US, "%.2f", it) } ?: "—"

@Composable
private fun DriverSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
fun MultiPlatformReviewCard() {
    val context = LocalContext.current
    val auth by AuthManager.state.collectAsState()
    val cfg by DriverIntelligenceRuntime.enabled.collectAsState()
    val observation by DriverIntelligenceRuntime.observation.collectAsState()
    val features by RemoteFeatureManager.features.collectAsState()
    val license by com.dashpilotauto.app.billing.LicenseManager.state.collectAsState()
    val allowed = remember(features, auth, license) {
        com.dashpilotauto.app.billing.LicenseManager.isFeatureAllowed(com.dashpilotauto.app.billing.LicenseTier.PRO) &&
            DeliveryPlatform.entries.filter { it != DeliveryPlatform.DOORDASH }.any {
                RemoteFeatureManager.isFeatureEnabled("multi_app_review", platform = it.androidPackage)
            }
    }
    var fresh by remember { mutableStateOf(false) }
    LaunchedEffect(observation) {
        val elapsed = observation?.let { SystemClock.elapsedRealtime() - it.observedAt } ?: Long.MAX_VALUE
        fresh = elapsed in 0L..15000L
        if (fresh) { delay(15001L - elapsed); fresh = false }
    }
    val live = observation?.takeIf { fresh && cfg && allowed && auth.isLoggedIn && it.account == auth.email &&
        RemoteFeatureManager.isFeatureEnabled("multi_app_review", platform = it.report.platform.androidPackage) &&
        SystemClock.elapsedRealtime() - it.observedAt in 0L..15000L }?.report
    var selected by remember { mutableStateOf(DeliveryPlatform.DOORDASH) }
    var sample by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<PlatformObservation?>(null) }
    DriverSection("Multi-App · Lectura / Review") {
        Text("Observación voluntaria de Uber Eats, Instacart, Spark y Amazon Flex. Solo datos visibles; sin clics, historial financiero ni envío de texto a servidores.")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Switch(checked = cfg && DriverIntelligenceRuntime.enabledForAccount(), enabled = auth.isLoggedIn && allowed,
                onCheckedChange = { DriverIntelligenceRuntime.setEnabled(context, it) })
            Text(if (cfg && DriverIntelligenceRuntime.enabledForAccount()) "Observación activa" else "Observación desactivada")
        }
        Text("Se desactiva al cerrar sesión o reiniciar el proceso. DoorDash sigue usando su motor anterior.")
        if (live != null) {
            Text("Última lectura reciente · " + live.platform.title, fontWeight = FontWeight.Bold)
            PlatformResult(live)
        } else Text("Sin oferta reciente / No recent offer")
        HorizontalDivider()
        Text("Laboratorio privado de texto / Local lab", fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DeliveryPlatform.entries.forEach { platform ->
                FilterChip(selected = selected == platform,
                    onClick = { selected = platform; result = null }, label = { Text(platform.title) })
            }
        }
        OutlinedTextField(value = sample, onValueChange = { sample = it.take(2400); result = null },
            label = { Text("Texto visible anonimizado / Sample") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                result = MultiPlatformOfferReview.inspect(selected, sample.lines(),
                    com.dashpilotauto.app.billing.RemoteOcrRulesManager.reviewCues(context, selected))
            }, enabled = sample.isNotBlank()) { Text("Analizar / Review") }
            TextButton(onClick = { sample = ""; result = null }) { Text("Borrar / Clear") }
        }
        result?.let { PlatformResult(it) }
    }
}

@Composable
private fun PlatformResult(report: PlatformObservation) {
    val m = report.metrics
    Text(if (report.complete) "Campos completos · candidato sin verificar" else "Datos incompletos o sin botón de oferta", fontWeight = FontWeight.SemiBold)
    Text("Pago " + reviewMoney(m.payout) + " · " + reviewNumber(m.miles) + " mi · " + (m.estimatedMinutes ?: "—") + " min")
    Text("Por milla: " + reviewMoney(m.dollarsPerMile) + " · Por hora: " + reviewMoney(m.dollarsPerHour))
    Text("Paradas: " + (m.stopsCount ?: "—") + " · artículos: " + (report.items ?: "—"))
    if (m.missingFields.isNotEmpty()) Text("Faltan: " + m.missingFields.joinToString())
    report.difficulty?.let { Text("Dificultad estimada / Difficulty: " + it + " · recuento, no peso confirmado") }
    report.payoutPerItem?.let { Text("Pago/artículo: " + reviewMoney(it)) }
    if (report.delicate.isNotEmpty()) Text("Revisar / Check: " + report.delicate.sorted().joinToString())
}

@Composable
fun JourneyReviewCard() {
    val bubble by AppPrefs.bubbleState.collectAsState()
    var pay by remember { mutableStateOf("") }
    var miles by remember { mutableStateOf("") }
    var minutes by remember { mutableStateOf("") }
    var backMiles by remember { mutableStateOf("0") }
    var backMinutes by remember { mutableStateOf("0") }
    var tolls by remember { mutableStateOf("0") }
    fun decimal(s: String) = s.replace(',', '.').toDoubleOrNull()
    val result = JourneyReviewEngine.assess(decimal(pay), decimal(miles), minutes.toIntOrNull(),
        decimal(backMiles), backMinutes.toIntOrNull(), decimal(tolls))
    DriverSection("Retorno y peajes / Return & tolls") {
        Text("Simulación local. Introduce distancia y tiempo de retorno estimados; no es una ruta calculada ni una predicción de tráfico.")
        if (bubble.hasOffer && !bubble.isStale()) OutlinedButton(onClick = {
            if (bubble.hasOffer && !bubble.isStale()) { pay = bubble.payout.toString(); miles = bubble.miles.toString(); minutes = bubble.minutes.toString() }
        }) { Text("Usar datos de burbuja / Use offer") }
        DriverNumber("Pago / Pay", pay) { pay = it }
        DriverNumber("Millas / Miles", miles) { miles = it }
        DriverNumber("Minutos / Minutes", minutes) { minutes = it }
        DriverNumber("Millas regreso / Return miles", backMiles) { backMiles = it }
        DriverNumber("Minutos regreso / Return minutes", backMinutes) { backMinutes = it }
        DriverNumber("Peajes estimados / Estimated tolls", tolls) { tolls = it }
        if (result == null) Text("Introduce valores válidos / Enter valid values")
        else {
            Text("Original: " + reviewMoney(result.grossPerMile) + "/mi · " + reviewMoney(result.grossPerHour) + "/h")
            Text("Ajustado: " + reviewMoney(result.adjustedPerMile) + "/mi · " + reviewMoney(result.adjustedPerHour) + "/h", fontWeight = FontWeight.Bold)
            Text("Pago menos peajes: " + reviewMoney(result.netAfterTolls) + " (antes de combustible y otros gastos)")
        }
        Text("No modifica filtros, ni inicia una ruta, ni acepta una oferta.")
    }
}

@Composable
private fun DriverNumber(label: String, value: String, update: (String) -> Unit) {
    OutlinedTextField(value, { update(it.take(12)) }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}

@Composable
fun DriverStreetControlsCard() {
    val context = LocalContext.current
    val paused by AppPrefs.botPausedFlow.collectAsState()
    val master by AppPrefs.masterAppActiveFlow.collectAsState()
    val health by DashPilotHealthRuntime.state.collectAsState()
    val reading by AppPrefs.autoReadVoiceFlow.collectAsState()
    val pm = remember(context) { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
    var batterySaver by remember { mutableStateOf(pm.isPowerSaveMode) }
    var thermal by remember { mutableIntStateOf(if (Build.VERSION.SDK_INT >= 29) pm.currentThermalStatus else -1) }
    LaunchedEffect(pm) {
        while (true) {
            batterySaver = pm.isPowerSaveMode
            thermal = if (Build.VERSION.SDK_INT >= 29) pm.currentThermalStatus else -1
            delay(15000L)
        }
    }
    DriverSection("Controles de calle / Street controls") {
        Text(if (health.accessibilityConnected) "Accesibilidad conectada" else "Accesibilidad desconectada · revisar Ajustes")
        Text(if (health.bubbleAttached) "Burbuja conectada" else "Burbuja no conectada")
        Text("Radar: " + if (!master) "desactivado" else if (paused) "pausado" else "habilitado")
        Button(onClick = { DriverQuickActions.setPaused(context, !paused) }, enabled = master && health.accessibilityConnected) {
            Text(if (paused) "Reanudar / Resume" else "Pausar / Pause")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = reading, onCheckedChange = { DriverQuickActions.setReadingVoice(context, it) })
            Text("Lectura automática por voz")
        }
        Text("Ahorro de batería: " + if (batterySaver) "activo" else "inactivo")
        Text("Estado térmico: " + if (thermal < 0) "no disponible" else when (thermal) {
            0 -> "normal"; 1 -> "ligero"; 2 -> "moderado"; 3 -> "severo"; else -> "elevado"
        })
        Text("Añade DashPilot Radar desde Editar botones del panel rápido de Android. No inicia el servicio ni cambia permisos automáticamente.")
    }
}


@Composable
fun MarginalReviewCard() {
    var pay by remember { mutableStateOf("") }
    var miles by remember { mutableStateOf("") }
    var minutes by remember { mutableStateOf("") }
    var extra by remember { mutableStateOf("") }
    var extraMiles by remember { mutableStateOf("") }
    var extraMinutes by remember { mutableStateOf("") }
    fun dec(s: String) = s.replace(',', '.').toDoubleOrNull()
    val r = MarginalOfferReview.assess(dec(pay), dec(miles), minutes.toIntOrNull(), dec(extra),
        dec(extraMiles), extraMinutes.toIntOrNull())
    DriverSection("Pedido adicional / Add-on") {
        Text("Compara el recorrido restante con una oferta adicional. Usa únicamente millas y minutos incrementales, no el total repetido.")
        DriverNumber("Pago pendiente de ruta original", pay) { pay = it }
        DriverNumber("Millas restantes", miles) { miles = it }
        DriverNumber("Minutos restantes", minutes) { minutes = it }
        DriverNumber("Pago adicional", extra) { extra = it }
        DriverNumber("Millas adicionales", extraMiles) { extraMiles = it }
        DriverNumber("Minutos adicionales", extraMinutes) { extraMinutes = it }
        r?.let {
            Text("Original: " + reviewMoney(it.originalPerHour) + "/h")
            Text("Incremental: " + reviewMoney(it.incrementalPerHour) + "/h")
            Text("Combinado: " + reviewMoney(it.combinedPerHour) + "/h · " + reviewMoney(it.combinedPerMile) + "/mi")
            Text(if (it.combinedPerHour >= it.originalPerHour) "No reduce la tasa bruta estimada" else "Reduce la tasa bruta estimada")
        } ?: Text("Completa los seis valores / Enter six values")
        Text("No comprueba compromisos, plazos ni compatibilidad real de las entregas. No ejecuta clics.")
    }
}
