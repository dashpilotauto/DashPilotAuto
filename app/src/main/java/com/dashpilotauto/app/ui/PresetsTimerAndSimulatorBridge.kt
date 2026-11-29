package com.dashpilotauto.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    val features by VoiceCommandEngine.bubbleFeatures.collectAsState()
    val windowSec by VoiceCommandEngine.offerWindowSeconds.collectAsState()
    val expireBehavior by VoiceCommandEngine.expireBehavior.collectAsState()
    val silentMic by VoiceCommandEngine.silentMicEnabled.collectAsState()

    var expanded by remember { mutableStateOf(false) }
    val presets = listOf("Pico DFW Rentable", "Rush Rápido", "Lluvia / Alta Demanda")
    val voiceDefinitivelyEnabled = features.voiceCommandsEnabled && decisionMode != AutomationDecisionMode.FILTERS
    val autoAcceptRejectBothOff = !features.autoAcceptEnabled && !features.autoRejectEnabled

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Duración Orden Abierta: ${windowSec}s • Voz: ${if (voiceDefinitivelyEnabled) "ON" else "OFF"}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = tokens.titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Auto-Aceptar: ${if (features.autoAcceptEnabled) "ON" else "OFF"} • Auto-Rechazar: ${if (features.autoRejectEnabled) "ON" else "OFF"}",
                        fontSize = 11.sp,
                        color = tokens.bodyColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { expanded = !expanded },
                    shape = tokens.buttonShape,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (expanded) "Ocultar" else "Ajustar",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primaryAccent,
                        maxLines = 1
                    )
                }
            }

            // Parámetro directo: tiempo que dura abierta la orden mientras actúa Voz o Auto-Aceptar/Rechazar
            Text(
                text = "Parámetro Tiempo de Orden Abierta: ${windowSec}s",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.primaryAccent
            )
            Slider(
                value = windowSec.toFloat(),
                onValueChange = { VoiceCommandEngine.setOfferWindowSeconds(context, it.toInt()) },
                valueRange = 3f..45f
            )

            // Interruptores claros de Auto-Aceptar, Auto-Rechazar y Comando de Voz
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Auto-Aceptar + Auto-Rechazar",
                    fontSize = 12.sp,
                    color = tokens.titleColor,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = !autoAcceptRejectOff(features.autoAcceptEnabled, features.autoRejectEnabled),
                    onCheckedChange = { on ->
                        VoiceCommandEngine.updateBubbleFeatures(
                            context,
                            features.copy(autoAcceptEnabled = on, autoRejectEnabled = on)
                        )
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Comando de Voz (OFF = Solo Auto-Aceptar/Rechazar)",
                    fontSize = 12.sp,
                    color = tokens.titleColor,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = voiceDefinitivelyEnabled,
                    onCheckedChange = { enabled ->
                        if (!enabled) {
                            VoiceCommandEngine.stopListening()
                            VoiceCommandEngine.updateBubbleFeatures(
                                context,
                                features.copy(
                                    voiceCommandsEnabled = false,
                                    autoAcceptEnabled = true,
                                    autoRejectEnabled = true
                                )
                            )
                            VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.FILTERS)
                        } else {
                            VoiceCommandEngine.updateBubbleFeatures(context, features.copy(voiceCommandsEnabled = true))
                            VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.VOICE_COMMANDS)
                        }
                    }
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    ) {
                        presets.forEach { preset ->
                            val selected = tuning.activePresetName == preset
                            OutlinedButton(
                                onClick = { PriorityPresetAndDelayEngine.applyPreset(context, preset) },
                                shape = tokens.buttonShape,
                                border = BorderStroke(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) tokens.acceptGreen else tokens.bodyColor.copy(alpha = 0.35f)
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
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

                    TimeoutExpireBehavior.entries.forEach { beh ->
                        val isSel = expireBehavior == beh
                        OutlinedButton(
                            onClick = { VoiceCommandEngine.setExpireBehavior(context, beh) },
                            shape = tokens.buttonShape,
                            border = BorderStroke(1.dp, if (isSel) tokens.primaryAccent else tokens.bodyColor.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(beh.label, fontSize = 11.sp, color = tokens.titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (isSel) Text("ACTIVO", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tokens.acceptGreen)
                            }
                        }
                    }

                    Text(
                        text = "Retardo antes de aceptar: ${tuning.acceptDelayMs} ms",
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
                        Text("Auto-Pausa tras aceptar oferta objetivo", fontSize = 12.sp, color = tokens.titleColor, modifier = Modifier.weight(1f))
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
                        Text("Micrófono silencioso (sin pitido)", fontSize = 12.sp, color = tokens.titleColor, modifier = Modifier.weight(1f))
                        Switch(
                            checked = silentMic,
                            onCheckedChange = { VoiceCommandEngine.setSilentMicEnabled(context, it) }
                        )
                    }
                }
            }
        }
    }
}

