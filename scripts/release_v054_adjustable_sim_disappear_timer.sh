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
CURRENT_CODE=${CURRENT_CODE:-57}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 58 ] && NEXT_CODE=58

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.5.4"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.5.4"
export TARGET_NOTES="Novedades de DashPilotAuto v0.5.4 (Build ${NEXT_CODE}):
• Temporizador ajustable de desaparicion de orden simulada (5s a 120s, 40s por defecto) con selector rapido (15s, 30s, 40s, 60s) e interruptor para dejar fija o auto-ocultar.
• Totalmente separado del tiempo de orden abierta para ejecutar accion (Voz / Auto-Aceptar / Auto-Rechazar)."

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
    f"## v{ver_name} (Build {ver_code}) — Temporizador Ajustable de Desaparición de Orden Simulada\n"
    "- **Tiempo de Desaparición Ajustable (5s–120s, 40s por defecto):** Ajusta con slider o chips rápidos (15s, 30s, 40s, 60s) cuándo desaparece la orden simulada si no se ejecuta ninguna acción.\n"
    "- **Independiente del Tiempo de Acción:** Separado por completo del temporizador de orden abierta para ejecutar acción.\n\n"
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

log_green "[2/4] Actualizando OfferLifecycleAndOptimizationEngine.kt y PresetsTimerAndSimulatorBridge.kt con ajuste libre de desaparición (5s-120s)..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/OfferLifecycleAndOptimizationEngine.kt
package com.dashpilotauto.app.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

data class ParsedOfferMetrics(
    val payoutDollars: Double,
    val distanceMiles: Double,
    val estimatedMinutes: Int,
    val dollarsPerMile: Double,
    val dollarsPerHour: Double,
    val isHighValueZoneDfw: Boolean,
    val isApartmentLikely: Boolean,
    val isStackedOffer: Boolean
)

object OfferLifecycleAndOptimizationEngine {
    private const val PREFS_NAME = "dashpilot_lifecycle_opt_v054"
    private const val KEY_AUTO_DISAPPEAR = "auto_disappear_enabled"
    private const val KEY_DISAPPEAR_SEC = "auto_disappear_seconds"
    private const val KEY_VOICE_ISOLATED_ENABLED = "voice_commands_isolated_enabled"

    private val _autoDisappearEnabled = MutableStateFlow(true)
    val autoDisappearEnabled: StateFlow<Boolean> = _autoDisappearEnabled

    // Tiempo ajustable (en segundos) en que desaparece la orden simulada sin acción (40s por defecto)
    private val _disappearAfterSeconds = MutableStateFlow(40)
    val disappearAfterSeconds: StateFlow<Int> = _disappearAfterSeconds

    private val _voiceIsolatedEnabled = MutableStateFlow(false)
    val voiceIsolatedEnabled: StateFlow<Boolean> = _voiceIsolatedEnabled

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _autoDisappearEnabled.value = prefs.getBoolean(KEY_AUTO_DISAPPEAR, true)
        _disappearAfterSeconds.value = prefs.getInt(KEY_DISAPPEAR_SEC, 40).coerceIn(5, 120)
        _voiceIsolatedEnabled.value = prefs.getBoolean(KEY_VOICE_ISOLATED_ENABLED, false)
    }

    fun setAutoDisappearEnabled(context: Context, enabled: Boolean) {
        _autoDisappearEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_DISAPPEAR, enabled)
            .apply()
    }

    fun setDisappearAfterSeconds(context: Context, seconds: Int) {
        val clamped = seconds.coerceIn(5, 120)
        _disappearAfterSeconds.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_DISAPPEAR_SEC, clamped)
            .apply()
    }

    fun setVoiceIsolatedEnabled(context: Context, enabled: Boolean) {
        _voiceIsolatedEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_VOICE_ISOLATED_ENABLED, enabled)
            .apply()
    }

    fun analyzeOfferText(
        rawText: String,
        fallbackPayout: Double = 0.0,
        fallbackMiles: Double = 0.0,
        fallbackMinutes: Int = 15,
        extraBufferMinutes: Int = 2
    ): ParsedOfferMetrics {
        val clean = rawText.replace(",", ".")
        val payoutMatch = Regex("""\$\s*([0-9]+(?:\.[0-9]{1,2})?)""").find(clean)
        val payout = payoutMatch?.groupValues?.get(1)?.toDoubleOrNull() ?: fallbackPayout

        val milesMatch = Regex("""([0-9]+(?:\.[0-9]{1,2})?)\s*(?:mi|miles?|millas?)""", RegexOption.IGNORE_CASE).find(clean)
        val miles = (milesMatch?.groupValues?.get(1)?.toDoubleOrNull() ?: fallbackMiles).coerceAtLeast(0.1)

        val minMatch = Regex("""([0-9]{1,3})\s*(?:min|mins?|minutos?)""", RegexOption.IGNORE_CASE).find(clean)
        val mins = (minMatch?.groupValues?.get(1)?.toIntOrNull() ?: fallbackMinutes).coerceAtLeast(1)

        val totalMins = (mins + extraBufferMinutes.coerceAtLeast(0)).coerceAtLeast(1)
        val dpm = payout / miles
        val dph = (payout / totalMins) * 60.0

        val lower = rawText.lowercase(Locale.US)
        val dfwZones = listOf("plano", "dallas", "garland", "carrollton", "richardson", "mckinney", "balch springs", "uptown", "knox", "lake highlands")
        val highZone = dfwZones.any { lower.contains(it) }
        val aptLikely = listOf("apt", "apt.", "unit", "bldg", "building", "#", "piso", "apartamento").any { lower.contains(it) }
        val stacked = listOf("2 orders", "stacked", "batch", "dos entregas", "múltiple").any { lower.contains(it) }

        return ParsedOfferMetrics(
            payoutDollars = payout,
            distanceMiles = miles,
            estimatedMinutes = mins,
            dollarsPerMile = dpm,
            dollarsPerHour = dph,
            isHighValueZoneDfw = highZone,
            isApartmentLikely = aptLikely,
            isStackedOffer = stacked
        )
    }
}
KTEOF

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
KTEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v054_build.log"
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
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): make simulated order auto-disappear timer adjustable (5s-120s, default 40s) with quick presets and independent action timer" || true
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
