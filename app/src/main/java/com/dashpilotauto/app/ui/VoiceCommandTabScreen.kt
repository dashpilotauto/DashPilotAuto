package com.dashpilotauto.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.engine.OfferLifecycleAndOptimizationEngine
import com.dashpilotauto.app.engine.PriorityPresetAndDelayEngine
import com.dashpilotauto.app.theme.AppDesignSystem
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import com.dashpilotauto.app.voice.AutomationDecisionMode
import com.dashpilotauto.app.voice.VoiceCommandEngine

@Composable
fun VoiceCommandTabScreen(
    isPaused: Boolean = false,
    onTogglePause: () -> Unit = {}
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        VoiceCommandEngine.init(context)
        PriorityPresetAndDelayEngine.init(context)
        OfferLifecycleAndOptimizationEngine.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val decisionMode by VoiceCommandEngine.decisionMode.collectAsState()
    val features by VoiceCommandEngine.bubbleFeatures.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val signalPulse by VoiceCommandEngine.commandSignalPulse.collectAsState()
    val signalBanner by VoiceCommandEngine.lastSignalBanner.collectAsState()
    val lastTranscript by VoiceCommandEngine.lastTranscript.collectAsState()
    val history by VoiceCommandEngine.executionHistory.collectAsState()
    val voiceTts by VoiceCommandEngine.voiceFeedbackEnabled.collectAsState()
    val hapticOn by VoiceCommandEngine.hapticFeedbackEnabled.collectAsState()

    val windowSec by VoiceCommandEngine.offerWindowSeconds.collectAsState()
    val autoDisappearOn by OfferLifecycleAndOptimizationEngine.autoDisappearEnabled.collectAsState()
    val disappearSec by OfferLifecycleAndOptimizationEngine.disappearAfterSeconds.collectAsState()
    val voiceIsolatedOn by OfferLifecycleAndOptimizationEngine.voiceIsolatedEnabled.collectAsState()
    val autoAcceptRejectOn = features.autoAcceptEnabled && features.autoRejectEnabled

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) VoiceCommandEngine.startListening(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.screenBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Comando de Voz y Temporizadores",
            fontSize = 21.sp,
            fontWeight = tokens.titleWeight,
            color = tokens.titleColor
        )

        VoiceStudioProCard()

        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Acción: ${windowSec}s • Desaparece en: ${if (autoDisappearOn) "${disappearSec}s" else "Fija"} • Voz: ${if (voiceIsolatedOn) "ACTIVA" else "APAGADA"} • Auto-Aceptar/Rechazar: ${if (autoAcceptRejectOn) "ON" else "OFF"}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryAccent
                )

                Text(
                    text = "1. Tiempo orden abierta para ejecutar acción: ${windowSec}s",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.titleColor
                )
                Slider(
                    value = windowSec.toFloat(),
                    onValueChange = { VoiceCommandEngine.setOfferWindowSeconds(context, it.toInt()) },
                    valueRange = 3f..45f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "2. Desaparecer orden simulada en: ${disappearSec}s",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.titleColor,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = autoDisappearOn,
                        onCheckedChange = { OfferLifecycleAndOptimizationEngine.setAutoDisappearEnabled(context, it) }
                    )
                }
                Slider(
                    value = disappearSec.toFloat(),
                    onValueChange = { OfferLifecycleAndOptimizationEngine.setDisappearAfterSeconds(context, it.toInt()) },
                    valueRange = 5f..120f
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    listOf(15, 29, 40, 60).forEach { sec ->
                        val sel = disappearSec == sec
                        OutlinedButton(
                            onClick = { OfferLifecycleAndOptimizationEngine.setDisappearAfterSeconds(context, sec) },
                            shape = tokens.buttonShape,
                            border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) tokens.acceptGreen else tokens.bodyColor.copy(alpha = 0.35f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${sec}s",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.titleColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "3. Comando de Voz (Desactivar hasta optimizar)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auto-Aceptar / Auto-Rechazar",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.titleColor,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = autoAcceptRejectOn,
                        onCheckedChange = { on ->
                            VoiceCommandEngine.updateBubbleFeatures(
                                context,
                                features.copy(autoAcceptEnabled = on, autoRejectEnabled = on)
                            )
                        }
                    )
                }
            }
        }

        DynamicBubblePreviewAndControlCard(isPaused = isPaused, onTogglePause = onTogglePause)

        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Modo de Decisión",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor
                )
                AutomationDecisionMode.entries.forEach { mode ->
                    val selected = decisionMode == mode
                    OutlinedButton(
                        onClick = {
                            VoiceCommandEngine.setDecisionMode(context, mode)
                            if (mode != AutomationDecisionMode.FILTERS && VoiceCommandEngine.hasMicrophonePermission(context)) {
                                VoiceCommandEngine.startListening(context)
                            }
                        },
                        shape = tokens.buttonShape,
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) tokens.acceptGreen else tokens.bodyColor.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = mode.label,
                                fontWeight = FontWeight.Bold,
                                color = tokens.titleColor,
                                fontSize = 13.sp
                            )
                            Text(
                                text = if (selected) "ACTIVO" else "Elegir",
                                color = if (selected) tokens.acceptGreen else tokens.primaryAccent,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        if (isListening) VoiceCommandEngine.stopListening()
                        else if (VoiceCommandEngine.hasMicrophonePermission(context)) VoiceCommandEngine.startListening(context)
                        else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    shape = tokens.buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = if (isListening) tokens.rejectRed else tokens.acceptGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = null,
                        tint = if (isListening) Color.White else Color.Black
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isListening) "Detener Micrófono" else "Activar Micrófono",
                        color = if (isListening) Color.White else Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Señales y Prueba Instantánea",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor
                )
                FeatureToggleRow("Confirmación por Voz (TTS)", voiceTts, tokens.titleColor) {
                    VoiceCommandEngine.setVoiceFeedbackEnabled(context, it)
                }
                FeatureToggleRow("Señal Háptica / Vibración", hapticOn, tokens.titleColor) {
                    VoiceCommandEngine.setHapticFeedbackEnabled(context, it)
                }

                val signalBg by animateColorAsState(
                    targetValue = if (signalPulse) tokens.acceptGreen.copy(alpha = 0.28f) else tokens.primaryAccent.copy(alpha = 0.14f),
                    label = "signal_bg_v055"
                )
                Surface(shape = RoundedCornerShape(16.dp), color = signalBg, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Señal: $signalBanner",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = tokens.titleColor
                        )
                        if (lastTranscript.isNotBlank()) {
                            Text(
                                text = "Último audio: \"$lastTranscript\"",
                                fontSize = 11.sp,
                                color = tokens.bodyColor
                            )
                        }
                    }
                }

                if (history.isNotEmpty()) {
                    history.take(4).forEach { item ->
                        Text(
                            text = "${if (item.executed) "✓" else "⚠"} ${item.guardReason}",
                            fontSize = 11.sp,
                            color = if (item.executed) tokens.acceptGreen else Color(0xFFFF9F0A)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}

@Composable
private fun FeatureToggleRow(label: String, checked: Boolean, textColor: Color, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(text = label, fontSize = 13.sp, color = textColor, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun DynamicBubblePreviewAndControlCard(isPaused: Boolean, onTogglePause: () -> Unit) {
    val context = LocalContext.current
    val tokens = DesignSystemThemeEngine.rememberTokens()
    val decisionMode by VoiceCommandEngine.decisionMode.collectAsState()
    val features by VoiceCommandEngine.bubbleFeatures.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val signalPulse by VoiceCommandEngine.commandSignalPulse.collectAsState()
    val signalBanner by VoiceCommandEngine.lastSignalBanner.collectAsState()

    val isVoiceActive = features.voiceCommandsEnabled || decisionMode == AutomationDecisionMode.VOICE_COMMANDS || decisionMode == AutomationDecisionMode.DUAL_FILTERS_AND_VOICE
    val bubbleCircleColor by animateColorAsState(
        targetValue = when {
            signalPulse -> tokens.acceptGreen
            isVoiceActive && isListening -> Color(0xFF2563EB)
            isPaused -> Color(0xFFFF9F0A)
            else -> tokens.primaryAccent
        },
        label = "bubble_circle_v055"
    )

    Surface(shape = tokens.cardShape, color = tokens.cardBackground, border = tokens.cardBorder, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(shape = CircleShape, color = bubbleCircleColor, modifier = Modifier.size(54.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isVoiceActive) {
                            Icon(Icons.Default.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                        } else {
                            Text(
                                text = "DP",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Burbuja • ${decisionMode.label}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = tokens.titleColor
                    )
                    Text(
                        text = "Señal: $signalBanner",
                        fontSize = 12.sp,
                        color = tokens.bodyColor
                    )
                }
                OutlinedButton(onClick = onTogglePause, shape = tokens.buttonShape) {
                    Icon(
                        imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null,
                        tint = tokens.titleColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isPaused) "Reanudar" else "Pausa",
                        fontSize = 11.sp,
                        color = tokens.titleColor
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { VoiceCommandEngine.processSpokenCommand(context, "Aceptar orden", isSimulation = true, simulatedHasOrder = true) },
                    shape = tokens.buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.acceptGreen),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Voz Aceptar",
                        color = Color.Black,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Button(
                    onClick = { VoiceCommandEngine.processSpokenCommand(context, "Rechazar orden", isSimulation = true, simulatedHasOrder = true) },
                    shape = tokens.buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.rejectRed),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Voz Rechazar",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun DesignSystemSelectorCard() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { DesignSystemThemeEngine.init(context) }
    val selected by DesignSystemThemeEngine.selectedSystem.collectAsState()
    val glassTint by DesignSystemThemeEngine.liquidGlassTint.collectAsState()
    val tokens = DesignSystemThemeEngine.rememberTokens()

    Surface(shape = tokens.cardShape, color = tokens.cardBackground, border = tokens.cardBorder, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Sistema de Diseño Visual",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = tokens.titleColor
            )
            AppDesignSystem.entries.forEach { sys ->
                val isSelected = selected == sys
                OutlinedButton(
                    onClick = { DesignSystemThemeEngine.selectSystem(context, sys) },
                    shape = tokens.buttonShape,
                    border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) tokens.primaryAccent else tokens.bodyColor.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = sys.displayName,
                            fontWeight = FontWeight.Bold,
                            color = tokens.titleColor,
                            fontSize = 13.sp
                        )
                        Text(
                            text = if (isSelected) "APLICADO" else "Aplicar",
                            color = if (isSelected) tokens.acceptGreen else tokens.primaryAccent,
                            fontSize = 11.sp
                        )
                    }
                }
            }
            if (selected == AppDesignSystem.IOS_27_LIQUID_GLASS) {
                Slider(value = glassTint, onValueChange = { DesignSystemThemeEngine.setLiquidGlassTint(context, it) }, valueRange = 0.10f..0.95f)
            }
        }
    }
}
