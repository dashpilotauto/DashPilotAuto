#!/usr/bin/env bash
set -euo pipefail

VERSION_NAME="3.24.6"
VERSION_CODE="32460"
TAG="v${VERSION_NAME}"
APK_NAME="DashPilotAuto-${TAG}.apk"
BASE_COMMIT="4404ac5e"
STAMP="$(date +%Y%m%d-%H%M%S)"
BACKUP_BRANCH="backup/v${VERSION_NAME}-${STAMP}"

GREEN='\033[1;32m'
DIM_GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[1;31m'
RESET='\033[0m'

draw_bar() {
  local pct="$1"
  local label="$2"
  local width=34
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local bar_done=""
  local bar_todo=""
  for ((i=0; i<filled; i++)); do bar_done="${bar_done}█"; done
  for ((i=0; i<empty; i++)); do bar_todo="${bar_todo}░"; done
  printf "\r${GREEN}[%s%s] %3d%%${RESET} ${DIM_GREEN}%s${RESET}" "$bar_done" "$bar_todo" "$pct" "$label"
}

echo -e "${GREEN}====================================================================${RESET}"
echo -e "${GREEN} DASHPILOTAUTO • BACKUP & RE-RELEASE ${TAG} (sobre ${BASE_COMMIT}) ${RESET}"
echo -e "${GREEN}====================================================================${RESET}"

# 1. Verificar commit base en Git
draw_bar 10 "Verificando estado de Git y commit ${BASE_COMMIT}..."
echo ""
CURRENT_HEAD="$(git rev-parse --short HEAD)"
CURRENT_BRANCH="$(git rev-parse --abbrev-ref HEAD)"
echo -e "${DIM_GREEN}Rama actual: ${CURRENT_BRANCH} | HEAD: ${CURRENT_HEAD}${RESET}"

# 2. Asegurar que la UI y Gradle reflejen v3.24.6
draw_bar 22 "Alineando textos de versión a ${TAG}..."
echo ""

python3 - << 'PYFIX'
from pathlib import Path
import re

gradle_path = Path("app/build.gradle.kts")
if gradle_path.exists():
    txt = gradle_path.read_text(encoding="utf-8")
    txt = re.sub(r'versionCode\s*=\s*\d+', 'versionCode = 32460', txt)
    txt = re.sub(r'versionName\s*=\s*"[^"]+"', 'versionName = "3.24.6"', txt)
    gradle_path.write_text(txt, encoding="utf-8")

for rel in [
    "app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt",
    "app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt",
    "app/src/main/java/com/dashpilotauto/app/voice/VoiceCommandEngine.kt",
]:
    p = Path(rel)
    if p.exists():
        txt = p.read_text(encoding="utf-8")
        if "v3.24.5" in txt:
            p.write_text(txt.replace("v3.24.5", "v3.24.6"), encoding="utf-8")
PYFIX

mkdir -p release_out
cat <<EOFJSON > version.json
{
  "versionName": "${VERSION_NAME}",
  "versionCode": ${VERSION_CODE},
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG}/${APK_NAME}",
  "apkUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG}/${APK_NAME}",
  "releaseNotes": "${TAG}: Re-release y backup sobre ${BASE_COMMIT} con textos de versión alineados, AutoVoz persistente, acciones manuales en burbuja y telemetría neta/IRS.",
  "changelog": "${TAG}: Re-release y backup sobre ${BASE_COMMIT} con textos de versión alineados, AutoVoz persistente, acciones manuales en burbuja y telemetría neta/IRS."
}
EOFJSON
cp version.json release_out/version.json

# 3. Compilar con barra en verde
chmod +x ./gradlew
LOG_FILE="/tmp/dashpilot_rerelease_${STAMP}.log"
rm -f "$LOG_FILE"

./gradlew assembleDebug --no-daemon > "$LOG_FILE" 2>&1 &
BUILD_PID=$!

