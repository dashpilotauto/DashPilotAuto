package com.dashpilotauto.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
            text = "Comando de Voz y Control de Burbuja",
            fontSize = 21.sp,
            fontWeight = tokens.titleWeight,
            color = tokens.titleColor
        )
        Text(
            text = "Administra cómo decide la burbuja en DoorDash (Filtros, Voz o Dual), configura señales de ejecución y prueba comandos en vivo.",
            fontSize = 13.sp,
            color = tokens.bodyColor
        )

        // Vista previa en vivo de la Burbuja Circular + Burbuja Desplegada Adaptativa
        DynamicBubblePreviewAndControlCard(
            isPaused = isPaused,
            onTogglePause = onTogglePause
        )

        PresetsAndOfferTimerControlCard()

        // Selector de Modo de Automatización
        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "1. Modo de Decisión para Órdenes DoorDash",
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
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected) tokens.acceptGreen.copy(alpha = 0.16f) else Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = mode.label,
                                fontWeight = FontWeight.Bold,
                                color = tokens.titleColor,
                                fontSize = 14.sp
                            )
                            Text(
                                text = if (selected) "ACTIVO" else "Elegir",
                                color = if (selected) tokens.acceptGreen else tokens.primaryAccent,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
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
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isListening) tokens.rejectRed else tokens.acceptGreen
                        ),
                        modifier = Modifier.weight(1f)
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
        }

        // Selector de Funciones Activas dentro de la Burbuja
        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "2. Funciones Activas en la Burbuja Flotante",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor
                )
                FeatureToggleRow("Auto-Aceptar Ofertas (✓)", features.autoAcceptEnabled, tokens.titleColor) {
                    VoiceCommandEngine.updateBubbleFeatures(context, features.copy(autoAcceptEnabled = it))
                }
                FeatureToggleRow("Auto-Rechazar Ofertas (✕)", features.autoRejectEnabled, tokens.titleColor) {
                    VoiceCommandEngine.updateBubbleFeatures(context, features.copy(autoRejectEnabled = it))
                }
                FeatureToggleRow("Comandos de Voz en Burbuja (🎙)", features.voiceCommandsEnabled, tokens.titleColor) {
                    VoiceCommandEngine.updateBubbleFeatures(context, features.copy(voiceCommandsEnabled = it))
                }
                FeatureToggleRow("Textos Rápidos al Cliente (1, 2, 3)", features.quickTextsEnabled, tokens.titleColor) {
                    VoiceCommandEngine.updateBubbleFeatures(context, features.copy(quickTextsEnabled = it))
                }
                FeatureToggleRow("Captura de Portones y Radar Propina", features.gateCaptureEnabled, tokens.titleColor) {
                    VoiceCommandEngine.updateBubbleFeatures(context, features.copy(gateCaptureEnabled = it, hiddenTipRadarEnabled = it))
                }
                FeatureToggleRow("Confirmación por Voz (TTS)", voiceTts, tokens.titleColor) {
                    VoiceCommandEngine.setVoiceFeedbackEnabled(context, it)
                }
                FeatureToggleRow("Señal Háptica / Vibración al Ejecutar", hapticOn, tokens.titleColor) {
                    VoiceCommandEngine.setHapticFeedbackEnabled(context, it)
                }
            }
        }

        // Prueba rápida y guía de comandos
        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "3. Comandos Soportados y Prueba Instantánea",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor
                )
                Text(
                    text = "• Órdenes: \"Aceptar\", \"Agarra\", \"Rechazar\", \"Declinar\", \"Leer oferta\"\n• Cliente: \"Mensaje 1\", \"Segundo mensaje\", \"Mensaje 3\", \"Llegando\", \"Entregado\"\n• Portón y Burbuja: \"Guardar portón 4580\", \"Expandir burbuja\", \"Pausar\", \"Modo voz\", \"Modo filtros\"",
                    fontSize = 12.sp,
                    color = tokens.bodyColor
                )

                val signalBg by animateColorAsState(
                    targetValue = if (signalPulse) tokens.acceptGreen.copy(alpha = 0.28f) else tokens.primaryAccent.copy(alpha = 0.14f),
                    label = "signal_bg"
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = signalBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Señal en vivo: $signalBanner",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = if (signalPulse) tokens.acceptGreen else tokens.titleColor
                        )
                        if (lastTranscript.isNotBlank()) {
                            Text(
                                text = "Último audio detectado: \"$lastTranscript\"",
                                fontSize = 12.sp,
                                color = tokens.bodyColor
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(
                                context = context,
                                spokenText = "Aceptar orden",
                                isSimulation = true,
                                simulatedHasOrder = true
                            )
                        },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.acceptGreen),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Probar: Aceptar", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(
                                context = context,
                                spokenText = "Enviar segundo mensaje",
                                isSimulation = true,
                                simulatedHasOrder = true
                            )
                        },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Probar: Mensaje 2", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                if (history.isNotEmpty()) {
                    Text(
                        text = "Historial reciente de comandos:",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = tokens.titleColor
                    )
                    history.take(5).forEach { item ->
                        Text(
                            text = "${if (item.executed) "✓" else "⚠"} [${item.action.name}] ${item.guardReason}",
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
private fun FeatureToggleRow(
    label: String,
    checked: Boolean,
    textColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 13.sp, color = textColor, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun DynamicBubblePreviewAndControlCard(
    isPaused: Boolean,
    onTogglePause: () -> Unit
) {
    val context = LocalContext.current
    val tokens = DesignSystemThemeEngine.rememberTokens()
    val decisionMode by VoiceCommandEngine.decisionMode.collectAsState()
    val features by VoiceCommandEngine.bubbleFeatures.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val signalPulse by VoiceCommandEngine.commandSignalPulse.collectAsState()
    val signalBanner by VoiceCommandEngine.lastSignalBanner.collectAsState()

    val isVoiceActive = features.voiceCommandsEnabled ||
        decisionMode == AutomationDecisionMode.VOICE_COMMANDS ||
        decisionMode == AutomationDecisionMode.DUAL_FILTERS_AND_VOICE

    val bubbleCircleColor by animateColorAsState(
        targetValue = when {
            signalPulse -> tokens.acceptGreen
            isVoiceActive && isListening -> Color(0xFF0A84FF)
            isPaused -> Color(0xFFFF9F0A)
            else -> tokens.primaryAccent
        },
        label = "bubble_circle_color"
    )

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = BorderStroke(
            width = if (signalPulse) 2.dp else 1.dp,
            color = if (signalPulse) tokens.acceptGreen else tokens.primaryAccent.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Círculo de la burbuja con ícono de Micrófono cuando Comando de Voz está activo
                Surface(
                    shape = CircleShape,
                    color = bubbleCircleColor,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isVoiceActive) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Micrófono Activo en Burbuja",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        } else {
                            Text(
                                text = "DP",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Burbuja Flotante • ${decisionMode.label}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = tokens.titleColor
                    )
                    Text(
                        text = "Señal: $signalBanner",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (signalPulse) tokens.acceptGreen else tokens.bodyColor
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (features.autoAcceptEnabled) "✓ Auto-Aceptar ON" else "✓ Auto-Aceptar OFF",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (features.autoAcceptEnabled) tokens.acceptGreen else tokens.bodyColor
                        )
                        Text(
                            text = if (features.autoRejectEnabled) "✕ Auto-Rechazar ON" else "✕ Auto-Rechazar OFF",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (features.autoRejectEnabled) tokens.rejectRed else tokens.bodyColor
                        )
                    }
                }
            }

            // Panel desplegado dinámico de la burbuja: cambia sus ajustes según la función activa
            if (isVoiceActive) {
                Text(
                    text = "Ajustes de Burbuja Desplegada (Modo Comando de Voz):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryAccent
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(context, "Aceptar orden", isSimulation = true, simulatedHasOrder = true)
                        },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.acceptGreen),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Voz Aceptar", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(context, "Rechazar orden", isSimulation = true, simulatedHasOrder = true)
                        },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.rejectRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Voz Rechazar", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(context, "Mensaje 1", isSimulation = true, simulatedHasOrder = true)
                        },
                        shape = tokens.buttonShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Texto 1", fontSize = 11.sp, color = tokens.titleColor)
                    }
                    OutlinedButton(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(context, "Mensaje 2", isSimulation = true, simulatedHasOrder = true)
                        },
                        shape = tokens.buttonShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Texto 2", fontSize = 11.sp, color = tokens.titleColor)
                    }
                    OutlinedButton(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(context, "Leer oferta", isSimulation = true, simulatedHasOrder = true)
                        },
                        shape = tokens.buttonShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Leer Oferta", fontSize = 11.sp, color = tokens.titleColor)
                    }
                }
            } else {
                Text(
                    text = "Ajustes de Burbuja Desplegada (Modo Automatización por Filtros):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryAccent
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onTogglePause,
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isPaused) tokens.acceptGreen else Color(0xFFFF9F0A)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isPaused) "Producir" else "Pausa",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    Surface(
                        shape = tokens.buttonShape,
                        color = tokens.acceptGreen.copy(alpha = 0.18f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = tokens.acceptGreen, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Verificada", color = tokens.acceptGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    Surface(
                        shape = tokens.buttonShape,
                        color = tokens.rejectRed.copy(alpha = 0.18f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = tokens.rejectRed, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Rechazada", color = tokens.rejectRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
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

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Sistema de Diseño Visual (3 Estilos Reales)",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = tokens.titleColor
            )
            AppDesignSystem.entries.forEach { sys ->
                val isSelected = selected == sys
                OutlinedButton(
                    onClick = { DesignSystemThemeEngine.selectSystem(context, sys) },
                    shape = tokens.buttonShape,
                    border = BorderStroke(
                        if (isSelected) 2.dp else 1.dp,
                        if (isSelected) tokens.primaryAccent else tokens.bodyColor.copy(alpha = 0.3f)
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isSelected) tokens.primaryAccent.copy(alpha = 0.14f) else Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(sys.displayName, fontWeight = FontWeight.Bold, color = tokens.titleColor, fontSize = 14.sp)
                            Text(
                                text = if (isSelected) "APLICADO" else "Aplicar",
                                color = if (isSelected) tokens.acceptGreen else tokens.primaryAccent,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            )
                        }
                        Text(sys.subtitle, fontSize = 11.sp, color = tokens.bodyColor)
                    }
                }
            }

            if (selected == AppDesignSystem.IOS_27_LIQUID_GLASS) {
                Text(
                    text = "Intensidad Liquid Glass iOS 27: ${(glassTint * 100).toInt()}% (${if (glassTint < 0.35f) "Ultra Clear" else if (glassTint > 0.72f) "Fully Tinted" else "Equilibrado"})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.titleColor
                )
                Slider(
                    value = glassTint,
                    onValueChange = { DesignSystemThemeEngine.setLiquidGlassTint(context, it) },
                    valueRange = 0.10f..0.95f
                )
            }
        }
    }
}
