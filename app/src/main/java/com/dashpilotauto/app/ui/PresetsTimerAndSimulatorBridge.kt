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
import com.dashpilotauto.app.engine.OfferLifecycleAndOptimizationEngine
import com.dashpilotauto.app.engine.PriorityPresetAndDelayEngine
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import com.dashpilotauto.app.voice.AutomationDecisionMode
import com.dashpilotauto.app.voice.TimeoutExpireBehavior
import com.dashpilotauto.app.voice.VoiceCommandEngine
import kotlinx.coroutines.delay

@Composable
private fun DisappearSecondsQuickRow(
    currentSec: Int,
    onSelectSec: (Int) -> Unit
) {
    val tokens = DesignSystemThemeEngine.rememberTokens()
    val presetsSec = listOf(15, 30, 40, 60)
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
    ) {
        presetsSec.forEach { sec ->
            val selected = currentSec == sec
            OutlinedButton(
                onClick = { onSelectSec(sec) },
                shape = tokens.buttonShape,
                border = BorderStroke(
                    if (selected) 2.dp else 1.dp,
                    if (selected) tokens.acceptGreen else tokens.bodyColor.copy(alpha = 0.35f)
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${sec}s",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) tokens.acceptGreen else tokens.titleColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun PresetsAndOfferTimerControlCard() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        PriorityPresetAndDelayEngine.init(context)
        VoiceCommandEngine.init(context)
        OfferLifecycleAndOptimizationEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val tuning by PriorityPresetAndDelayEngine.config.collectAsState()
    val features by VoiceCommandEngine.bubbleFeatures.collectAsState()
    val windowSec by VoiceCommandEngine.offerWindowSeconds.collectAsState()
    val expireBehavior by VoiceCommandEngine.expireBehavior.collectAsState()
    val silentMic by VoiceCommandEngine.silentMicEnabled.collectAsState()
    val autoDisappearOn by OfferLifecycleAndOptimizationEngine.autoDisappearEnabled.collectAsState()
    val disappearSec by OfferLifecycleAndOptimizationEngine.disappearAfterSeconds.collectAsState()
    val voiceIsolatedOn by OfferLifecycleAndOptimizationEngine.voiceIsolatedEnabled.collectAsState()

    var expanded by remember { mutableStateOf(false) }
    val presets = listOf("Pico DFW Rentable", "Rush Rápido", "Lluvia / Alta Demanda")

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
                        text = "Acción: ${windowSec}s • Desaparece en: ${if (autoDisappearOn) "${disappearSec}s" else "Fija"}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = tokens.titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Voz: ${if (voiceIsolatedOn) "ACTIVA" else "APAGADA"} • Auto-Aceptar/Rechazar: ${if (features.autoAcceptEnabled || features.autoRejectEnabled) "ON" else "OFF"}",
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
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // 1. Tiempo de orden abierta para ejecutar acción
            Text(
                text = "1. Tiempo orden abierta para ejecutar acción: ${windowSec}s",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.primaryAccent
            )
            Slider(
                value = windowSec.toFloat(),
                onValueChange = { VoiceCommandEngine.setOfferWindowSeconds(context, it.toInt()) },
                valueRange = 3f..45f
            )

            // 2. Tiempo ajustable para desaparecer la orden simulada si no hay acción (40s por defecto)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "2. Desaparecer orden simulada en: ${disappearSec}s",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.titleColor,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = autoDisappearOn,
                    onCheckedChange = { OfferLifecycleAndOptimizationEngine.setAutoDisappearEnabled(context, it) }
                )
            }
            if (autoDisappearOn) {
                Slider(
                    value = disappearSec.toFloat(),
                    onValueChange = { OfferLifecycleAndOptimizationEngine.setDisappearAfterSeconds(context, it.toInt()) },
                    valueRange = 5f..120f
                )
                DisappearSecondsQuickRow(
                    currentSec = disappearSec,
                    onSelectSec = { OfferLifecycleAndOptimizationEngine.setDisappearAfterSeconds(context, it) }
                )
            }

            // 3. Interruptor aislado para activar/desactivar Comandos de Voz por completo
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "3. Comando de Voz (Desactivar hasta optimizar)",
                    fontSize = 12.sp,
                    color = tokens.titleColor,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = voiceIsolatedOn,
                    onCheckedChange = { enabled ->
                        OfferLifecycleAndOptimizationEngine.setVoiceIsolatedEnabled(context, enabled)
                        if (!enabled) {
                            VoiceCommandEngine.stopListening()
                            VoiceCommandEngine.updateBubbleFeatures(context, features.copy(voiceCommandsEnabled = false))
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
                                    maxLines = 1,
                                    softWrap = false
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

@Composable
fun ConnectedSimulatorVoiceAndTimerCard(
    hasSimulatedOrder: Boolean,
    onAcceptSimulatedOrder: () -> Unit,
    onRejectSimulatedOrder: () -> Unit,
    onHideSimulatedOrderWhenAutoOff: () -> Unit = {}
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { OfferLifecycleAndOptimizationEngine.init(context) }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val features by VoiceCommandEngine.bubbleFeatures.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val windowSec by VoiceCommandEngine.offerWindowSeconds.collectAsState()
    val expireBehavior by VoiceCommandEngine.expireBehavior.collectAsState()
    val autoDisappearOn by OfferLifecycleAndOptimizationEngine.autoDisappearEnabled.collectAsState()
    val disappearSec by OfferLifecycleAndOptimizationEngine.disappearAfterSeconds.collectAsState()
    val voiceIsolatedOn by OfferLifecycleAndOptimizationEngine.voiceIsolatedEnabled.collectAsState()
    val lastExecution by VoiceCommandEngine.lastExecution.collectAsState()
    val lastTranscript by VoiceCommandEngine.lastTranscript.collectAsState()

    val bothAutoOff = !features.autoAcceptEnabled && !features.autoRejectEnabled

    LaunchedEffect(bothAutoOff, voiceIsolatedOn, hasSimulatedOrder) {
        if (bothAutoOff && !voiceIsolatedOn && hasSimulatedOrder) {
            onHideSimulatedOrderWhenAutoOff()
        }
    }

    var actionRemainingSec by remember(hasSimulatedOrder, windowSec) { mutableIntStateOf(windowSec) }
    var disappearRemainingSec by remember(hasSimulatedOrder, disappearSec, autoDisappearOn) { mutableIntStateOf(disappearSec) }

    DisposableEffect(hasSimulatedOrder, voiceIsolatedOn) {
        VoiceCommandEngine.simulatorActiveOrderFlag = hasSimulatedOrder && voiceIsolatedOn
        VoiceCommandEngine.simulatorOnAcceptCallback = if (voiceIsolatedOn) onAcceptSimulatedOrder else null
        VoiceCommandEngine.simulatorOnRejectCallback = if (voiceIsolatedOn) onRejectSimulatedOrder else null
        onDispose {
            VoiceCommandEngine.simulatorActiveOrderFlag = false
            VoiceCommandEngine.simulatorOnAcceptCallback = null
            VoiceCommandEngine.simulatorOnRejectCallback = null
        }
    }

    LaunchedEffect(hasSimulatedOrder, windowSec, expireBehavior) {
        if (!hasSimulatedOrder) return@LaunchedEffect
        actionRemainingSec = windowSec
        while (actionRemainingSec > 0 && hasSimulatedOrder) {
            delay(1000L)
            actionRemainingSec -= 1
        }
        if (actionRemainingSec <= 0 && hasSimulatedOrder) {
            when (expireBehavior) {
                TimeoutExpireBehavior.AUTO_REJECT_ON_EXPIRE -> onRejectSimulatedOrder()
                TimeoutExpireBehavior.AUTO_ACCEPT_IF_PROFITABLE -> onAcceptSimulatedOrder()
                TimeoutExpireBehavior.DO_NOTHING -> Unit
            }
        }
    }

    LaunchedEffect(hasSimulatedOrder, autoDisappearOn, disappearSec) {
        if (!hasSimulatedOrder || !autoDisappearOn) return@LaunchedEffect
        disappearRemainingSec = disappearSec
        while (disappearRemainingSec > 0 && hasSimulatedOrder) {
            delay(1000L)
            disappearRemainingSec -= 1
        }
        if (disappearRemainingSec <= 0 && hasSimulatedOrder) {
            onHideSimulatedOrderWhenAutoOff()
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
                    text = "Simulador DD • Desaparición Ajustable",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = tokens.titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (hasSimulatedOrder) {
                        if (autoDisappearOn) "Oculta en ${disappearRemainingSec}s" else "Orden fija"
                    } else {
                        "Sin orden"
                    },
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    color = if (hasSimulatedOrder) tokens.acceptGreen else tokens.bodyColor,
                    maxLines = 1
                )
            }

            // Interruptor y ajuste libre de segundos para desaparecer la orden simulada (40s por defecto)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Auto-desaparecer orden simulada (${disappearSec}s)",
                    fontSize = 12.sp,
                    color = tokens.titleColor,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = autoDisappearOn,
                    onCheckedChange = { OfferLifecycleAndOptimizationEngine.setAutoDisappearEnabled(context, it) }
                )
            }

            if (autoDisappearOn) {
                Text(
                    text = "Tiempo para desaparecer orden simulada: ${disappearSec}s (por defecto 40s)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.primaryAccent
                )
                Slider(
                    value = disappearSec.toFloat(),
                    onValueChange = { OfferLifecycleAndOptimizationEngine.setDisappearAfterSeconds(context, it.toInt()) },
                    valueRange = 5f..120f
                )
                DisappearSecondsQuickRow(
                    currentSec = disappearSec,
                    onSelectSec = { OfferLifecycleAndOptimizationEngine.setDisappearAfterSeconds(context, it) }
                )
            }

            // Interruptor independiente de Comando de Voz
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (voiceIsolatedOn) "Comando de Voz ACTIVO" else "Comando de Voz DESACTIVADO",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (voiceIsolatedOn) tokens.acceptGreen else tokens.bodyColor,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = voiceIsolatedOn,
                    onCheckedChange = { enabled ->
                        OfferLifecycleAndOptimizationEngine.setVoiceIsolatedEnabled(context, enabled)
                        if (!enabled) {
                            VoiceCommandEngine.stopListening()
                            VoiceCommandEngine.updateBubbleFeatures(context, features.copy(voiceCommandsEnabled = false))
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

            // Control independiente del tiempo de orden abierta para ejecutar acción
            Text(
                text = "Tiempo orden abierta para ejecutar acción: ${windowSec}s (restante: ${actionRemainingSec}s)",
                fontSize = 12.sp,
                color = tokens.titleColor
            )
            Slider(
                value = windowSec.toFloat(),
                onValueChange = { VoiceCommandEngine.setOfferWindowSeconds(context, it.toInt()) },
                valueRange = 3f..45f
            )

            if (voiceIsolatedOn) {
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
                            maxLines = 1,
                            softWrap = false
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
                        Text("Voz: Aceptar", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, softWrap = false)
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
                        Text("Voz: Rechazar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                }
            }

            if (lastTranscript.isNotBlank() && voiceIsolatedOn) {
                Text("Última voz: \"$lastTranscript\"", fontSize = 11.sp, color = tokens.acceptGreen, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            lastExecution?.let { ev ->
                if (voiceIsolatedOn) {
                    Text(ev.guardReason, fontSize = 11.sp, color = tokens.bodyColor)
                }
            }
        }
    }
}
