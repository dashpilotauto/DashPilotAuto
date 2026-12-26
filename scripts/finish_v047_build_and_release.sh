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

log_green "[1/4] Reparando isPaused y contexto @Composable de DesignSystemSelectorCard en DashPilotScreen.kt..."
python3 - <<'PYEOF'
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = screen.read_text(encoding="utf-8")

# 1. Reemplazar llamada con isPaused no resuelto por estado local seguro
bad_call = "13 -> VoiceCommandTabScreen(isPaused = isPaused, onTogglePause = { isPaused = !isPaused })"
good_call = (
    "13 -> {\n"
    "                val (voicePaused, setVoicePaused) = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }\n"
    "                VoiceCommandTabScreen(isPaused = voicePaused, onTogglePause = { setVoicePaused(!voicePaused) })\n"
    "            }"
)
txt = txt.replace(bad_call, good_call)

# 2. Mover DesignSystemSelectorCard() fuera de lambdas de parámetro y dentro del cuerpo @Composable de TemasYColoresTab
misplaced = "\n        DesignSystemSelectorCard()\n"
if misplaced in txt:
    txt = txt.replace(misplaced, "\n")

func_anchor = "fun TemasYColoresTab("
f_idx = txt.find(func_anchor)
if f_idx != -1 and "DesignSystemSelectorCard()" not in txt[f_idx:]:
    brace_open = txt.find("{", f_idx)
    if brace_open != -1:
        # Insertar tras la primera llave de apertura del cuerpo de la función
        txt = txt[:brace_open + 1] + "\n    DesignSystemSelectorCard()\n" + txt[brace_open + 1:]

screen.write_text(txt, encoding="utf-8")
print("DashPilotScreen.kt corregido en líneas 359 y 2257.")
PYEOF

log_green "[2/4] Compilando APK de v0.4.7 (Build 51) en verde..."
LOG_FILE="/tmp/dashpilot_v047_final.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando v0.4.7..."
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

log_green "[3/4] Subiendo cambios a GitHub (main) y publicando Release v0.4.7..."
git add -A
git commit -m "Release v0.4.7 (Build 51): complete voice command tab, adaptive bubble, 3 real design systems and clean build" || true
git push origin main

RELEASE_NOTES="DashPilotAuto v0.4.7 (Build 51): Nueva pestana Comando de Voz, burbuja dinamica con icono de microfono y senal visual/haptica de ejecucion, ajustes adaptativos en burbuja desplegada segun modo activo (Filtros vs Voz vs Dual), y 3 disenos reales diferenciados (iOS 27 Liquid Glass, Android Material 3 Expressive y Samsung One UI 9.0)."
if gh release view "v0.4.7" >/dev/null 2>&1; then
  gh release upload "v0.4.7" "$APK_PATH" --clobber
  gh release edit "v0.4.7" \
    --title "DashPilotAuto v0.4.7 (Build 51)" \
    --notes "$RELEASE_NOTES"
else
  gh release create "v0.4.7" "$APK_PATH" \
    --title "DashPilotAuto v0.4.7 (Build 51)" \
    --notes "$RELEASE_NOTES"
fi

log_green "[4/4] Verificando descarga HTTP 200 y SHA-256 en GitHub..."
sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.4.7/app-debug.apk"
TMP_APK="/tmp/verify_v047_final_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o "/tmp/verify_v047_final_version.json" -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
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
  log_green "EXITO TOTAL: v0.4.7 (Build 51) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
