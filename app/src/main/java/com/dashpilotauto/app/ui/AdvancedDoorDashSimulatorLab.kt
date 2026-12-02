package com.dashpilotauto.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.engine.DoorDashOfferSnapshot
import com.dashpilotauto.app.engine.OfferDecision
import com.dashpilotauto.app.engine.OfferEvaluationEngine
import com.dashpilotauto.app.engine.PriorityPresetAndDelayEngine
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import com.dashpilotauto.app.voice.AutomationDecisionMode
import com.dashpilotauto.app.voice.TimeoutExpireBehavior
import com.dashpilotauto.app.voice.VoiceCommandEngine
import kotlinx.coroutines.delay
import java.util.Locale

enum class SimulatorIndividualTestMode(val title: String, val subtitle: String) {
    ONLY_AUTO_ACCEPT(
        title = "1. Solo Auto-Aceptar (Filtros)",
        subtitle = "Prueba únicamente la regla de aceptación automática según tus parámetros."
    ),
    ONLY_AUTO_REJECT(
        title = "2. Solo Auto-Rechazar (Filtros)",
        subtitle = "Prueba únicamente el rechazo automático cuando una orden no cumple."
    ),
    ONLY_VOICE_COMMANDS(
        title = "3. Solo Comando de Voz",
        subtitle = "Ignora filtros y espera tu orden hablada (Aceptar / Rechazar / Mensajes)."
    ),
    ONLY_QUICK_TEXTS(
        title = "4. Solo Textos Rápidos al Cliente",
        subtitle = "Valida los mensajes editados 1, 2 y 3 que se enviarán al cliente real."
    ),
    FULL_COMBINED_MODE(
        title = "5. Modo Completo (Filtros + Voz + Timer)",
        subtitle = "Simulación integral idéntica a una ruta real de DoorDash."
    )
}

