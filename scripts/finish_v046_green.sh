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

log_green "[1/4] Reparando líneas alrededor de 1365 en DashPilotScreen.kt y llamadas a VoiceExecutionEvent en VoiceCommandEngine.kt..."
python3 - <<'PYEOF'
from pathlib import Path
import re

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
lines = screen.read_text(encoding="utf-8").splitlines()

# Limpiar cualquier `if (false) { ` / ` }` roto alrededor de Button/OutlinedButton
cleaned = []
for line in lines:
    if line.strip() == "if (false) { Button(" or line.strip() == "if (false) { OutlinedButton(":
        cleaned.append(line.replace("if (false) { ", "", 1))
    elif line.strip().endswith(") }") and ("shape =" in "\n".join(cleaned[-4:]) or "colors =" in "\n".join(cleaned[-4:])):
        cleaned.append(line[:-2])
    else:
        cleaned.append(line)

stxt = "\n".join(cleaned)
stxt = stxt.replace("if (false) { Card(", "if (false) { androidx.compose.material3.Card(")
screen.write_text(stxt + "\n", encoding="utf-8")

ve = Path("app/src/main/java/com/dashpilotauto/app/voice/VoiceCommandEngine.kt")
vtxt = ve.read_text(encoding="utf-8")

# Convertir cualquier llamada posicional VoiceExecutionEvent(a, b, c, d...) a argumentos nombrados
def fix_event_call(match):
    inner = match.group(1).strip()
    if "spokenText =" in inner:
        return match.group(0)
    parts = [p.strip() for p in re.split(r',\s*(?=(?:[^"]*"[^"]*")*[^"]*$)', inner)]
    if len(parts) >= 4:
        return (
            f"VoiceExecutionEvent(\n"
            f"    spokenText = {parts[0]},\n"
            f"    action = {parts[1]},\n"
            f"    executed = {parts[2]},\n"
            f"    guardReason = {parts[3]}\n"
            f")"
        )
    return match.group(0)

vtxt = re.sub(r'VoiceExecutionEvent\((.*?)\)', fix_event_call, vtxt, flags=re.DOTALL)
ve.write_text(vtxt, encoding="utf-8")
print("Reparación aplicada en DashPilotScreen.kt y VoiceCommandEngine.kt")
PYEOF

log_green "[2/4] Compilando APK de v0.4.6 (Build 50) en verde..."
LOG_FILE="/tmp/dashpilot_v046_finish.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando v0.4.6..."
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

log_green "[3/4] Subiendo cambios a GitHub (main) y publicando Release v0.4.6..."
git add -A
git commit -m "Release v0.4.6 (Build 50): voice command engine, Filters vs Voice mode, clean Inicio and full ChangeLog" || true
git push origin main

RELEASE_NOTES="DashPilotAuto v0.4.6 (Build 50): Motor completo de Comandos de Voz (aceptar/rechazar ordenes, textos rapidos 1-3, control de burbuja y modo Filtros vs Voz), integracion en Simulador, limpieza definitiva de Inicio, permiso de Microfono y ChangeLog historico completo."
if gh release view "v0.4.6" >/dev/null 2>&1; then
  gh release upload "v0.4.6" "$APK_PATH" --clobber
  gh release edit "v0.4.6" \
    --title "DashPilotAuto v0.4.6 (Build 50)" \
    --notes "$RELEASE_NOTES"
else
  gh release create "v0.4.6" "$APK_PATH" \
    --title "DashPilotAuto v0.4.6 (Build 50)" \
    --notes "$RELEASE_NOTES"
fi

log_green "[4/4] Verificando descarga HTTP 200 y SHA-256 en GitHub..."
sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.4.6/app-debug.apk"
TMP_APK="/tmp/verify_v046_finish_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o "/tmp/verify_v046_finish_version.json" -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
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
  log_green "EXITO TOTAL: v0.4.6 (Build 50) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
