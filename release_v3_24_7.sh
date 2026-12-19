#!/usr/bin/env bash
set -euo pipefail

VERSION_NAME="3.24.7"
VERSION_CODE="32470"
TAG="v${VERSION_NAME}"
APK_NAME="DashPilotAuto-${TAG}.apk"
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
  for ((i=0; i<filled; i++)); do bar_done="${bar_done}#"; done
  for ((i=0; i<empty; i++)); do bar_todo="${bar_todo}-"; done
  printf "${GREEN}[%s%s] %3d%%${RESET} ${DIM_GREEN}%s${RESET}" "$bar_done" "$bar_todo" "$pct" "$label"
}

echo -e "${GREEN}====================================================================${RESET}"
echo -e "${GREEN} DASHPILOTAUTO • SELLADO, BACKUP, RELEASE & PUSH ${TAG}${RESET}"
echo -e "${GREEN}====================================================================${RESET}"

draw_bar 10 "Auditando archivos críticos antes de compilar..."
echo ""

python3 - << 'PYAUDIT'
from pathlib import Path
import sys

checks = {
    "app/build.gradle.kts": "versionCode",
    "app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt": "object AppPrefs",
    "app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt": "class DashPilotAccessibilityService",
    "app/src/main/java/com/dashpilotauto/app/engine/DoorDashParser.kt": "object DoorDashParser",
    "app/src/main/java/com/dashpilotauto/app/engine/AutoAcceptRejectOptimizer.kt": "object AutoAcceptRejectOptimizer",
}

errors = []
for rel, marker in checks.items():
    p = Path(rel)
    if not p.exists():
        errors.append(f"Falta {rel}")
        continue
    txt = p.read_text(encoding="utf-8", errors="replace")
    if marker not in txt:
        errors.append(f"No se encontró '{marker}' en {rel}")
    if "```" in txt or "[cite:" in txt:
        errors.append(f"Restos Markdown/citas detectados en {rel}")
    if rel.endswith("DashPilotAccessibilityService.kt") and "object AppPrefs" in txt:
        errors.append(f"Cruce AppPrefs dentro de {rel}")
    if rel.endswith("DoorDashParser.kt") and "object AutoAcceptRejectOptimizer" in txt:
        errors.append(f"Cruce AutoAcceptRejectOptimizer dentro de {rel}")

if errors:
    for e in errors:
        print("ERROR:", e)
    sys.exit(1)
print("Auditoría previa OK.")
PYAUDIT

draw_bar 22 "Sellando ${TAG} (code ${VERSION_CODE}) en Gradle y version.json..."
echo ""

python3 - << 'PYVER'
from pathlib import Path
import re

gradle_path = Path("app/build.gradle.kts")
txt = gradle_path.read_text(encoding="utf-8")
txt = re.sub(r'versionCode\s*=\s*\d+', 'versionCode = 32470', txt)
txt = re.sub(r'versionName\s*=\s*"[^"]+"', 'versionName = "3.24.7"', txt)
gradle_path.write_text(txt, encoding="utf-8")

for rel in [
    "app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt",
    "app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt",
    "app/src/main/java/com/dashpilotauto/app/voice/VoiceCommandEngine.kt",
]:
    p = Path(rel)
    if p.exists():
        src = p.read_text(encoding="utf-8")
        if "v3.24.6" in src:
            p.write_text(src.replace("v3.24.6", "v3.24.7"), encoding="utf-8")
PYVER

mkdir -p release_out
cat <<EOFJSON> version.json
{
  "versionName": "${VERSION_NAME}",
  "versionCode": ${VERSION_CODE},
  "downloadUrl": "[https://github.com/dashpilotauto/DashPilotAuto/releases/download/$](https://github.com/dashpilotauto/DashPilotAuto/releases/download/$){TAG}/${APK_NAME}",
  "apkUrl": "[https://github.com/dashpilotauto/DashPilotAuto/releases/download/$](https://github.com/dashpilotauto/DashPilotAuto/releases/download/$){TAG}/${APK_NAME}",
  "releaseNotes": "${TAG}: Arbitraje de toque manual, exclusión geométrica de burbuja, temporizador de autoaceptar con cancelación, parser espacial y máquina de etapas de mensajes por orden.",
  "changelog": "${TAG}: Arbitraje de toque manual, exclusión geométrica de burbuja, temporizador de autoaceptar con cancelación, parser espacial y máquina de etapas de mensajes por orden."
}
EOFJSON
cp version.json release_out/version.json

chmod +x ./gradlew
LOG_FILE="/tmp/dashpilot_build_${STAMP}.log"
rm -f "$LOG_FILE"

./gradlew assembleDebug --no-daemon > "$LOG_FILE" 2>&1 &
BUILD_PID=$!

PCT=30
while kill -0 "$BUILD_PID" 2>/dev/null; do
  PHASE="Compilando Kotlin y recursos..."
  if grep -q "compileDebugKotlin" "$LOG_FILE" 2>/dev/null; then
    PHASE="Compilando Kotlin (Compose / Servicios)..."
    [ "$PCT" -lt 72 ] && PCT=$((PCT + 4))
  elif grep -q "packageDebug" "$LOG_FILE" 2>/dev/null; then
    PHASE="Empaquetando APK ${TAG}..."
    [ "$PCT" -lt 90 ] && PCT=$((PCT + 5))
  else
    [ "$PCT" -lt 52 ] && PCT=$((PCT + 3))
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
  tail -n 45 "$LOG_FILE"
  exit "$BUILD_STATUS"
fi

APK_SRC="$(find app/build/outputs/apk/debug -name "*.apk" | head -n 1 || true)"
if [ -z "$APK_SRC" ] || [ ! -s "$APK_SRC" ]; then
  echo -e "${RED}ERROR: No se encontró APK válido en app/build/outputs/apk/debug${RESET}"
  exit 1
fi
cp "$APK_SRC" "release_out/${APK_NAME}"

draw_bar 95 "BUILD SUCCESSFUL — Guardando Git, backup y tag ${TAG}..."
echo ""

if git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  CURRENT_BRANCH="$(git rev-parse --abbrev-ref HEAD)"
  git add -A
  if ! git diff --cached --quiet; then
    git commit -m "Release ${TAG}: sellado, backup, compilación y publicación"
  else
    echo -e "${YELLOW}Sin cambios nuevos para commit.${RESET}"
  fi

  git branch -f "$BACKUP_BRANCH" HEAD
  git branch -f "backup/ultimo-estable" HEAD
  git tag -f "$TAG" HEAD

  echo -e "${GREEN}[Git] Subiendo ${CURRENT_BRANCH}, ${BACKUP_BRANCH}, backup/ultimo-estable y tag ${TAG}...${RESET}"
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
      --notes "Release ${TAG}: arbitraje de toque, exclusión de burbuja, temporizador de autoaceptar, parser espacial y etapas de mensajes."
  fi
  echo -e "${GREEN}✔ Release ${TAG} publicado en GitHub.${RESET}"
else
  echo -e "${YELLOW}Aviso: gh CLI no autenticado. APK y version.json quedaron en ./release_out/${RESET}"
fi

draw_bar 100 "COMPLETADO (${TAG})"
echo ""
echo -e "${GREEN}✔ APK listo: release_out/${APK_NAME}${RESET}"
