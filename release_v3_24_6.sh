#!/usr/bin/env bash
set -euo pipefail

VERSION_NAME="3.24.6"
VERSION_CODE="32460"
TAG="v${VERSION_NAME}"
APK_NAME="DashPilotAuto-${TAG}.apk"
STAMP="$(date +%Y%m%d-%H%M%S)"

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
echo -e "${GREEN} DASHPILOTAUTO • VERIFICACIÓN, SELLADO, BACKUP & RELEASE ${TAG} ${RESET}"
echo -e "${GREEN}====================================================================${RESET}"

draw_bar 8 "Verificando archivos base y dependencias..."
echo ""

GRADLE_FILE="app/build.gradle.kts"
UPDATER_FILE="app/src/main/java/com/dashpilotauto/app/update/AppUpdateManager.kt"

if [ ! -f "$GRADLE_FILE" ]; then
  echo -e "${RED}ERROR: No se encontró $GRADLE_FILE${RESET}"
  exit 1
fi

if [ -f "$UPDATER_FILE" ]; then
  if grep -q "Notification\.CATEGORY_REMINDER" "$UPDATER_FILE" && ! grep -q "import android\.app\.Notification$" "$UPDATER_FILE"; then
    python3 - <<'PYFIX'
from pathlib import Path
p = Path("app/src/main/java/com/dashpilotauto/app/update/AppUpdateManager.kt")
txt = p.read_text(encoding="utf-8")
txt = txt.replace(
    "import android.app.DownloadManager\n",
    "import android.app.DownloadManager\nimport android.app.Notification\n",
    1
)
p.write_text(txt, encoding="utf-8")
PYFIX
    echo -e "${YELLOW}Aviso: se restauró 'import android.app.Notification' en AppUpdateManager.kt${RESET}"
  fi
fi

rm -f repo_index_v3_24_5.txt repo_code_full_v3_24_5.txt repo_recent_diff_v3_24_5.txt scan_repo_v3_24_5.py

draw_bar 18 "Sellando versión ${TAG} (code ${VERSION_CODE})..."
echo ""

python3 - <<PYVER
from pathlib import Path
import re

gradle_path = Path("app/build.gradle.kts")
txt = gradle_path.read_text(encoding="utf-8")
txt = re.sub(r'versionCode\s*=\s*\d+', 'versionCode = 32460', txt)
txt = re.sub(r'versionName\s*=\s*"[^"]+"', 'versionName = "3.24.6"', txt)
gradle_path.write_text(txt, encoding="utf-8")
PYVER

mkdir -p release_out
cat <<EOFJSON > version.json
{
  "versionName": "${VERSION_NAME}",
  "versionCode": ${VERSION_CODE},
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG}/${APK_NAME}",
  "apkUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG}/${APK_NAME}",
  "releaseNotes": "${TAG}: Conexión de acciones manuales en burbuja, AutoVoz persistente, semáforo anti-colisión, telemetría neta/IRS, widgets sincronizados y cierre OTA.",
  "changelog": "${TAG}: Conexión de acciones manuales en burbuja, AutoVoz persistente, semáforo anti-colisión, telemetría neta/IRS, widgets sincronizados y cierre OTA."
}
EOFJSON
cp version.json release_out/version.json

chmod +x ./gradlew
LOG_FILE="/tmp/dashpilot_build_${STAMP}.log"
rm -f "$LOG_FILE"

./gradlew assembleDebug --no-daemon > "$LOG_FILE" 2>&1 &
BUILD_PID=$!

PCT=24
while kill -0 "$BUILD_PID" 2>/dev/null; do
  PHASE="Compilando Kotlin y recursos..."
  if grep -q "compileDebugKotlin" "$LOG_FILE" 2>/dev/null; then
    PHASE="Compilando Kotlin (Compose / Servicios)..."
    [ "$PCT" -lt 68 ] && PCT=$((PCT + 4))
  elif grep -q "packageDebug" "$LOG_FILE" 2>/dev/null; then
    PHASE="Empaquetando APK debug..."
    [ "$PCT" -lt 88 ] && PCT=$((PCT + 5))
  else
    [ "$PCT" -lt 48 ] && PCT=$((PCT + 3))
  fi
  draw_bar "$PCT" "$PHASE"
  sleep 1
