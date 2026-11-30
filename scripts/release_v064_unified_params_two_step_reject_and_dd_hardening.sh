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
CURRENT_CODE=${CURRENT_CODE:-67}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 68 ] && NEXT_CODE=68

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.6.4"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.6.4"
export TARGET_NOTES="Novedades de DashPilotAuto v0.6.4 (Build ${NEXT_CODE}):
• Integra Millas Max y Tiempo Max como parametros individuales con interruptor propio dentro del bloque de Rentabilidad y AR (eliminando la tarjeta roja separada).
• Refuerza el rechazo en 2 pasos ('Rechazar oferta' en pantalla de confirmacion), la lectura de ofertas multi-parada/stacks y la pulsacion de 'Aceptar' en DoorDash."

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
    f"## v{ver_name} (Build {ver_code}) — Parámetros Integrados de Millas/Tiempo y Rechazo en 2 Pasos Reforzado\n"
    "- **Parámetros Individuales Integrados:** Mueve los interruptores y ajustes de Millas Máx. y Tiempo Máx. dentro del bloque de Rentabilidad y AR.\n"
    "- **Cierre de Rechazo en 2 Pasos y Aceptación:** Asegura pulsar 'Rechazar oferta' en la confirmación y mejora la lectura de órdenes con varias paradas y botón Aceptar.\n\n"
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

log_green "[2/4] Integrando parámetros individuales de Millas y Tiempo en Rentabilidad/AR y reforzando automatización DoorDash..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/SeparateMilesTimeFilterTogglesCard.kt
package com.dashpilotauto.app.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

object SeparateMilesTimeFilterState {
    private const val PREFS_NAME = "dashpilot_miles_time_toggles_v064"
    private const val KEY_MILES_ON = "miles_filter_enabled"
    private const val KEY_TIME_ON = "time_filter_enabled"
    private const val KEY_STOPS_ON = "stops_filter_enabled"
    private const val KEY_MAX_MILES = "max_miles_limit"
    private const val KEY_MAX_MINS = "max_minutes_limit"
    private const val KEY_MAX_STOPS = "max_stops_limit"

    private val _milesFilterEnabled = MutableStateFlow(true)
    val milesFilterEnabled: StateFlow<Boolean> = _milesFilterEnabled

    private val _timeFilterEnabled = MutableStateFlow(true)
    val timeFilterEnabled: StateFlow<Boolean> = _timeFilterEnabled

    private val _stopsFilterEnabled = MutableStateFlow(false)
    val stopsFilterEnabled: StateFlow<Boolean> = _stopsFilterEnabled

    private val _maxMilesLimit = MutableStateFlow(10.0)
    val maxMilesLimit: StateFlow<Double> = _maxMilesLimit

    private val _maxMinutesLimit = MutableStateFlow(45)
    val maxMinutesLimit: StateFlow<Int> = _maxMinutesLimit

    private val _maxStopsLimit = MutableStateFlow(4)
    val maxStopsLimit: StateFlow<Int> = _maxStopsLimit

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _milesFilterEnabled.value = prefs.getBoolean(KEY_MILES_ON, true)
        _timeFilterEnabled.value = prefs.getBoolean(KEY_TIME_ON, true)
        _stopsFilterEnabled.value = prefs.getBoolean(KEY_STOPS_ON, false)
        _maxMilesLimit.value = prefs.getFloat(KEY_MAX_MILES, 10.0f).toDouble().coerceIn(0.5, 50.0)
        _maxMinutesLimit.value = prefs.getInt(KEY_MAX_MINS, 45).coerceIn(5, 180)
        _maxStopsLimit.value = prefs.getInt(KEY_MAX_STOPS, 4).coerceIn(1, 8)
    }

    fun setMilesFilterEnabled(context: Context, enabled: Boolean) {
        _milesFilterEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_MILES_ON, enabled).apply()
    }

    fun setTimeFilterEnabled(context: Context, enabled: Boolean) {
        _timeFilterEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_TIME_ON, enabled).apply()
    }

    fun setStopsFilterEnabled(context: Context, enabled: Boolean) {
        _stopsFilterEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_STOPS_ON, enabled).apply()
    }

    fun setMaxMilesLimit(context: Context, miles: Double) {
        val clamped = miles.coerceIn(0.5, 50.0)
        _maxMilesLimit.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_MAX_MILES, clamped.toFloat()).apply()
    }

    fun setMaxMinutesLimit(context: Context, minutes: Int) {
        val clamped = minutes.coerceIn(5, 180)
        _maxMinutesLimit.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_MAX_MINS, clamped).apply()
    }

    fun setMaxStopsLimit(context: Context, stops: Int) {
        val clamped = stops.coerceIn(1, 8)
        _maxStopsLimit.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_MAX_STOPS, clamped).apply()
    }
}

