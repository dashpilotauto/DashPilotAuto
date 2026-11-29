package com.dashpilotauto.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.engine.PriorityPresetAndDelayEngine
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import com.dashpilotauto.app.voice.AutomationDecisionMode
import com.dashpilotauto.app.voice.TimeoutExpireBehavior
import com.dashpilotauto.app.voice.VoiceCommandEngine
import kotlinx.coroutines.delay

@Composable
fun PresetsAndOfferTimerControlCard() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        PriorityPresetAndDelayEngine.init(context)
        VoiceCommandEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val tuning by PriorityPresetAndDelayEngine.config.collectAsState()
    val decisionMode by VoiceCommandEngine.decisionMode.collectAsState()
    val windowSec by VoiceCommandEngine.offerWindowSeconds.collectAsState()
    val expireBehavior by VoiceCommandEngine.expireBehavior.collectAsState()
    val silentMic by VoiceCommandEngine.silentMicEnabled.collectAsState()

    val presets = listOf("Pico DFW Rentable", "Rush Rápido", "Lluvia / Alta Demanda")

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Presets Rápidos y Tiempo de Duración de Oferta",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = tokens.titleColor
            )
            Text(
                text = "Elige un perfil preconfigurado, el retardo de toque humano y cuánto tiempo dura la orden en pantalla antes de aceptar/rechazar.",
                fontSize = 12.sp,
                color = tokens.bodyColor
            )

            // Selector de Presets directo en Filtros
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                presets.forEach { preset ->
                    val selected = tuning.activePresetName == preset
                    OutlinedButton(
                        onClick = { PriorityPresetAndDelayEngine.applyPreset(context, preset) },
                        shape = tokens.buttonShape,
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) tokens.acceptGreen else tokens.bodyColor.copy(alpha = 0.35f)
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected) tokens.acceptGreen.copy(alpha = 0.16f) else Color.Transparent
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = preset.substringBefore(" "),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.titleColor,
                            maxLines = 1
                        )
                    }
                }
            }

            // Temporizador configurable de duración de la oferta
            Text(
                text = "Duración máxima de oferta en pantalla: ${windowSec}s (${decisionMode.label})",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.primaryAccent
            )
            Slider(
                value = windowSec.toFloat(),
                onValueChange = { VoiceCommandEngine.setOfferWindowSeconds(context, it.toInt()) },
                valueRange = 3f..45f
            )

            // Acción al vencer el tiempo de la oferta
            Text(
                text = "Al vencer los ${windowSec}s:",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.titleColor
            )
            TimeoutExpireBehavior.entries.forEach { beh ->
                val isSel = expireBehavior == beh
                OutlinedButton(
                    onClick = { VoiceCommandEngine.setExpireBehavior(context, beh) },
                    shape = tokens.buttonShape,
                    border = BorderStroke(1.dp, if (isSel) tokens.primaryAccent else tokens.bodyColor.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(beh.label, fontSize = 12.sp, color = tokens.titleColor)
                        if (isSel) Text("ACTIVO", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.acceptGreen)
                    }
                }
            }

            // Retardo humanizado antes de aceptar y Auto-Pausa tras captura
            Text(
                text = "Retardo humano antes de aceptar: ${tuning.acceptDelayMs} ms",
                fontSize = 12.sp,
                color = tokens.titleColor
            )
            Slider(
                value = tuning.acceptDelayMs.toFloat(),
                onValueChange = { PriorityPresetAndDelayEngine.updateTuning(context, acceptDelayMs = it.toLong()) },
                valueRange = 0f..2500f
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Auto-Pausa tras aceptar oferta objetivo", fontSize = 13.sp, color = tokens.titleColor, modifier = Modifier.weight(1f))
                Switch(
                    checked = tuning.stopAfterCatchEnabled,
                    onCheckedChange = { PriorityPresetAndDelayEngine.updateTuning(context, stopAfterCatchEnabled = it) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Micrófono silencioso (sin pitido al escuchar)", fontSize = 13.sp, color = tokens.titleColor, modifier = Modifier.weight(1f))
                Switch(
                    checked = silentMic,
                    onCheckedChange = { VoiceCommandEngine.setSilentMicEnabled(context, it) }
                )
            }
        }
    }
}

