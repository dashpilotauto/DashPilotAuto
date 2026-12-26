#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0m"

log_green() {
  printf "${G}%s${R}\n" "$1"
}

trap 'printf "${G}Proceso de subida terminado.${R}\n"' EXIT

APK_PATH=""
for candidate in \
  "app/build/outputs/apk/debug/app-debug.apk" \
  "app/build/outputs/apk/release/app-release-unsigned.apk" \
  "app/build/outputs/apk/release/app-release.apk"
do
  if [ -s "$candidate" ]; then
    APK_PATH="$candidate"
    break
  fi
done

if [ -z "$APK_PATH" ]; then
  APK_PATH=$(find app/build/outputs/apk -name "*.apk" -type f -size +1c 2>/dev/null | head -n 1 || true)
fi

if [ -z "$APK_PATH" ] || [ ! -s "$APK_PATH" ]; then
  log_green "ERROR: No se encontro ningun APK compilado en app/build/outputs/apk."
  exit 1
fi

GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"

VER_CODE=$(grep -E 'versionCode' "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
VER_NAME=$(grep -E 'versionName' "$GRADLE_FILE" | head -n 1 | sed -E 's/.*["'\'']([^"'\'']+)["'\''].*/\1/')
VER_CODE=${VER_CODE:-44}
VER_NAME=${VER_NAME:-0.4.2}
TAG_NAME="v${VER_NAME}"

log_green "[1/4] Sincronizando version.json para ${TAG_NAME} (Build ${VER_CODE}) usando APK: ${APK_PATH}..."
cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": ${VER_CODE},
  "versionName": "${VER_NAME}",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG_NAME}/app-debug.apk",
  "releaseNotes": "DashPilotAuto ${TAG_NAME} (Build ${VER_CODE}): Control central desde Inicio, pestana Permisos y comandos del sistema, flujo OTA y mejoras de estabilidad."
}
JSONEOF

log_green "[2/4] Haciendo commit y push a main..."
git add -A
git commit -m "Release ${TAG_NAME} (Build ${VER_CODE}): upload APK and update version.json" || true
git push origin main

log_green "[3/4] Subiendo APK al Release ${TAG_NAME} en GitHub..."
if gh release view "$TAG_NAME" >/dev/null 2>&1; then
  gh release upload "$TAG_NAME" "$APK_PATH" --clobber
  gh release edit "$TAG_NAME" \
    --title "DashPilotAuto ${TAG_NAME} (Build ${VER_CODE})" \
    --notes "DashPilotAuto ${TAG_NAME} (Build ${VER_CODE}): APK oficial subido y verificado."
else
  gh release create "$TAG_NAME" "$APK_PATH" \
    --title "DashPilotAuto ${TAG_NAME} (Build ${VER_CODE})" \
    --notes "DashPilotAuto ${TAG_NAME} (Build ${VER_CODE}): APK oficial subido y verificado."
fi

log_green "[4/4] Verificando HTTP 200 y SHA-256 en GitHub..."
sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG_NAME}/app-debug.apk"
TMP_APK="/tmp/verify_push_${TAG_NAME}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o /tmp/verify_push_${TAG_NAME}_version.json -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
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
  log_green "EXITO: APK subido y verificado en GitHub (${TAG_NAME})."
else
  log_green "AVISO: Revisa la salida de gh o curl anterior."
  exit 1
fi