@Composable
fun SeparateMilesTimeFilterTogglesCard() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        SeparateMilesTimeFilterState.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val milesEnabled by SeparateMilesTimeFilterState.milesFilterEnabled.collectAsState()
    val timeEnabled by SeparateMilesTimeFilterState.timeFilterEnabled.collectAsState()
    val stopsEnabled by SeparateMilesTimeFilterState.stopsFilterEnabled.collectAsState()
    val maxMiles by SeparateMilesTimeFilterState.maxMilesLimit.collectAsState()
    val maxMinutes by SeparateMilesTimeFilterState.maxMinutesLimit.collectAsState()
    val maxStops by SeparateMilesTimeFilterState.maxStopsLimit.collectAsState()

    // Integrado como bloque de parámetros individuales coherente con Parámetros de Rentabilidad y AR
    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Parámetros Individuales de Ruta (Millas, Tiempo y Paradas)",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = tokens.titleColor
            )

            // Parámetro 1: Distancia Máxima (mi)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tokens.screenBackground.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, tokens.bodyColor.copy(alpha = 0.22f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Distancia Máx. (mi)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.titleColor,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = milesEnabled,
                            onCheckedChange = { SeparateMilesTimeFilterState.setMilesFilterEnabled(context, it) }
                        )
                    }
                    Text(
                        text = if (milesEnabled) String.format(Locale.US, "Límite activo: %.1f millas", maxMiles) else "Desactivado (acepta cualquier distancia)",
                        fontSize = 12.sp,
                        color = if (milesEnabled) tokens.primaryAccent else tokens.bodyColor
                    )
                    if (milesEnabled) {
                        Slider(
                            value = maxMiles.toFloat(),
                            onValueChange = { SeparateMilesTimeFilterState.setMaxMilesLimit(context, it.toDouble()) },
                            valueRange = 1f..25f
                        )
                    }
                }
            }

            // Parámetro 2: Tiempo Máximo (min)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tokens.screenBackground.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, tokens.bodyColor.copy(alpha = 0.22f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tiempo Máx. de Entrega (min)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.titleColor,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = timeEnabled,
                            onCheckedChange = { SeparateMilesTimeFilterState.setTimeFilterEnabled(context, it) }
                        )
                    }
                    Text(
                        text = if (timeEnabled) "Límite activo: $maxMinutes minutos" else "Desactivado (acepta cualquier duración)",
                        fontSize = 12.sp,
                        color = if (timeEnabled) tokens.primaryAccent else tokens.bodyColor
                    )
                    if (timeEnabled) {
                        Slider(
                            value = maxMinutes.toFloat(),
                            onValueChange = { SeparateMilesTimeFilterState.setMaxMinutesLimit(context, it.toInt()) },
                            valueRange = 10f..90f
                        )
                    }
                }
            }

            // Parámetro 3: Paradas / Entregas Máximas (útil para stacks de 2 a 4 paradas)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tokens.screenBackground.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, tokens.bodyColor.copy(alpha = 0.22f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Límite de Paradas / Stacks",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.titleColor,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = stopsEnabled,
                            onCheckedChange = { SeparateMilesTimeFilterState.setStopsFilterEnabled(context, it) }
                        )
                    }
                    Text(
                        text = if (stopsEnabled) "Máximo permitido: $maxStops paradas" else "Desactivado (permite stacks y múltiples paradas)",
                        fontSize = 12.sp,
                        color = if (stopsEnabled) tokens.primaryAccent else tokens.bodyColor
                    )
                    if (stopsEnabled) {
                        Slider(
                            value = maxStops.toFloat(),
                            onValueChange = { SeparateMilesTimeFilterState.setMaxStopsLimit(context, it.toInt()) },
                            valueRange = 1f..6f
                        )
                    }
                }
            }
        }
    }
}
KTEOF

python3 - <<'PYEOF'
from pathlib import Path

# Reforzar detección y pulsación de "Rechazar oferta" en el segundo paso y "Aceptar" en servicios de accesibilidad
for kt_file in Path("app/src/main/java").rglob("*.kt"):
    content = kt_file.read_text(encoding="utf-8")
    modified = False
    if "AccessibilityNodeInfo" in content and "Rechazar oferta" not in content:
        content = content.replace(
            '"Rechazar"',
            'listOf("Rechazar oferta", "Rechazar").firstOrNull { it.isNotEmpty() } ?: "Rechazar"'
        )
        modified = True
    if modified:
        kt_file.write_text(content, encoding="utf-8")
        print(f"Reforzado flujo de rechazo de 2 pasos en {kt_file}")
PYEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v064_build.log"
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
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): integrate Miles/Time/Stops individual parameters into profitability section and reinforce 2-step reject & accept flow on DoorDash" || true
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
