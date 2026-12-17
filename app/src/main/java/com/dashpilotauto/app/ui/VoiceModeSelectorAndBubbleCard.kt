package com.dashpilotauto.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.voice.AutomationDecisionMode
import com.dashpilotauto.app.voice.VoiceCommandEngine

@Composable
fun VoiceModeSelectorAndBubbleCard(
    bubbleVisible: Boolean,
    isPaused: Boolean,
    onOpenOrToggleBubble: () -> Unit,
    onTogglePause: () -> Unit,
    onExpandBubble: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { VoiceCommandEngine.init(context) }

    val decisionMode by VoiceCommandEngine.decisionMode.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val lastTranscript by VoiceCommandEngine.lastTranscript.collectAsState()
    val lastExecution by VoiceCommandEngine.lastExecution.collectAsState()

    val dark = isSystemInDarkTheme()
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White
    val inactiveBtnBg = if (dark) Color(0xFF2C2C2E) else Color(0xFFE5E7EB)
    val inactiveBtnText = if (dark) Color.White else Color(0xFF111827)
    val titleColor = if (dark) Color.White else Color(0xFF111827)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.VOICE_COMMANDS)
            VoiceCommandEngine.startListening(context)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Modo de Auto-Aceptar / Auto-Rechazar",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = titleColor,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (decisionMode == AutomationDecisionMode.VOICE_COMMANDS) "VOZ" else "FILTROS",
                        color = if (decisionMode == AutomationDecisionMode.VOICE_COMMANDS) Color(0xFF34C759) else Color(0xFF2563EB),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                }

                Text(
                    text = "Elige antes de abrir la burbuja si decides por tus Filtros/Parámetros o mediante Comandos de Voz sin pulsaciones erróneas.",
                    fontSize = 12.sp,
                    color = subColor
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.FILTERS)
                            VoiceCommandEngine.stopListening()
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (decisionMode == AutomationDecisionMode.FILTERS) Color(0xFF2563EB) else inactiveBtnBg
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Por Filtros",
                            color = if (decisionMode == AutomationDecisionMode.FILTERS) Color.White else inactiveBtnText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }

                    Button(
                        onClick = {
                            VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.VOICE_COMMANDS)
                            if (VoiceCommandEngine.hasMicrophonePermission(context)) {
                                VoiceCommandEngine.startListening(context)
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (decisionMode == AutomationDecisionMode.VOICE_COMMANDS) Color(0xFF34C759) else inactiveBtnBg
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Por Voz",
                            color = if (decisionMode == AutomationDecisionMode.VOICE_COMMANDS) Color.Black else inactiveBtnText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                if (decisionMode == AutomationDecisionMode.VOICE_COMMANDS) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (isListening) {
                                    VoiceCommandEngine.stopListening()
                                } else if (VoiceCommandEngine.hasMicrophonePermission(context)) {
                                    VoiceCommandEngine.startListening(context)
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            border = BorderStroke(1.dp, Color(0xFF34C759)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (isListening) "Micrófono Activo (Detener)" else "Activar Escucha de Voz",
                                color = Color(0xFF34C759),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Text(
                        text = "Comandos: \"Aceptar\", \"Rechazar\", \"Mensaje 1\", \"Mensaje 2\", \"Mensaje 3\", \"Llegando\", \"Entregado\", \"Leer oferta\".",
                        fontSize = 11.sp,
                        color = subColor
                    )

                    if (lastTranscript.isNotBlank()) {
                        Text(
                            text = "Última voz: \"$lastTranscript\"",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF34C759)
                        )
                    }
                    lastExecution?.let { ev ->
                        Text(
                            text = ev.guardReason,
                            fontSize = 11.sp,
                            color = if (ev.executed) Color(0xFF34C759) else Color(0xFFFF9F0A)
                        )
                    }
                }
            }
        }

        IosInicioActionsDeck(
            bubbleVisible = bubbleVisible,
            isPaused = isPaused,
            onToggleBubble = onOpenOrToggleBubble,
            onTogglePause = onTogglePause,
            onExpandBubble = onExpandBubble
        )
    }
}

@Composable
fun SimulatorVoiceTestCard(
    hasSimulatedOrder: Boolean,
    onAcceptSimulatedOrder: () -> Unit,
    onRejectSimulatedOrder: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { VoiceCommandEngine.init(context) }

    val decisionMode by VoiceCommandEngine.decisionMode.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val lastExecution by VoiceCommandEngine.lastExecution.collectAsState()

    val dark = isSystemInDarkTheme()
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White
    val inactiveBtnBg = if (dark) Color(0xFF2C2C2E) else Color(0xFFE5E7EB)
    val inactiveBtnText = if (dark) Color.White else Color(0xFF111827)
    val titleColor = if (dark) Color.White else Color(0xFF111827)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) VoiceCommandEngine.startListening(context)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Simulador: Modo Filtros vs Comandos de Voz",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = titleColor
            )
            Text(
                text = "Elige si el simulador evalúa con Filtros o responde a Comandos de Voz (micrófono real o comandos simulados).",
                fontSize = 12.sp,
                color = subColor
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.FILTERS) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (decisionMode == AutomationDecisionMode.FILTERS) Color(0xFF2563EB) else inactiveBtnBg
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Simular Filtros",
                        color = if (decisionMode == AutomationDecisionMode.FILTERS) Color.White else inactiveBtnText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                Button(
                    onClick = { VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.VOICE_COMMANDS) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (decisionMode == AutomationDecisionMode.VOICE_COMMANDS) Color(0xFF34C759) else inactiveBtnBg
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Simular Voz",
                        color = if (decisionMode == AutomationDecisionMode.VOICE_COMMANDS) Color.Black else inactiveBtnText,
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
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isListening) "Detener Micrófono en Simulador" else "Probar con Micrófono Real",
                    color = Color(0xFF34C759),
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
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34C759)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Voz: Aceptar",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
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
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Voz: Rechazar",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        VoiceCommandEngine.processSpokenCommand(
                            context = context,
                            spokenText = "Enviar mensaje 1 al cliente",
                            isSimulation = true,
                            simulatedHasOrder = hasSimulatedOrder
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Voz: Mensaje 1",
                        color = titleColor,
                        fontSize = 12.sp
                    )
                }

                OutlinedButton(
                    onClick = {
                        VoiceCommandEngine.processSpokenCommand(
                            context = context,
                            spokenText = "Enviar segundo mensaje al cliente",
                            isSimulation = true,
                            simulatedHasOrder = hasSimulatedOrder
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Voz: Mensaje 2",
                        color = titleColor,
                        fontSize = 12.sp
                    )
                }
            }

            lastExecution?.let { ev ->
                Text(
                    text = "Resultado voz (${ev.action.name}): ${ev.guardReason}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (ev.executed) Color(0xFF34C759) else Color(0xFFFF9F0A)
                )
                ev.resolvedQuickMessage?.let { msg ->
                    Text(
                        text = "Texto rápido resuelto: \"$msg\"",
                        fontSize = 11.sp,
                        color = subColor
                    )
                }
            }
        }
    }
}
