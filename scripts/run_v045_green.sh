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
CURRENT_CODE=${CURRENT_CODE:-48}
NEXT_CODE=$((CURRENT_CODE + 1))

NEW_VER="0.4.5"
TAG_NAME="v${NEW_VER}"
RELEASE_NOTES="DashPilotAuto ${TAG_NAME} (Build ${NEXT_CODE}): Oculta Modo Lluvia/Noche y botones Accesibilidad/Notificaciones en Inicio, y reestructura Burbuja, Pausar y Expandir Burbuja con diseño y posiciones estilo iOS."

log_green "[1/5] Actualizando versionName=${NEW_VER}, versionCode=${NEXT_CODE}, version.json y CHANGELOG.md..."
python3 - <<PYEOF
from pathlib import Path
import re

gradle_path = Path("${GRADLE_FILE}")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", rf"\g<1>${NEXT_CODE}", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', rf"\g<1>${NEW_VER}\g<2>", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

changelog_md = Path("CHANGELOG.md")
entry = "## ${TAG_NAME} (Build ${NEXT_CODE})\n- Oculta la opción Modo Lluvia / Noche (+$2.50) en Inicio.\n- Elimina los botones Accesibilidad y Notificaciones de Inicio (centralizados en Permisos).\n- Reestructura Burbuja, Pausar y Expandir Burbuja con diseño, jerarquía y posiciones estilo iOS.\n\n"
if changelog_md.exists():
    existing = changelog_md.read_text(encoding="utf-8")
    if "## ${TAG_NAME} (Build ${NEXT_CODE})" not in existing:
        changelog_md.write_text(entry + existing, encoding="utf-8")
else:
    changelog_md.write_text("# ChangeLog DashPilotAuto\n\n" + entry, encoding="utf-8")
PYEOF

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": ${NEXT_CODE},
  "versionName": "${NEW_VER}",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG_NAME}/app-debug.apk",
  "releaseNotes": "${RELEASE_NOTES}"
}
JSONEOF

log_green "[2/5] Compilando APK de ${TAG_NAME} (Build ${NEXT_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v045_clean.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando ${TAG_NAME}..."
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

log_green "[3/5] Subiendo cambios, CHANGELOG.md y version.json a GitHub (main)..."
git add -A
git commit -m "Release ${TAG_NAME} (Build ${NEXT_CODE}): build v0.4.5 APK and sync version.json" || true
git push origin main

log_green "[4/5] Publicando Release ${TAG_NAME} con APK en GitHub..."
if gh release view "$TAG_NAME" >/dev/null 2>&1; then
  gh release upload "$TAG_NAME" "$APK_PATH" --clobber
  gh release edit "$TAG_NAME" \
    --title "DashPilotAuto ${TAG_NAME} (Build ${NEXT_CODE})" \
    --notes "${RELEASE_NOTES}"
else
  gh release create "$TAG_NAME" "$APK_PATH" \
    --title "DashPilotAuto ${TAG_NAME} (Build ${NEXT_CODE})" \
    --notes "${RELEASE_NOTES}"
fi

log_green "[5/5] Verificando HTTP 200 y SHA-256 en GitHub..."
sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG_NAME}/app-debug.apk"
TMP_APK="/tmp/verify_${TAG_NAME}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o /tmp/verify_${TAG_NAME}_version.json -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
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
  log_green "EXITO TOTAL: ${TAG_NAME} (Build ${NEXT_CODE}) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