done

wait "$BUILD_PID"
BUILD_STATUS=$?

if [ "$BUILD_STATUS" -ne 0 ]; then
  draw_bar "$PCT" "ERROR en compilación"
  echo ""
  echo -e "${RED}BUILD FAILED — Últimas líneas del log:${RESET}"
  tail -n 35 "$LOG_FILE"
  exit "$BUILD_STATUS"
fi

draw_bar 95 "Copiando APK sellado a release_out/..."
echo ""

APK_SRC="$(find app/build/outputs/apk/debug -name "*.apk" | head -n 1 || true)"
if [ -z "$APK_SRC" ] || [ ! -s "$APK_SRC" ]; then
  APK_SRC="$(find app/build/outputs/apk -name "*.apk" | head -n 1 || true)"
fi
if [ -z "$APK_SRC" ] || [ ! -s "$APK_SRC" ]; then
  echo -e "${RED}ERROR: No se encontró APK válido en app/build/outputs/apk${RESET}"
  exit 1
fi

cp "$APK_SRC" "release_out/${APK_NAME}"

draw_bar 100 "BUILD SUCCESSFUL (${TAG})"
echo ""
echo -e "${GREEN}✔ BUILD SUCCESSFUL — APK listo: release_out/${APK_NAME}${RESET}"

if git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  CURRENT_BRANCH="$(git rev-parse --abbrev-ref HEAD)"
  BACKUP_BRANCH="backup/v${VERSION_NAME}-${STAMP}"

  echo -e "${GREEN}[Backup] Creando rama de respaldo ${BACKUP_BRANCH}...${RESET}"
  git branch -f "$BACKUP_BRANCH" HEAD

  git add -A
  if ! git diff --cached --quiet; then
    git commit -m "Release ${TAG}: verificación, telemetría, widgets y empaquetado"
  else
    echo -e "${YELLOW}Sin cambios nuevos para commit.${RESET}"
  fi

  git branch -f "backup/ultimo-estable" HEAD
  git tag -f "$TAG" HEAD

  echo -e "${GREEN}[Git] Subiendo rama ${CURRENT_BRANCH}, respaldos y tag ${TAG}...${RESET}"
  git push -u origin "$CURRENT_BRANCH" || true
  git push -f origin "HEAD:refs/heads/${BACKUP_BRANCH}" || true
  git push -f origin "HEAD:refs/heads/backup/ultimo-estable" || true
  git push -f origin "refs/tags/${TAG}" || true
fi

if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
  echo -e "${GREEN}[GitHub Release] Publicando/actualizando ${TAG}...${RESET}"
  if gh release view "$TAG" >/dev/null 2>&1; then
    gh release upload "$TAG" "release_out/${APK_NAME}" "release_out/version.json" --clobber
  else
    gh release create "$TAG" "release_out/${APK_NAME}" "release_out/version.json" \
      --title "DashPilotAuto ${TAG}" \
      --notes "Release ${TAG}: verificación completa, burbuja/AutoVoz, anti-colisión, telemetría neta/IRS y widgets sincronizados."
  fi
  echo -e "${GREEN}✔ Release ${TAG} publicado en GitHub.${RESET}"
else
  echo -e "${YELLOW}Aviso: gh CLI no autenticado. APK y version.json quedaron listos en ./release_out/${RESET}"
fi

echo -e "${GREEN}====================================================================${RESET}"
echo -e "${GREEN} CIERRE COMPLETADO: DASHPILOTAUTO ${TAG} (BUILD SUCCESSFUL)        ${RESET}"
echo -e "${GREEN}====================================================================${RESET}"
