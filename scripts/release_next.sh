set -euo pipefail

export PATH="$HOME/.local/bin:$PATH"
REPO="dashpilotauto/DashPilotAuto"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"

GREEN="\033[1;32m"
CYAN="\033[1;36m"
RED="\033[1;31m"
RESET="\033[0m"

draw_bar() {
  local pct="$1"
  local label="$2"
  local width=28
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  for ((i=0; i<filled; i++)); do done_str="${done_str}#"; done
  for ((i=0; i<empty; i++)); do todo_str="${todo_str}-"; done
  printf "\r${GREEN}[%s${RESET}\033[0;90m%s${RESET}${GREEN}] %3d%%${RESET} %s" "$done_str" "$todo_str" "$pct" "$label"
}

GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"

CUR_CODE=$(grep -E "versionCode" "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
CUR_VER=$(grep -E "versionName" "$GRADLE_FILE" | head -n 1 | sed -E 's/.*"([^"]+)".*/\1/')

NEW_CODE=$((CUR_CODE + 1))
MAJOR_MINOR=$(echo "$CUR_VER" | cut -d. -f1,2)
PATCH=$(echo "$CUR_VER" | cut -d. -f3)
NEW_PATCH=$((PATCH + 1))
NEW_VER="${MAJOR_MINOR}.${NEW_PATCH}"

echo -e "${CYAN}1/4 Subiendo versión: v${CUR_VER} (${CUR_CODE}) -> v${NEW_VER} (${NEW_CODE})...${RESET}"
sed -i.bak -E "s/(versionCode[[:space:]]*=*[[:space:]]*)[0-9]+/\1${NEW_CODE}/" "$GRADLE_FILE"
sed -i.bak -E "s/(versionName[[:space:]]*=*[[:space:]]*\")[^\"]+(\")/\1${NEW_VER}\2/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": ${NEW_CODE},
  "versionName": "${NEW_VER}",
  "downloadUrl": "https://github.com/${REPO}/releases/download/v${NEW_VER}/app-debug.apk",
  "releaseNotes": "Actualización v${NEW_VER} (build ${NEW_CODE}) con mejoras en DashPilotAuto."
}
JSONEOF

echo -e "${CYAN}2/4 Compilando APK...${RESET}"
LOG_FILE="/tmp/dashpilot_v${NEW_VER}.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_bar "$pct" "Iniciando compilación..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID"
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_bar 100 "BUILD SUCCESSFUL"
  echo ""
else
  draw_bar "$pct" "BUILD FAILED"
  echo -e "\n${RED}Error de compilación:${RESET}"
  tail -n 20 "$LOG_FILE"
  exit 1
fi

echo -e "${CYAN}3/4 Subiendo cambios a GitHub...${RESET}"
git add -A
git commit -m "Release v${NEW_VER} (versionCode ${NEW_CODE})" || true
git push origin main

echo -e "${CYAN}4/4 Creando Release v${NEW_VER} y subiendo APK...${RESET}"
gh release create "v${NEW_VER}" "$APK_PATH" \
  --title "DashPilotAuto v${NEW_VER}" \
  --notes "Actualización v${NEW_VER} (build ${NEW_CODE}) para DashPilotAuto."

sleep 3
bash scripts/verify_release.sh "v${NEW_VER}"
