#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
GDIM="\033[0;32m"
R="\033[0m"

log_green() {
  printf "${G}%s${R}\n" "$1"
}

draw_green_bar() {
  local pct="$1"
  local label="$2"
  local width=30
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  local i=0
  while [ "$i" -lt "$filled" ]; do done_str="${done_str}#"; i=$((i + 1)); done
  i=0
  while [ "$i" -lt "$empty" ]; do todo_str="${todo_str}-"; i=$((i + 1)); done
  printf "\r${G}[%s${GDIM}%s${G}] %3d%% %s${R}" "$done_str" "$todo_str" "$pct" "$label"
}

trap 'printf "${G}Proceso terminado en verde.${R}\n"' EXIT

GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"

CURRENT_CODE=$(grep -E 'versionCode' "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
CURRENT_CODE=${CURRENT_CODE:-58}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 59 ] && NEXT_CODE=59

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.5.5"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.5.5"
export TARGET_NOTES="Novedades de DashPilotAuto v0.5.5 (Build ${NEXT_CODE}):
• Restringe los controles e interruptores de Tiempo orden abierta, Desaparecer orden simulada, Comando de Voz (Desactivar hasta optimizar) y estado Accion/Desaparece/Voz/Auto-Aceptar-Rechazar exclusivamente a la pestana Comando de Voz."

log_green "[1/4] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE}, version.json y CHANGELOG.md..."
python3 - <<'PYEOF'
import json, os, re
from pathlib import Path

gradle_path = Path(os.environ["TARGET_GRADLE_FILE"])
ver_name = os.environ["TARGET_VER_NAME"]
ver_code = os.environ["TARGET_VER_CODE"]

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}{ver_code}", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}{ver_name}{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

changelog_md = Path("CHANGELOG.md")
entry = (
    f"## v{ver_name} (Build {ver_code}) — Controles de Voz y Temporizadores Exclusivos en Comando de Voz\n"
    "- **Exclusividad en Pestaña Comando de Voz:** Mueve y restringe los controles de tiempo de orden abierta, desaparición de orden simulada y desactivación/activación de voz exclusivamente a la pestaña Comando de Voz.\n\n"
)
if changelog_md.exists():
    existing = changelog_md.read_text(encoding="utf-8")
    if f"## v{ver_name} (Build {ver_code})" not in existing:
        changelog_md.write_text(entry + existing, encoding="utf-8")
else:
    changelog_md.write_text("# ChangeLog Histórico de DashPilotAuto\n\n" + entry, encoding="utf-8")

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": int(ver_code),
    "versionName": ver_name,
    "downloadUrl": f"https://github.com/dashpilotauto/DashPilotAuto/releases/download/v{ver_name}/app-debug.apk",
    "releaseNotes": os.environ["TARGET_NOTES"]
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[2/4] Restringiendo esos interruptores y controles exclusivamente a VoiceCommandTabScreen.kt..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/PresetsTimerAndSimulatorBridge.kt
package com.dashpilotauto.app.ui

import androidx.compose.runtime.*
import com.dashpilotauto.app.engine.OfferLifecycleAndOptimizationEngine
import com.dashpilotauto.app.engine.PriorityPresetAndDelayEngine
import com.dashpilotauto.app.voice.TimeoutExpireBehavior
import com.dashpilotauto.app.voice.VoiceCommandEngine
import kotlinx.coroutines.delay

@Composable
fun PresetsAndOfferTimerControlCard() {
    // Configuraciones de voz y temporizadores restringidas exclusivamente a la pestaña Comando de Voz
}

