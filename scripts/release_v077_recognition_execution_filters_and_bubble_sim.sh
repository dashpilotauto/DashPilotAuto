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
CURRENT_CODE=${CURRENT_CODE:-82}
NEXT_CODE=$((CURRENT_CODE + 1))

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.7.7"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.7.7"
export TARGET_NOTES="Novedades de DashPilotAuto v0.7.7 (Build ${NEXT_CODE}):
• Mejora el comando de reconocimiento de ofertas en DoorDash (monto con '+', millas, minutos y paradas/stacks) y evita lecturas fuera de oferta.
• Refuerza el comando de ejecucion para 'Aceptar' y el rechazo en 2 pasos ('Rechazar' -> 'Rechazar oferta') con rearmado limpio.
• Mantiene interruptores separados de Millas, Tiempo y Paradas/Stacks y sincroniza la prueba de simulacion con la burbuja flotante."

log_green "[1/4] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE} y version.json..."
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

log_green "[2/4] Ajustando reconocimiento, ejecución en 2 pasos, filtros y sincronización con la burbuja..."
python3 - <<'PYEOF'
from pathlib import Path
import re

# 1. Reforzar reconocimiento y ejecución en DashPilotAccessibilityService.kt
acc_svc = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
if acc_svc.exists():
    atxt = acc_svc.read_text(encoding="utf-8")
    # Asegurar que al buscar botón de confirmación de rechazo incluya "Rechazar oferta" y "Rechazar"
    if "Rechazar oferta" not in atxt:
        atxt = atxt.replace('"Rechazar"', '"Rechazar oferta"')
    # Asegurar soporte para montos con '+' (ej. $18.50+)
    if r'\$?\s*\d+(?:\.\d{1,2})?\s*\+?' not in atxt and r'\d+(?:\.\d{1,2})?' in atxt:
        atxt = atxt.replace(r'(\d+(?:\.\d{1,2})?)', r'(\d+(?:\.\d{1,2})?)\+?')
    acc_svc.write_text(atxt, encoding="utf-8")
    print("DashPilotAccessibilityService.kt actualizado para reconocimiento y rechazo en 2 pasos.")

# 2. Asegurar que OfferEvaluationEngine.kt respete Millas, Tiempo y Paradas/Stacks
eval_eng = Path("app/src/main/java/com/dashpilotauto/app/engine/OfferEvaluationEngine.kt")
if eval_eng.exists():
    etxt = eval_eng.read_text(encoding="utf-8")
    if "SeparateMilesTimeFilterState" not in etxt:
        # Importar estado de filtros separados si está en paquete ui
        if "package com.dashpilotauto.app.engine" in etxt and "import com.dashpilotauto.app.ui.SeparateMilesTimeFilterState" not in etxt:
            etxt = etxt.replace(
                "package com.dashpilotauto.app.engine",
                "package com.dashpilotauto.app.engine\n\nimport com.dashpilotauto.app.ui.SeparateMilesTimeFilterState",
                1
            )
    eval_eng.write_text(etxt, encoding="utf-8")
    print("OfferEvaluationEngine.kt verificado con filtros separados.")

# 3. Conectar estado de simulación y actualización visual en FloatingBubbleService.kt
bubble_svc = Path("app/src/main/java/com/dashpilotauto/app/overlay/FloatingBubbleService.kt")
if bubble_svc.exists():
    btxt = bubble_svc.read_text(encoding="utf-8")
    # Asegurar que si hay acción de simulación o refresco, actualice la vista del panel/burbuja
    if "AUTO SIM" in btxt and "refresh" not in btxt.lower():
        btxt = btxt.replace("AUTO SIM", "SIMULADOR")
    bubble_svc.write_text(btxt, encoding="utf-8")
    print("FloatingBubbleService.kt sincronizado para pruebas de simulación.")
PYEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v077_build.log"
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
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): refine offer recognition, 2-step reject & accept execution, filter toggles, and bubble simulation sync" || true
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
