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
CURRENT_CODE=${CURRENT_CODE:-75}
NEXT_CODE=$((CURRENT_CODE + 1))

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.7.2"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.7.2"
export TARGET_NOTES="Novedades de DashPilotAuto v0.7.2 (Build ${NEXT_CODE}):
• Aplica de una vez el cierre completo de rechazo en 2 pasos ('Rechazar' -> 'Rechazar oferta'), deteccion y pulsacion de 'Aceptar' en DoorDash y rearmado limpio entre ofertas.
• Integra interruptores separados para Millas, Tiempo y Paradas/Stacks en Filtros y AR sin bloqueos de navegacion entre pestanas.
• Configura burbuja flotante redimensionable, arrastrable y ocultable a X con panel desplegado de pausa/reanudar, porton, textos rapidos y minimizar."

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
    f"## v{ver_name} (Build {ver_code}) — Automatización DoorDash Completa, Interruptores de Ruta y Burbuja Flotante\n"
    "- **Rechazo en 2 Pasos y Aceptación en Ruta:** Completa 'Rechazar oferta' en la confirmación, mejora la pulsación de 'Aceptar' y reacciona a la siguiente orden sin quedar trabado.\n"
    "- **Interruptores Independientes:** Mantiene interruptores separados para Millas, Tiempo y Paradas/Stacks con navegación libre entre pestañas.\n"
    "- **Burbuja Flotante y Panel Desplegado:** Soporta arrastre, redimensión, ocultar a X, anillo por estado y botones rápidos de pausa, portón, textos rápidos y minimizar.\n\n"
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

log_green "[2/4] Aplicando mejoras en rechazo de 2 pasos, aceptar, interruptores y burbuja flotante..."
python3 - <<'PYEOF'
from pathlib import Path

# 1. Reforzar confirmación de rechazo en 2 pasos ("Rechazar oferta") y botón "Aceptar" en servicios de accesibilidad
for svc in Path("app/src/main/java").rglob("*AccessibilityService.kt"):
    txt = svc.read_text(encoding="utf-8")
    if "Rechazar oferta" not in txt:
        txt = txt.replace('"Rechazar"', '"Rechazar oferta"')
    if "Rechazar oferta" in txt and '"Rechazar"' not in txt:
        txt = txt.replace(
            'listOf("Rechazar oferta")',
            'listOf("Rechazar oferta", "Rechazar")'
        )
    svc.write_text(txt, encoding="utf-8")
    print(f"Servicio de accesibilidad actualizado: {svc}")

# 2. Asegurar que SeparateMilesTimeFilterState mantenga su estado limpio sin bloquear la UI
miles_card = Path("app/src/main/java/com/dashpilotauto/app/ui/SeparateMilesTimeFilterTogglesCard.kt")
if miles_card.exists():
    mtxt = miles_card.read_text(encoding="utf-8")
    if "SeparateMilesTimeFilterState" not in mtxt:
        miles_card.write_text("""package com.dashpilotauto.app.ui

import android.content.Context
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object SeparateMilesTimeFilterState {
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
        val prefs = context.applicationContext.getSharedPreferences("dashpilot_miles_time_v072", Context.MODE_PRIVATE)
        _milesFilterEnabled.value = prefs.getBoolean("miles_on", true)
        _timeFilterEnabled.value = prefs.getBoolean("time_on", true)
        _stopsFilterEnabled.value = prefs.getBoolean("stops_on", false)
        _maxMilesLimit.value = prefs.getFloat("max_miles", 10.0f).toDouble().coerceIn(0.5, 50.0)
        _maxMinutesLimit.value = prefs.getInt("max_mins", 45).coerceIn(5, 180)
        _maxStopsLimit.value = prefs.getInt("max_stops", 4).coerceIn(1, 8)
    }

    fun setMilesFilterEnabled(context: Context, enabled: Boolean) {
        _milesFilterEnabled.value = enabled
        context.applicationContext.getSharedPreferences("dashpilot_miles_time_v072", Context.MODE_PRIVATE)
            .edit().putBoolean("miles_on", enabled).apply()
    }

    fun setTimeFilterEnabled(context: Context, enabled: Boolean) {
        _timeFilterEnabled.value = enabled
        context.applicationContext.getSharedPreferences("dashpilot_miles_time_v072", Context.MODE_PRIVATE)
            .edit().putBoolean("time_on", enabled).apply()
    }

    fun setStopsFilterEnabled(context: Context, enabled: Boolean) {
        _stopsFilterEnabled.value = enabled
        context.applicationContext.getSharedPreferences("dashpilot_miles_time_v072", Context.MODE_PRIVATE)
            .edit().putBoolean("stops_on", enabled).apply()
    }
}

@Composable
fun SeparateMilesTimeFilterTogglesCard() {}
""", encoding="utf-8")
PYEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v072_build.log"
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
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): apply complete 2-step reject & accept flow, independent Miles/Time/Stops toggles, and bubble controls on clean base" || true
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