@Composable
fun AdvancedDoorDashSimulatorLab() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        VoiceCommandEngine.init(context)
        PriorityPresetAndDelayEngine.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val tuning by PriorityPresetAndDelayEngine.config.collectAsState()
    val windowSec by VoiceCommandEngine.offerWindowSeconds.collectAsState()
    val expireBehavior by VoiceCommandEngine.expireBehavior.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val lastTranscript by VoiceCommandEngine.lastTranscript.collectAsState()

    var selectedTestMode by remember { mutableStateOf(SimulatorIndividualTestMode.FULL_COMBINED_MODE) }
    var simMerchant by remember { mutableStateOf("Zalat Pizza • Plano") }
    var simPayoutText by remember { mutableStateOf("14.50") }
    var simMilesText by remember { mutableStateOf("4.2") }
    var simMinutesText by remember { mutableStateOf("22") }
    var simItemsText by remember { mutableStateOf("4") }
    var simIsStacked by remember { mutableStateOf(false) }

    // Parámetros avanzados ajustables directo en el simulador
    var filterMinDpm by remember { mutableFloatStateOf(1.75f) }
    var filterMinDph by remember { mutableFloatStateOf(22.0f) }
    var filterMaxMiles by remember { mutableFloatStateOf(12.0f) }
    var filterMaxMins by remember { mutableIntStateOf(40) }
    var autoExecuteEnabled by remember { mutableStateOf(true) }

    var offerActive by remember { mutableStateOf(true) }
    var remainingSeconds by remember { mutableIntStateOf(windowSec) }
    var lastOutcomeBanner by remember { mutableStateOf("Orden lista para prueba individual.") }
    var lastOutcomeSuccess by remember { mutableStateOf(true) }
    var sentMessagePreview by remember { mutableStateOf<String?>(null) }
    var auditLog by remember { mutableStateOf<List<String>>(emptyList()) }

    fun pushAudit(line: String) {
        auditLog = (listOf(line) + auditLog).take(15)
    }

    fun launchNewSimulatedOffer(
        merchant: String = simMerchant,
        payout: String = simPayoutText,
        miles: String = simMilesText,
        mins: String = simMinutesText,
        items: String = simItemsText,
        stacked: Boolean = simIsStacked
    ) {
        simMerchant = merchant
        simPayoutText = payout
        simMilesText = miles
        simMinutesText = mins
        simItemsText = items
        simIsStacked = stacked
        remainingSeconds = windowSec
        sentMessagePreview = null
        offerActive = true
        lastOutcomeBanner = "Oferta activa ($windowSec s): $merchant • $$payout • $miles mi"
        lastOutcomeSuccess = true
        pushAudit("Nueva orden lanzada: $merchant ($$payout, $miles mi, $mins min) • Timer ${windowSec}s")
    }

    fun executeSimulatedAccept(sourceLabel: String) {
        if (!offerActive) return
        offerActive = false
        lastOutcomeSuccess = true
        lastOutcomeBanner = "✓ ACEPTADA ($sourceLabel): $simMerchant • $$simPayoutText"
        pushAudit("✓ ACEPTADA [$sourceLabel] -> $simMerchant ($$simPayoutText / $simMilesText mi)")
    }

    fun executeSimulatedReject(sourceLabel: String) {
        if (!offerActive) return
        offerActive = false
        lastOutcomeSuccess = false
        lastOutcomeBanner = "✕ RECHAZADA ($sourceLabel): $simMerchant • $$simPayoutText"
        pushAudit("✕ RECHAZADA [$sourceLabel] -> $simMerchant ($$simPayoutText / $simMilesText mi)")
    }

    // Conectar micrófono real a la orden del simulador
    DisposableEffect(offerActive, selectedTestMode) {
        VoiceCommandEngine.simulatorActiveOrderFlag = offerActive
        VoiceCommandEngine.simulatorOnAcceptCallback = {
            if (selectedTestMode == SimulatorIndividualTestMode.ONLY_VOICE_COMMANDS ||
                selectedTestMode == SimulatorIndividualTestMode.FULL_COMBINED_MODE
            ) {
                executeSimulatedAccept("Comando de Voz")
            } else {
                pushAudit("⚠ Voz Aceptar ignorada: cambia modo de prueba a Voz o Completo.")
            }
        }
        VoiceCommandEngine.simulatorOnRejectCallback = {
            if (selectedTestMode == SimulatorIndividualTestMode.ONLY_VOICE_COMMANDS ||
                selectedTestMode == SimulatorIndividualTestMode.FULL_COMBINED_MODE
            ) {
                executeSimulatedReject("Comando de Voz")
            } else {
                pushAudit("⚠ Voz Rechazar ignorada: cambia modo de prueba a Voz o Completo.")
            }
        }
        VoiceCommandEngine.simulatorOnQuickTextCallback = { slot, msg ->
            sentMessagePreview = "Mensaje #$slot al cliente: \"$msg\""
            pushAudit("✉ Texto Rápido #$slot enviado en simulación: \"$msg\"")
        }
        onDispose {
            VoiceCommandEngine.simulatorActiveOrderFlag = false
            VoiceCommandEngine.simulatorOnAcceptCallback = null
            VoiceCommandEngine.simulatorOnRejectCallback = null
            VoiceCommandEngine.simulatorOnQuickTextCallback = null
        }
    }

    // Motor de evaluación automática por tiempo y modo individual seleccionado
    LaunchedEffect(
        offerActive,
        selectedTestMode,
        autoExecuteEnabled,
        filterMinDpm,
        filterMinDph,
        filterMaxMiles,
        filterMaxMins,
        windowSec
    ) {
        if (!offerActive) return@LaunchedEffect
        remainingSeconds = windowSec

        val payout = simPayoutText.toDoubleOrNull() ?: 0.0
        val miles = (simMilesText.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.1)
        val mins = (simMinutesText.toIntOrNull() ?: 15).coerceAtLeast(1)
        val items = (simItemsText.toIntOrNull() ?: 1).coerceAtLeast(1)

        val snapshot = DoorDashOfferSnapshot(
            merchantName = simMerchant,
            isStacked = simIsStacked,
            payoutDollars = payout,
            distanceMiles = miles,
            estimatedMinutes = mins,
            expectedStoreWaitMinutes = tuning.travelTimeAdjustMinutes,
            itemCount = items,
            minDollarsPerMile = filterMinDpm.toDouble(),
            minDollarsPerHour = filterMinDph.toDouble(),
            maxMiles = filterMaxMiles.toDouble(),
            maxTotalMinutes = filterMaxMins
        )
        val eval = OfferEvaluationEngine.evaluate(snapshot, proUnlocked = true)

        if (autoExecuteEnabled &&
            (selectedTestMode == SimulatorIndividualTestMode.ONLY_AUTO_ACCEPT ||
                selectedTestMode == SimulatorIndividualTestMode.ONLY_AUTO_REJECT ||
                selectedTestMode == SimulatorIndividualTestMode.FULL_COMBINED_MODE)
        ) {
            delay(tuning.acceptDelayMs.coerceIn(250L, 2000L))
            if (offerActive) {
                when (selectedTestMode) {
                    SimulatorIndividualTestMode.ONLY_AUTO_ACCEPT -> {
                        if (eval.decision == OfferDecision.AUTO_ACCEPT) {
                            executeSimulatedAccept("Solo Auto-Aceptar • ${eval.reasonCode}")
                        } else {
                            lastOutcomeBanner = "En espera (Modo Solo Auto-Aceptar): no cumple (${eval.detailedReason})"
                            pushAudit("ℹ Solo Auto-Aceptar: orden no cumple criterios (${eval.reasonCode}).")
                        }
                    }
                    SimulatorIndividualTestMode.ONLY_AUTO_REJECT -> {
                        if (eval.decision == OfferDecision.AUTO_REJECT) {
                            executeSimulatedReject("Solo Auto-Rechazar • ${eval.reasonCode}")
                        } else {
                            lastOutcomeBanner = "En espera (Modo Solo Auto-Rechazar): orden rentable, no se rechaza."
                            pushAudit("ℹ Solo Auto-Rechazar: orden es rentable, no se rechaza.")
                        }
                    }
                    SimulatorIndividualTestMode.FULL_COMBINED_MODE -> {
                        if (eval.decision == OfferDecision.AUTO_ACCEPT) {
                            executeSimulatedAccept("Filtro Completo • ${eval.reasonCode}")
                        } else if (eval.decision == OfferDecision.AUTO_REJECT) {
                            executeSimulatedReject("Filtro Completo • ${eval.reasonCode}")
                        }
                    }
                    else -> Unit
                }
            }
        }

        while (remainingSeconds > 0 && offerActive) {
            delay(1000L)
            remainingSeconds -= 1
        }

        if (remainingSeconds <= 0 && offerActive) {
            when (expireBehavior) {
                TimeoutExpireBehavior.AUTO_REJECT_ON_EXPIRE -> executeSimulatedReject("Tiempo Agotado (${windowSec}s)")
                TimeoutExpireBehavior.AUTO_ACCEPT_IF_PROFITABLE -> {
                    if (eval.decision == OfferDecision.AUTO_ACCEPT) {
                        executeSimulatedAccept("Aceptada al Vencer (${windowSec}s)")
                    } else {
                        executeSimulatedReject("Rechazada al Vencer (${windowSec}s)")
                    }
                }
                TimeoutExpireBehavior.DO_NOTHING -> {
                    offerActive = false
                    lastOutcomeBanner = "⏱ Tiempo de orden finalizado (${windowSec}s) sin pulsación."
                    pushAudit("⏱ Orden expiró tras ${windowSec}s sin tocar pantalla.")
                }
            }
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) VoiceCommandEngine.startListening(context)
    }

    val payoutVal = simPayoutText.toDoubleOrNull() ?: 0.0
    val milesVal = (simMilesText.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.1)
    val minsVal = (simMinutesText.toIntOrNull() ?: 15).coerceAtLeast(1)
    val calcDpm = payoutVal / milesVal
    val calcDph = (payoutVal / (minsVal + tuning.travelTimeAdjustMinutes)) * 60.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.screenBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Laboratorio Avanzado • Simulación DD",
            fontSize = 21.sp,
            fontWeight = tokens.titleWeight,
            color = tokens.titleColor
        )
        Text(
            text = "Prueba individualmente Auto-Aceptar, Auto-Rechazar, Comandos de Voz, Textos Rápidos y Tiempo de Orden antes de usarlos con órdenes reales de DoorDash.",
            fontSize = 12.sp,
            color = tokens.bodyColor
        )

        // 1. Tarjeta de Oferta Simulada Estilo DoorDash con Cuenta Regresiva en Vivo
        Surface(
            shape = tokens.cardShape,
            color = Color(0xFF14171F),
            border = BorderStroke(
                width = 2.dp,
                color = if (offerActive) tokens.acceptGreen else Color(0xFF334155)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (offerActive) "OFERTA DOORDASH EN VIVO" else "ORDEN FINALIZADA",
                        color = if (offerActive) tokens.acceptGreen else Color(0xFF94A3B8),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (offerActive) Color(0xFFFF453A).copy(alpha = 0.22f) else Color(0xFF1E293B)
                    ) {
                        Text(
                            text = if (offerActive) "⏱ ${remainingSeconds}s / ${windowSec}s" else "0s",
                            color = if (offerActive) Color(0xFFFF6961) else Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = simMerchant,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$$simPayoutText",
                        color = Color(0xFF34C759),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 26.sp
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "$simMilesText mi • $simMinutesText min (+${tuning.travelTimeAdjustMinutes}m espera)",
                            color = Color(0xFFCBD5E1),
                            fontSize = 12.sp
                        )
                        Text(
                            text = String.format(Locale.US, "$%.2f/mi • $%.2f/h real", calcDpm, calcDph),
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { (remainingSeconds.toFloat() / windowSec.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) },
                    color = if (remainingSeconds <= 4) Color(0xFFFF453A) else Color(0xFF34C759),
                    modifier = Modifier.fillMaxWidth().height(8.dp)
                )

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (lastOutcomeSuccess) Color(0xFF132A1C) else Color(0xFF2D1618),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = lastOutcomeBanner,
                        color = if (lastOutcomeSuccess) Color(0xFF34C759) else Color(0xFFFF6961),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                sentMessagePreview?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF0A84FF).copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            color = Color.White,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // Escenarios rápidos de prueba + botón Relanzar
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { launchNewSimulatedOffer("Zalat Pizza • Plano", "16.50", "4.0", "20", "4", false) },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.acceptGreen),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Orden Buena ($16.50)", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    Button(
                        onClick = { launchNewSimulatedOffer("Wingstop • Abrams", "4.25", "7.8", "34", "2", true) },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.rejectRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Orden Mala ($4.25)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        }

        // 2. Selector Individual de Función a Probar
        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "1. Elige Qué Función Probar Individualmente",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor
                )
                SimulatorIndividualTestMode.entries.forEach { mode ->
                    val isSel = selectedTestMode == mode
                    OutlinedButton(
                        onClick = {
                            selectedTestMode = mode
                            if (mode == SimulatorIndividualTestMode.ONLY_VOICE_COMMANDS ||
                                mode == SimulatorIndividualTestMode.FULL_COMBINED_MODE
                            ) {
                                VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.VOICE_COMMANDS)
                            } else {
                                VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.FILTERS)
                            }
                        },
                        shape = tokens.buttonShape,
                        border = BorderStroke(
                            if (isSel) 2.dp else 1.dp,
                            if (isSel) tokens.primaryAccent else tokens.bodyColor.copy(alpha = 0.3f)
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isSel) tokens.primaryAccent.copy(alpha = 0.14f) else Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(mode.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = tokens.titleColor)
                                if (isSel) Text("ACTIVO", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = tokens.acceptGreen)
                            }
                            Text(mode.subtitle, fontSize = 11.sp, color = tokens.bodyColor)
                        }
                    }
                }
            }
        }

        // 3. Tiempo de Duración de la Orden y Filtros Avanzados del Simulador
        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "2. Tiempo de Duración de la Orden y Filtros del Simulador",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ejecución automática en simulador", fontSize = 13.sp, color = tokens.titleColor)
                    Switch(checked = autoExecuteEnabled, onCheckedChange = { autoExecuteEnabled = it })
                }

                Text(
                    text = "Duración de la orden antes de actuar/expirar: ${windowSec} segundos",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.primaryAccent
                )
                Slider(
                    value = windowSec.toFloat(),
                    onValueChange = { VoiceCommandEngine.setOfferWindowSeconds(context, it.toInt()) },
                    valueRange = 3f..45f
                )

                Text(
                    text = String.format(Locale.US, "Mínimo $/milla: $%.2f/mi", filterMinDpm),
                    fontSize = 12.sp,
                    color = tokens.titleColor
                )
                Slider(
                    value = filterMinDpm,
                    onValueChange = { filterMinDpm = it },
                    valueRange = 0.75f..4.00f
                )

                Text(
                    text = String.format(Locale.US, "Mínimo $/hora real: $%.0f/h", filterMinDph),
                    fontSize = 12.sp,
                    color = tokens.titleColor
                )
                Slider(
                    value = filterMinDph,
                    onValueChange = { filterMinDph = it },
                    valueRange = 12f..45f
                )

                Text(
                    text = String.format(Locale.US, "Distancia máxima: %.1f millas • Tiempo máx: %d min", filterMaxMiles, filterMaxMins),
                    fontSize = 12.sp,
                    color = tokens.titleColor
                )
                Slider(
                    value = filterMaxMiles,
                    onValueChange = { filterMaxMiles = it },
                    valueRange = 2f..25f
                )

                Button(
                    onClick = { launchNewSimulatedOffer() },
                    shape = tokens.buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Lanzar Orden con Estos Parámetros (${windowSec}s)", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 4. Pruebas Directas de Comando de Voz y Textos Rápidos al Cliente
        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "3. Prueba de Comandos de Voz y Mensajes al Cliente",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor
                )

                OutlinedButton(
                    onClick = {
                        if (isListening) {
                            VoiceCommandEngine.stopListening()
                        } else if (VoiceCommandEngine.hasMicrophonePermission(context)) {
                            VoiceCommandEngine.startListening(context)
                        } else {
                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    shape = tokens.buttonShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isListening) "Micrófono Activo (Toca para detener)" else "Escuchar Mi Voz Ahora (Micrófono Real)",
                        color = tokens.acceptGreen,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (lastTranscript.isNotBlank()) {
                    Text("Audio detectado: \"$lastTranscript\"", fontSize = 12.sp, color = tokens.acceptGreen)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(
                                context = context,
                                spokenText = "Aceptar orden",
                                isSimulation = true,
                                simulatedHasOrder = offerActive,
                                onSimulatedAccept = { executeSimulatedAccept("Voz Simulada") }
                            )
                        },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.acceptGreen),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Voz: Aceptar", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(
                                context = context,
                                spokenText = "Rechazar orden",
                                isSimulation = true,
                                simulatedHasOrder = offerActive,
                                onSimulatedReject = { executeSimulatedReject("Voz Simulada") }
                            )
                        },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.rejectRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Voz: Rechazar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(
                                context = context,
                                spokenText = "Enviar mensaje 1",
                                isSimulation = true,
                                simulatedHasOrder = offerActive
                            )
                        },
                        shape = tokens.buttonShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Texto 1", fontSize = 11.sp, color = tokens.titleColor)
                    }
                    OutlinedButton(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(
                                context = context,
                                spokenText = "Enviar mensaje 2",
                                isSimulation = true,
                                simulatedHasOrder = offerActive
                            )
                        },
                        shape = tokens.buttonShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Texto 2", fontSize = 11.sp, color = tokens.titleColor)
                    }
                    OutlinedButton(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(
                                context = context,
                                spokenText = "Enviar mensaje 3",
                                isSimulation = true,
                                simulatedHasOrder = offerActive
                            )
                        },
                        shape = tokens.buttonShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Texto 3", fontSize = 11.sp, color = tokens.titleColor)
                    }
                }

                if (auditLog.isNotEmpty()) {
                    Text("Bitácora de pruebas en vivo:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = tokens.titleColor)
                    auditLog.take(6).forEach { entry ->
                        Text(text = "• $entry", fontSize = 11.sp, color = tokens.bodyColor)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}
