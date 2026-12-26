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
CURRENT_CODE=${CURRENT_CODE:-51}
NEXT_CODE=$((CURRENT_CODE + 1))

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.4.8"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.4.8"
export TARGET_NOTES="DashPilotAuto v0.4.8 (Build ${NEXT_CODE}): Adapta funciones clave de automatizacion de bloques (presets de filtros, subfiltros con prioridad, retardo configurable de aceptacion, ajuste de tiempo de traslado y auto-pausa tras captura) al motor de DoorDash."

log_green "[1/4] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE}, version.json y CHANGELOG.md..."
python3 - <<'PYEOF'
import os
import re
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
    f"## v{ver_name} (Build {ver_code}) — Presets, Subfiltros Prioritarios, Retardo Configurable y Auto-Pausa\n"
    "- **Presets y Subfiltros Prioritarios:** Perfiles rápidos para DoorDash con prioridad de reglas, retardo ajustable antes de aceptar y margen de tiempo de traslado.\n"
    "- **Auto-Pausa Tras Captura:** Pausa automática opcional tras aceptar una oferta objetivo para evitar ofertas no deseadas.\n\n"
)
if changelog_md.exists():
    existing = changelog_md.read_text(encoding="utf-8")
    if f"## v{ver_name} (Build {ver_code})" not in existing:
        changelog_md.write_text(entry + existing, encoding="utf-8")
else:
    changelog_md.write_text("# ChangeLog Histórico de DashPilotAuto\n\n" + entry, encoding="utf-8")
PYEOF

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": ${TARGET_VER_CODE},
  "versionName": "${TARGET_VER_NAME}",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TARGET_TAG}/app-debug.apk",
  "releaseNotes": "${TARGET_NOTES}"
}
JSONEOF

log_green "[2/4] Creando PriorityPresetAndDelayEngine.kt para DoorDash..."
mkdir -p app/src/main/java/com/dashpilotauto/app/engine

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/PriorityPresetAndDelayEngine.kt
package com.dashpilotauto.app.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.random.Random

data class PriorityOfferRule(
    val id: String,
    val priorityRank: Int,
    val name: String,
    val minPayDollars: Double,
    val minDollarsPerMile: Double,
    val maxMiles: Double,
    val enabled: Boolean = true
)

data class AutomationTuningConfig(
    val activePresetName: String = "Pico DFW Rentable",
    val acceptDelayMs: Long = 350L,
    val travelTimeAdjustMinutes: Int = 3,
    val stopAfterCatchEnabled: Boolean = false,
    val pausedAfterCatch: Boolean = false,
    val priorityRules: List<PriorityOfferRule> = listOf(
        PriorityOfferRule("p1_high_value", 1, "Prioridad 1 • Alto $/mi y pago sólido", 9.0, 2.20, 8.0, true),
        PriorityOfferRule("p2_fast_run", 2, "Prioridad 2 • Entrega rápida corta", 6.5, 1.80, 4.5, true),
        PriorityOfferRule("p3_steady", 3, "Prioridad 3 • Base rentable", 5.5, 1.50, 10.0, true)
    )
)

object PriorityPresetAndDelayEngine {
    private const val PREFS_NAME = "dashpilot_flex_adapted_v048"
    private const val KEY_PRESET = "active_preset_name"
    private const val KEY_DELAY_MS = "accept_delay_ms"
    private const val KEY_TRAVEL_ADJ = "travel_time_adj_min"
    private const val KEY_STOP_AFTER_CATCH = "stop_after_catch"
    private const val KEY_PAUSED_AFTER_CATCH = "paused_after_catch"

    private val _config = MutableStateFlow(AutomationTuningConfig())
    val config: StateFlow<AutomationTuningConfig> = _config

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val preset = prefs.getString(KEY_PRESET, "Pico DFW Rentable") ?: "Pico DFW Rentable"
        val delayMs = prefs.getLong(KEY_DELAY_MS, 350L).coerceIn(0L, 4000L)
        val travelAdj = prefs.getInt(KEY_TRAVEL_ADJ, 3).coerceIn(0, 25)
        val stopAfter = prefs.getBoolean(KEY_STOP_AFTER_CATCH, false)
        val paused = prefs.getBoolean(KEY_PAUSED_AFTER_CATCH, false)

