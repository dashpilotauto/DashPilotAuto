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
CURRENT_CODE=${CURRENT_CODE:-55}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 56 ] && NEXT_CODE=56

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.5.2"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.5.2"
export TARGET_NOTES="Novedades de DashPilotAuto v0.5.2 (Build ${NEXT_CODE}):
• Corrige botones y chips recortados en Simulador DD con scroll horizontal limpio y maxLines=1.
• Oculta la orden simulada en pantalla cuando Auto-Aceptar y Auto-Rechazar estan apagados (salvo prueba de voz activa).
• Agrega parametro formal de Duracion de Orden Abierta (3s-45s) en filtros/ajustes para Comando de Voz, Auto-Aceptar y Auto-Rechazar.
• Incluye verificador previo de reglas y voz sobre la orden simulada antes de operar en DoorDash real."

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
    f"## v{ver_name} (Build {ver_code}) — Corrección de Botones en Simulador DD, Ocultación Sin Auto-Acción y Parámetro de Duración Abierta\n"
    "- **Corrección de UI en Simulador DD:** Chips y botones con scroll horizontal limpio, sin recortes ni superposición de texto.\n"
    "- **Ocultación de Orden Cuando Auto-Aceptar/Rechazar Está Apagado:** Retira la orden simulada en pantalla si autoaceptar y autorechazar están desactivados (y no se está probando voz).\n"
    "- **Parámetro de Tiempo de Orden Abierta:** Configura en filtros y simulación cuántos segundos permanece abierta la orden mientras actúa Voz, Auto-Aceptar o Auto-Rechazar.\n\n"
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

log_green "[2/4] Actualizando PresetsTimerAndSimulatorBridge.kt y DashPilotScreen.kt..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/PresetsTimerAndSimulatorBridge.kt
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
KTEOF

python3 - <<'PYEOF'
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")

    # Evitar que chips o botones en filas se recorten o encimen
    stxt = stxt.replace("maxLines = 1", "maxLines = 1, softWrap = false")
    if "androidx.compose.foundation.horizontalScroll" not in stxt:
        stxt = stxt.replace(
            "import androidx.compose.foundation.layout.*",
            "import androidx.compose.foundation.horizontalScroll\nimport androidx.compose.foundation.layout.*\nimport androidx.compose.foundation.rememberScrollState",
            1
        )
    screen.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v052_build.log"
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
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): fix clipped simulator buttons/chips, hide simulated order when auto-accept/reject is off, and add open-order duration parameter" || true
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