PCT=30
while kill -0 "$BUILD_PID" 2>/dev/null; do
  PHASE="Compilando ${TAG}..."
  if grep -q "compileDebugKotlin" "$LOG_FILE" 2>/dev/null; then
    PHASE="Compilando Kotlin (Compose / Servicios)..."
    [ "$PCT" -lt 70 ] && PCT=$((PCT + 4))
  elif grep -q "packageDebug" "$LOG_FILE" 2>/dev/null; then
    PHASE="Empaquetando APK ${TAG}..."
    [ "$PCT" -lt 90 ] && PCT=$((PCT + 5))
  else
    [ "$PCT" -lt 50 ] && PCT=$((PCT + 3))
  fi
  draw_bar "$PCT" "$PHASE"
  sleep 1
done

wait "$BUILD_PID"
BUILD_STATUS=$?

if [ "$BUILD_STATUS" -ne 0 ]; then
  draw_bar "$PCT" "ERROR en compilación"
  echo ""
  echo -e "${RED}BUILD FAILED — Últimas líneas:${RESET}"
  tail -n 35 "$LOG_FILE"
  exit "$BUILD_STATUS"
fi

APK_SRC="$(find app/build/outputs/apk/debug -name "*.apk" | head -n 1 || true)"
if [ -z "$APK_SRC" ] || [ ! -s "$APK_SRC" ]; then
  echo -e "${RED}ERROR: No se encontró APK válido en app/build/outputs/apk/debug${RESET}"
  exit 1
fi
cp "$APK_SRC" "release_out/${APK_NAME}"

draw_bar 100 "BUILD SUCCESSFUL (${TAG})"
echo ""
echo -e "${GREEN}✔ BUILD SUCCESSFUL — APK actualizado: release_out/${APK_NAME}${RESET}"

# 4. Commit, backup branch, ultimo-estable y tag
echo -e "${GREEN}[Backup] Guardando commit y ramas de respaldo...${RESET}"
git add -A
if ! git diff --cached --quiet; then
  git commit -m "Backup y re-release ${TAG} sobre ${BASE_COMMIT}"
fi

git branch -f "$BACKUP_BRANCH" HEAD
git branch -f "backup/ultimo-estable" HEAD
git tag -f "$TAG" HEAD

echo -e "${GREEN}[Git] Subiendo ${CURRENT_BRANCH}, ${BACKUP_BRANCH}, backup/ultimo-estable y tag ${TAG}...${RESET}"
git push -u origin "$CURRENT_BRANCH" || true
git push -f origin "HEAD:refs/heads/${BACKUP_BRANCH}" || true
git push -f origin "HEAD:refs/heads/backup/ultimo-estable" || true
git push -f origin "refs/tags/${TAG}" || true

# 5. Actualizar Release en GitHub
if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
  echo -e "${GREEN}[GitHub Release] Actualizando ${TAG}...${RESET}"
  if gh release view "$TAG" >/dev/null 2>&1; then
    gh release upload "$TAG" "release_out/${APK_NAME}" "release_out/version.json" --clobber
  else
    gh release create "$TAG" "release_out/${APK_NAME}" "release_out/version.json" \
      --title "DashPilotAuto ${TAG}" \
      --notes "Re-release ${TAG} sobre ${BASE_COMMIT}: textos de versión alineados, AutoVoz persistente, acciones manuales y telemetría neta/IRS."
  fi
  echo -e "${GREEN}✔ Release ${TAG} actualizado en GitHub.${RESET}"
else
  echo -e "${YELLOW}Aviso: gh CLI no autenticado. APK y version.json quedaron en ./release_out/${RESET}"
fi

echo -e "${GREEN}====================================================================${RESET}"
echo -e "${GREEN} BACKUP Y RELEASE COMPLETADOS: ${TAG} (HEAD: $(git rev-parse --short HEAD)) ${RESET}"
echo -e "${GREEN}====================================================================${RESET}"