        _config.value = applyPresetValues(preset, delayMs, travelAdj, stopAfter, paused)
    }

    fun applyPreset(context: Context, presetName: String) {
        val cur = _config.value
        val updated = applyPresetValues(
            presetName = presetName,
            delayMs = cur.acceptDelayMs,
            travelAdj = cur.travelTimeAdjustMinutes,
            stopAfter = cur.stopAfterCatchEnabled,
            paused = cur.pausedAfterCatch
        )
        _config.value = updated
        persist(context)
    }

    fun updateTuning(
        context: Context,
        acceptDelayMs: Long? = null,
        travelTimeAdjustMinutes: Int? = null,
        stopAfterCatchEnabled: Boolean? = null
    ) {
        val cur = _config.value
        _config.value = cur.copy(
            acceptDelayMs = (acceptDelayMs ?: cur.acceptDelayMs).coerceIn(0L, 4000L),
            travelTimeAdjustMinutes = (travelTimeAdjustMinutes ?: cur.travelTimeAdjustMinutes).coerceIn(0, 25),
            stopAfterCatchEnabled = stopAfterCatchEnabled ?: cur.stopAfterCatchEnabled
        )
        persist(context)
    }

    fun onOfferCaught(context: Context) {
        val cur = _config.value
        if (cur.stopAfterCatchEnabled) {
            _config.value = cur.copy(pausedAfterCatch = true)
            persist(context)
        }
    }

    fun clearCatchPause(context: Context) {
        _config.value = _config.value.copy(pausedAfterCatch = false)
        persist(context)
    }

    fun computeHumanizedAcceptWaitMs(): Long {
        val base = _config.value.acceptDelayMs
        val jitter = Random.nextLong(-75L, 125L)
        return (base + jitter).coerceAtLeast(0L)
    }

    fun matchesPrioritySubFilter(payoutDollars: Double, distanceMiles: Double): PriorityOfferRule? {
        val safeMiles = distanceMiles.coerceAtLeast(0.1)
        val dpm = payoutDollars / safeMiles
        return _config.value.priorityRules
            .filter { it.enabled }
            .sortedBy { it.priorityRank }
            .firstOrNull { rule ->
                payoutDollars >= rule.minPayDollars &&
                    dpm >= rule.minDollarsPerMile &&
                    distanceMiles <= rule.maxMiles
            }
    }

    private fun applyPresetValues(
        presetName: String,
        delayMs: Long,
        travelAdj: Int,
        stopAfter: Boolean,
        paused: Boolean
    ): AutomationTuningConfig {
        return when (presetName) {
            "Rush Rápido" -> AutomationTuningConfig(
                activePresetName = presetName,
                acceptDelayMs = 200L,
                travelTimeAdjustMinutes = 2,
                stopAfterCatchEnabled = stopAfter,
                pausedAfterCatch = paused,
                priorityRules = listOf(
                    PriorityOfferRule("p1_rush", 1, "Prioridad 1 • Alta velocidad", 7.0, 2.00, 5.0, true),
                    PriorityOfferRule("p2_rush", 2, "Prioridad 2 • Corta distancia", 5.5, 1.75, 3.5, true)
                )
            )
            "Lluvia / Alta Demanda" -> AutomationTuningConfig(
                activePresetName = presetName,
                acceptDelayMs = 300L,
                travelTimeAdjustMinutes = 5,
                stopAfterCatchEnabled = stopAfter,
                pausedAfterCatch = paused,
                priorityRules = listOf(
                    PriorityOfferRule("p1_rain", 1, "Prioridad 1 • Pago alto clima", 10.5, 2.40, 9.0, true),
                    PriorityOfferRule("p2_rain", 2, "Prioridad 2 • Margen reforzado", 8.0, 2.00, 6.0, true)
                )
            )
            else -> AutomationTuningConfig(
                activePresetName = "Pico DFW Rentable",
                acceptDelayMs = delayMs,
                travelTimeAdjustMinutes = travelAdj,
                stopAfterCatchEnabled = stopAfter,
                pausedAfterCatch = paused
            )
        }
    }

    private fun persist(context: Context) {
        val cur = _config.value
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PRESET, cur.activePresetName)
            .putLong(KEY_DELAY_MS, cur.acceptDelayMs)
            .putInt(KEY_TRAVEL_ADJ, cur.travelTimeAdjustMinutes)
            .putBoolean(KEY_STOP_AFTER_CATCH, cur.stopAfterCatchEnabled)
            .putBoolean(KEY_PAUSED_AFTER_CATCH, cur.pausedAfterCatch)
            .apply()
    }
}
KTEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v048_build.log"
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

log_green "[4/4] Subiendo a GitHub (main), publicando Release ${TARGET_TAG} y verificando SHA-256..."
git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): add priority presets, accept delay tuning, travel time adjustment and stop-after-catch for DoorDash" || true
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