@Composable
fun ConnectedSimulatorVoiceAndTimerCard(
    hasSimulatedOrder: Boolean,
    onAcceptSimulatedOrder: () -> Unit,
    onRejectSimulatedOrder: () -> Unit
) {
    val context = LocalContext.current
    val tokens = DesignSystemThemeEngine.rememberTokens()
    val decisionMode by VoiceCommandEngine.decisionMode.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val windowSec by VoiceCommandEngine.offerWindowSeconds.collectAsState()
    val expireBehavior by VoiceCommandEngine.expireBehavior.collectAsState()
    val lastExecution by VoiceCommandEngine.lastExecution.collectAsState()
    val lastTranscript by VoiceCommandEngine.lastTranscript.collectAsState()

    var remainingSec by remember(hasSimulatedOrder, windowSec) { mutableIntStateOf(windowSec) }

    // Conectar el micrófono real del VoiceCommandEngine directamente a la orden del Simulador
    DisposableEffect(hasSimulatedOrder) {
        VoiceCommandEngine.simulatorActiveOrderFlag = hasSimulatedOrder
        VoiceCommandEngine.simulatorOnAcceptCallback = onAcceptSimulatedOrder
        VoiceCommandEngine.simulatorOnRejectCallback = onRejectSimulatedOrder
        onDispose {
            VoiceCommandEngine.simulatorActiveOrderFlag = false
            VoiceCommandEngine.simulatorOnAcceptCallback = null
            VoiceCommandEngine.simulatorOnRejectCallback = null
        }
    }

    // Temporizador real en el simulador mientras la orden está activa
    LaunchedEffect(hasSimulatedOrder, windowSec, expireBehavior) {
        if (!hasSimulatedOrder) return@LaunchedEffect
        remainingSec = windowSec
        while (remainingSec > 0 && hasSimulatedOrder) {
            delay(1000L)
            remainingSec -= 1
        }
        if (remainingSec <= 0 && hasSimulatedOrder) {
            when (expireBehavior) {
                TimeoutExpireBehavior.AUTO_REJECT_ON_EXPIRE -> onRejectSimulatedOrder()
                TimeoutExpireBehavior.AUTO_ACCEPT_IF_PROFITABLE -> onAcceptSimulatedOrder()
                TimeoutExpireBehavior.DO_NOTHING -> Unit
            }
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) VoiceCommandEngine.startListening(context)
    }

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Simulador Conectado: Voz + Filtros + Timer",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (hasSimulatedOrder) "⏱ ${remainingSec}s" else "Sin orden",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    color = if (hasSimulatedOrder) tokens.acceptGreen else tokens.bodyColor
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.FILTERS) },
                    shape = tokens.buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (decisionMode == AutomationDecisionMode.FILTERS) tokens.primaryAccent else Color(0xFF2C2C2E)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Modo Filtros", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.VOICE_COMMANDS)
                        if (VoiceCommandEngine.hasMicrophonePermission(context)) {
                            VoiceCommandEngine.startListening(context)
                        } else {
                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    shape = tokens.buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (decisionMode != AutomationDecisionMode.FILTERS) tokens.acceptGreen else Color(0xFF2C2C2E)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Modo Voz",
                        color = if (decisionMode != AutomationDecisionMode.FILTERS) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }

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
                    text = if (isListening) "Micrófono Silencioso Escuchando (Detener)" else "Activar Micrófono en Simulador",
                    color = tokens.acceptGreen,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        VoiceCommandEngine.processSpokenCommand(
                            context = context,
                            spokenText = "Aceptar orden",
                            isSimulation = true,
                            simulatedHasOrder = hasSimulatedOrder,
                            onSimulatedAccept = onAcceptSimulatedOrder,
                            onSimulatedReject = onRejectSimulatedOrder
                        )
                    },
                    shape = tokens.buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.acceptGreen),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Simular Voz: Aceptar", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        VoiceCommandEngine.processSpokenCommand(
                            context = context,
                            spokenText = "Rechazar orden",
                            isSimulation = true,
                            simulatedHasOrder = hasSimulatedOrder,
                            onSimulatedAccept = onAcceptSimulatedOrder,
                            onSimulatedReject = onRejectSimulatedOrder
                        )
                    },
                    shape = tokens.buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.rejectRed),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Simular Voz: Rechazar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            if (lastTranscript.isNotBlank()) {
                Text(
                    text = "Voz detectada: \"$lastTranscript\"",
                    fontSize = 12.sp,
                    color = tokens.acceptGreen,
                    fontWeight = FontWeight.SemiBold
                )
            }
            lastExecution?.let { ev ->
                Text(
                    text = ev.guardReason,
                    fontSize = 11.sp,
                    color = if (ev.executed) tokens.acceptGreen else Color(0xFFFF9F0A)
                )
            }
        }
    }
}