@Composable
fun ConnectedSimulatorVoiceAndTimerCard(
    hasSimulatedOrder: Boolean,
    onAcceptSimulatedOrder: () -> Unit,
    onRejectSimulatedOrder: () -> Unit,
    onHideSimulatedOrderWhenAutoOff: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        OfferLifecycleAndOptimizationEngine.init(context)
        VoiceCommandEngine.init(context)
    }

    val features by VoiceCommandEngine.bubbleFeatures.collectAsState()
    val windowSec by VoiceCommandEngine.offerWindowSeconds.collectAsState()
    val expireBehavior by VoiceCommandEngine.expireBehavior.collectAsState()
    val autoDisappearOn by OfferLifecycleAndOptimizationEngine.autoDisappearEnabled.collectAsState()
    val disappearSec by OfferLifecycleAndOptimizationEngine.disappearAfterSeconds.collectAsState()
    val voiceIsolatedOn by OfferLifecycleAndOptimizationEngine.voiceIsolatedEnabled.collectAsState()

    val bothAutoOff = !features.autoAcceptEnabled && !features.autoRejectEnabled

    LaunchedEffect(bothAutoOff, voiceIsolatedOn, hasSimulatedOrder) {
        if (bothAutoOff && !voiceIsolatedOn && hasSimulatedOrder) {
            onHideSimulatedOrderWhenAutoOff()
        }
    }

    LaunchedEffect(hasSimulatedOrder, windowSec, expireBehavior) {
        if (!hasSimulatedOrder) return@LaunchedEffect
        var actionLeft = windowSec
        while (actionLeft > 0 && hasSimulatedOrder) {
            delay(1000L)
            actionLeft -= 1
        }
        if (actionLeft <= 0 && hasSimulatedOrder) {
            when (expireBehavior) {
                TimeoutExpireBehavior.AUTO_REJECT_ON_EXPIRE -> onRejectSimulatedOrder()
                TimeoutExpireBehavior.AUTO_ACCEPT_IF_PROFITABLE -> onAcceptSimulatedOrder()
                TimeoutExpireBehavior.DO_NOTHING -> Unit
            }
        }
    }

    LaunchedEffect(hasSimulatedOrder, autoDisappearOn, disappearSec) {
        if (!hasSimulatedOrder || !autoDisappearOn) return@LaunchedEffect
        var disappearLeft = disappearSec
        while (disappearLeft > 0 && hasSimulatedOrder) {
            delay(1000L)
            disappearLeft -= 1
        }
        if (disappearLeft <= 0 && hasSimulatedOrder) {
            onHideSimulatedOrderWhenAutoOff()
        }
    }
}
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/VoiceCommandTabScreen.kt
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
    val autoAcceptRejectOn = features.autoAcceptEnabled || features.autoRejectEnabled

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

        // Panel exclusivo de estado y los 3 controles solicitados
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

                // 1. Tiempo orden abierta para ejecutar acción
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

                // 2. Desaparecer orden simulada en: Xs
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
                            Text("${sec}s", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.titleColor, maxLines = 1, softWrap = false)
                        }
                    }
                }

                // 3. Comando de Voz (Desactivar hasta optimizar)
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
                Text("Modo de Decisión", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = tokens.titleColor)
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
                            Text(mode.label, fontWeight = FontWeight.Bold, color = tokens.titleColor, fontSize = 13.sp)
                            Text(if (selected) "ACTIVO" else "Elegir", color = if (selected) tokens.acceptGreen else tokens.primaryAccent, fontSize = 12.sp)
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
                    Icon(if (isListening) Icons.Default.MicOff else Icons.Default.Mic, contentDescription = null, tint = if (isListening) Color.White else Color.Black)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isListening) "Detener Micrófono" else "Activar Micrófono", color = if (isListening) Color.White else Color.Black, fontWeight = FontWeight.Bold)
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
                Text("Señales y Prueba Instantánea", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = tokens.titleColor)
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
                Surface(shape = RoundedCornerShape(14.dp), color = signalBg, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Señal: $signalBanner", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = tokens.titleColor)
                        if (lastTranscript.isNotBlank()) Text("Último audio: \"$lastTranscript\"", fontSize = 11.sp, color = tokens.bodyColor)
                    }
                }

                if (history.isNotEmpty()) {
                    history.take(4).forEach { item ->
                        Text("${if (item.executed) "✓" else "⚠"} ${item.guardReason}", fontSize = 11.sp, color = if (item.executed) tokens.acceptGreen else Color(0xFFFF9F0A))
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
        Text(label, fontSize = 13.sp, color = textColor, modifier = Modifier.weight(1f))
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
            isVoiceActive && isListening -> Color(0xFF0A84FF)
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
                        if (isVoiceActive) Icon(Icons.Default.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                        else Text("DP", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Burbuja • ${decisionMode.label}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = tokens.titleColor)
                    Text("Señal: $signalBanner", fontSize = 12.sp, color = tokens.bodyColor)
                }
                OutlinedButton(onClick = onTogglePause, shape = tokens.buttonShape) {
                    Icon(if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause, contentDescription = null, tint = tokens.titleColor, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isPaused) "Producir" else "Pausa", fontSize = 11.sp, color = tokens.titleColor)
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
                    Text("Voz Aceptar", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { VoiceCommandEngine.processSpokenCommand(context, "Rechazar orden", isSimulation = true, simulatedHasOrder = true) },
                    shape = tokens.buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.rejectRed),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Voz Rechazar", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
            Text("Sistema de Diseño Visual", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = tokens.titleColor)
            com.dashpilotauto.app.theme.AppDesignSystem.entries.forEach { sys ->
                val isSelected = selected == sys
                OutlinedButton(
                    onClick = { DesignSystemThemeEngine.selectSystem(context, sys) },
                    shape = tokens.buttonShape,
                    border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) tokens.primaryAccent else tokens.bodyColor.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(sys.displayName, fontWeight = FontWeight.Bold, color = tokens.titleColor, fontSize = 13.sp)
                        Text(if (isSelected) "APLICADO" else "Aplicar", color = if (isSelected) tokens.acceptGreen else tokens.primaryAccent, fontSize = 11.sp)
                    }
                }
            }
            if (selected == com.dashpilotauto.app.theme.AppDesignSystem.IOS_27_LIQUID_GLASS) {
                Slider(value = glassTint, onValueChange = { DesignSystemThemeEngine.setLiquidGlassTint(context, it) }, valueRange = 0.10f..0.95f)
            }
        }
    }
}
KTEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v055_build.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando ${TARGET_TAG}..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_green_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_green_bar 100 "BUILD SUCCESSFUL"
  printf "\n"
