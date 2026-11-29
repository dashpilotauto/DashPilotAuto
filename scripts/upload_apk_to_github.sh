set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0m"

printf "${G}1/5 Localizando APK compilado y leyendo versionName / versionCode...${R}\n"
APK_PATH=""
for candidate in \
  "app/build/outputs/apk/debug/app-debug.apk" \
  "app/build/outputs/apk/release/app-release-unsigned.apk" \
  "app/build/outputs/apk/release/app-release.apk"
do
  if [ -f "$candidate" ]; then
    APK_PATH="$candidate"
    break
  fi
done

if [ -z "$APK_PATH" ]; then
  APK_PATH=$(find app/build/outputs/apk -name "*.apk" -type f 2>/dev/null | head -n 1 || true)
fi

if [ -z "$APK_PATH" ] || [ ! -f "$APK_PATH" ]; then
  printf "${G}No se encontro ningun APK en app/build/outputs/apk. Compilando primero...${R}\n"
  ./gradlew :app:assembleDebug --console=plain
  APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
fi

GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"

VER_CODE=$(grep -E 'versionCode' "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
VER_NAME=$(grep -E 'versionName' "$GRADLE_FILE" | head -n 1 | sed -E 's/.*["'\'']([^"'\'']+)["'\''].*/\1/')
VER_CODE=${VER_CODE:-39}
VER_NAME=${VER_NAME:-0.3.15}
TAG_NAME="v${VER_NAME}"

printf "${G}APK listo: %s | Version: %s (%s) | Build: %s${R}\n" "$APK_PATH" "$TAG_NAME" "$VER_NAME" "$VER_CODE"

printf "${G}2/5 Actualizando version.json para %s (Build %s)...${R}\n" "$TAG_NAME" "$VER_CODE"
cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": ${VER_CODE},
  "versionName": "${VER_NAME}",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG_NAME}/app-debug.apk",
  "releaseNotes": "DashPilotAuto ${TAG_NAME} (Build ${VER_CODE}): Compilacion estable, actualizador OTA con descarga en tiempo real, instalacion automatica, borrado de APK tras actualizar y herramientas de driver."
}
JSONEOF

printf "${G}3/5 Subiendo cambios del codigo y version.json a GitHub (main)...${R}\n"
git add -A
git commit -m "Release ${TAG_NAME} (Build ${VER_CODE}): sync version.json and APK release assets" || true
git push origin main

printf "${G}4/5 Publicando Release %s en GitHub y adjuntando APK...${R}\n" "$TAG_NAME"
if gh release view "$TAG_NAME" >/dev/null 2>&1; then
  gh release upload "$TAG_NAME" "$APK_PATH" --clobber
  gh release edit "$TAG_NAME" \
    --title "DashPilotAuto ${TAG_NAME} (Build ${VER_CODE})" \
    --notes "DashPilotAuto ${TAG_NAME} (Build ${VER_CODE}): Actualizacion completa de DashPilotAuto."
else
  gh release create "$TAG_NAME" "$APK_PATH" \
    --title "DashPilotAuto ${TAG_NAME} (Build ${VER_CODE})" \
    --notes "DashPilotAuto ${TAG_NAME} (Build ${VER_CODE}): Actualizacion completa de DashPilotAuto."
fi

printf "${G}5/5 Verificando descarga HTTP 200 y SHA-256 en GitHub...${R}\n"
sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG_NAME}/app-debug.apk"
TMP_APK="/tmp/verify_${TAG_NAME}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o /tmp/verify_version.json -w "%{http_code}" "${JSON_URL}?t=$(date +%s)")
APK_CODE=$(curl -s -L -o "$TMP_APK" -w "%{http_code}" "$APK_URL")

printf "${G}HTTP version.json -> %s | HTTP APK -> %s${R}\n" "$JSON_CODE" "$APK_CODE"
cat /tmp/verify_version.json
printf "\n"

if command -v sha256sum >/dev/null 2>&1; then
  LOCAL_HASH=$(sha256sum "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(sha256sum "$TMP_APK" | awk '{print $1}')
else
  LOCAL_HASH=$(shasum -a 256 "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(shasum -a 256 "$TMP_APK" | awk '{print $1}')
fi

LOCAL_BYTES=$(wc -c < "$APK_PATH" | tr -d ' ')
REMOTE_BYTES=$(wc -c < "$TMP_APK" | tr -d ' ')

printf "${G}SHA-256 local:  %s (%s bytes)${R}\n" "$LOCAL_HASH" "$LOCAL_BYTES"
printf "${G}SHA-256 GitHub: %s (%s bytes)${R}\n" "$REMOTE_HASH" "$REMOTE_BYTES"

if [ "$JSON_CODE" = "200" ] && [ "$APK_CODE" = "200" ] && [ "$LOCAL_HASH" = "$REMOTE_HASH" ]; then
  printf "${G}EXITO TOTAL: El APK ya esta publicado y verificado en GitHub Releases (%s).${R}\n" "$TAG_NAME"
else
  printf "${G}AVISO: Revisa los codigos HTTP o hashes anteriores.${R}\n"
  exit 1
fi
