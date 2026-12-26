setopt NO_BANG_HIST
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

trap 'printf "${G}Listo.${R}\n"' EXIT

GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"

CURRENT_CODE=$(grep -E 'versionCode' "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
CURRENT_CODE=${CURRENT_CODE:-40}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 41 ] && NEXT_CODE=41

log_green "[1/5] Configurando versionName=\"0.4.0\" y versionCode=${NEXT_CODE}..."
sed -i.bak -E "s/(versionCode[[:space:]]*=*[[:space:]]*)[0-9]+/\1${NEXT_CODE}/" "$GRADLE_FILE"
sed -i.bak -E "s/(versionName[[:space:]]*=*[[:space:]]*\")[^\"]+(\")/\10.4.0\2/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": ${NEXT_CODE},
  "versionName": "0.4.0",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.4.0/app-debug.apk",
  "releaseNotes": "DashPilotAuto v0.4.0 (Build ${NEXT_CODE}): Actualizacion verificada con sincronizacion exacta de versionCode, descarga OTA directa y limpieza automatica tras instalar."
}
JSONEOF

log_green "[2/5] Compilando APK de v0.4.0 (Build ${NEXT_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v040.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando v0.4.0..."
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
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 25 | awk -v g="$G" -v r="$R" '{print g $0 r}'
  exit 1
fi

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -s "$APK_PATH" ]; then
  log_green "ERROR: No se genero app-debug.apk."
  exit 1
fi

log_green "[3/5] Subiendo cambios y version.json a GitHub (main)..."
git add -A
git commit -m "Release v0.4.0 (Build ${NEXT_CODE}): publish v0.4.0 APK and sync version.json" || true
git push origin main

log_green "[4/5] Creando o actualizando Release v0.4.0 en GitHub..."
if gh release view "v0.4.0" >/dev/null 2>&1; then
  gh release upload "v0.4.0" "$APK_PATH" --clobber
  gh release edit "v0.4.0" \
    --title "DashPilotAuto v0.4.0 (Build ${NEXT_CODE})" \
    --notes "DashPilotAuto v0.4.0 (Build ${NEXT_CODE}): APK oficial v0.4.0."
else
  gh release create "v0.4.0" "$APK_PATH" \
    --title "DashPilotAuto v0.4.0 (Build ${NEXT_CODE})" \
    --notes "DashPilotAuto v0.4.0 (Build ${NEXT_CODE}): APK oficial v0.4.0."
fi

log_green "[5/5] Verificando version.json y APK en GitHub (HTTP 200 + SHA-256)..."
sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.4.0/app-debug.apk"
TMP_APK="/tmp/verify_v040_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o /tmp/verify_v040_version.json -w "%{http_code}" "${JSON_URL}?t=$(date +%s)")
APK_CODE=$(curl -s -L -o "$TMP_APK" -w "%{http_code}" "$APK_URL")

if command -v sha256sum >/dev/null 2>&1; then
  LOCAL_HASH=$(sha256sum "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(sha256sum "$TMP_APK" | awk '{print $1}')
else
  LOCAL_HASH=$(shasum -a 256 "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(shasum -a 256 "$TMP_APK" | awk '{print $1}')
fi

log_green "HTTP version.json -> ${JSON_CODE} | HTTP APK -> ${APK_CODE}"
log_green "Contenido remoto version.json: $(cat /tmp/verify_v040_version.json)"
log_green "SHA-256 local:  ${LOCAL_HASH}"
log_green "SHA-256 GitHub: ${REMOTE_HASH}"

if [ "$JSON_CODE" = "200" ] && [ "$APK_CODE" = "200" ] && [ "$LOCAL_HASH" = "$REMOTE_HASH" ]; then
  log_green "LISTO: v0.4.0 (Build ${NEXT_CODE}) publicada y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red o autenticacion de gh."
  exit 1
fi