else
  draw_green_bar "$pct" "BUILD FAILED"
  printf "\n"
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 30 | awk -v g="$G" -v r="$R" '{print g $0 r}'
  exit 1
fi

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -s "$APK_PATH" ]; then
  log_green "ERROR: No se encontró app-debug.apk."
  exit 1
fi

log_green "[4/4] Subiendo cambios a GitHub (main), publicando Release ${TARGET_TAG} y verificando SHA-256..."
git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): restrict voice & offer timer switches exclusively to VoiceCommandTabScreen" || true
git push origin main

if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
  gh release edit "$TARGET_TAG" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
else
  gh release create "$TARGET_TAG" "$APK_PATH" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
fi

sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TARGET_TAG}/app-debug.apk"
TMP_APK="/tmp/verify_${TARGET_TAG}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o "/tmp/verify_${TARGET_TAG}_version.json" -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
APK_CODE=$(curl -s -L -o "$TMP_APK" -w "%{http_code}" "$APK_URL")

if command -v sha256sum >/dev/null 2>&1; then
  LOCAL_HASH=$(sha256sum "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(sha256sum "$TMP_APK" | awk '{print $1}')
else
  LOCAL_HASH=$(shasum -a 256 "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(shasum -a 256 "$TMP_APK" | awk '{print $1}')
fi

log_green "HTTP version.json -> ${JSON_CODE} | HTTP APK -> ${APK_CODE}"
log_green "SHA-256 local:  ${LOCAL_HASH}"
log_green "SHA-256 GitHub: ${REMOTE_HASH}"

if [ "$JSON_CODE" = "200" ] && [ "$APK_CODE" = "200" ] && [ "$LOCAL_HASH" = "$REMOTE_HASH" ]; then
  log_green "EXITO TOTAL: ${TARGET_TAG} (Build ${TARGET_VER_CODE}) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