private fun autoAcceptRejectOff(acceptOn: Boolean, rejectOn: Boolean): Boolean = !acceptOn && !rejectOn

@Composable
fun ConnectedSimulatorVoiceAndTimerCard(
    hasSimulatedOrder: Boolean,
    onAcceptSimulatedOrder: () -> Unit,
    onRejectSimulatedOrder: () -> Unit,
    onHideSimulatedOrderWhenAutoOff: () -> Unit = {}
) {
    val context = LocalContext.current
    val tokens = DesignSystemThemeEngine.rememberTokens()
    val decisionMode by VoiceCommandEngine.decisionMode.collectAsState()
    val features by VoiceCommandEngine.bubbleFeatures.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val windowSec by VoiceCommandEngine.offerWindowSeconds.collectAsState()
    val expireBehavior by VoiceCommandEngine.expireBehavior.collectAsState()
    val lastExecution by VoiceCommandEngine.lastExecution.collectAsState()
    val lastTranscript by VoiceCommandEngine.lastTranscript.collectAsState()

    val voiceEnabled = features.voiceCommandsEnabled && decisionMode != AutomationDecisionMode.FILTERS
    val bothAutoOff = !features.autoAcceptEnabled && !features.autoRejectEnabled

    // Si autoaceptar y autorechazar están apagados y no está activo el comando de voz, retirar la orden de la pantalla del simulador
    LaunchedEffect(bothAutoOff, voiceEnabled, hasSimulatedOrder) {
        if (bothAutoOff && !voiceEnabled && hasSimulatedOrder) {
            onHideSimulatedOrderWhenAutoOff()
        }
    }

    var remainingSec by remember(hasSimulatedOrder, windowSec) { mutableIntStateOf(windowSec) }

    DisposableEffect(hasSimulatedOrder, voiceEnabled) {
        VoiceCommandEngine.simulatorActiveOrderFlag = hasSimulatedOrder && voiceEnabled
        VoiceCommandEngine.simulatorOnAcceptCallback = if (voiceEnabled) onAcceptSimulatedOrder else null
        VoiceCommandEngine.simulatorOnRejectCallback = if (voiceEnabled) onRejectSimulatedOrder else null
        onDispose {
            VoiceCommandEngine.simulatorActiveOrderFlag = false
            VoiceCommandEngine.simulatorOnAcceptCallback = null
            VoiceCommandEngine.simulatorOnRejectCallback = null
        }
    }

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
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Simulador DD • Voz & Orden Abierta",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = tokens.titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (hasSimulatedOrder) "⏱ ${remainingSec}s" else if (bothAutoOff && !voiceEnabled) "Oculta (Auto OFF)" else "Sin orden",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    color = if (hasSimulatedOrder) tokens.acceptGreen else tokens.bodyColor,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (voiceEnabled) "Comando de Voz ACTIVO" else "Solo Auto-Aceptar / Auto-Rechazar (Voz OFF)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (voiceEnabled) tokens.acceptGreen else tokens.primaryAccent,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = voiceEnabled,
                    onCheckedChange = { enabled ->
                        if (!enabled) {
                            VoiceCommandEngine.stopListening()
                            VoiceCommandEngine.updateBubbleFeatures(
                                context,
                                features.copy(
                                    voiceCommandsEnabled = false,
                                    autoAcceptEnabled = true,
                                    autoRejectEnabled = true
                                )
                            )
                            VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.FILTERS)
                        } else {
                            VoiceCommandEngine.updateBubbleFeatures(context, features.copy(voiceCommandsEnabled = true))
                            VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.VOICE_COMMANDS)
                            if (VoiceCommandEngine.hasMicrophonePermission(context)) {
                                VoiceCommandEngine.startListening(context)
                            } else {
                                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                )
            }

            Text(
                text = "Tiempo orden abierta para ejecutar acción: ${windowSec}s",
                fontSize = 12.sp,
                color = tokens.titleColor
            )
            Slider(
                value = windowSec.toFloat(),
                onValueChange = { VoiceCommandEngine.setOfferWindowSeconds(context, it.toInt()) },
                valueRange = 3f..45f
            )

            if (voiceEnabled) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    OutlinedButton(
                        onClick = {
                            if (isListening) VoiceCommandEngine.stopListening()
                            else if (VoiceCommandEngine.hasMicrophonePermission(context)) VoiceCommandEngine.startListening(context)
                            else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        shape = tokens.buttonShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isListening) "Parar Mic" else "Hablar Orden",
                            color = tokens.acceptGreen,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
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
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Voz: Aceptar", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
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
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Voz: Rechazar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }

            if (lastTranscript.isNotBlank()) {
                Text("Última voz: \"$lastTranscript\"", fontSize = 11.sp, color = tokens.acceptGreen, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            lastExecution?.let { ev ->
                Text(ev.guardReason, fontSize = 11.sp, color = tokens.bodyColor)
            }
        }
    }
}
