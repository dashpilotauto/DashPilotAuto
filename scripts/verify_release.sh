#!/usr/bin/env bash
set -euo pipefail

TAG="${1:-v0.3.4}"
REMOTE_URL=$(git remote get-url origin)
REPO_SLUG=$(echo "$REMOTE_URL" | sed -E 's#^(https?://github\.com/|git@github\.com:)##; s/\.git$//')
BRANCH=$(git rev-parse --abbrev-ref HEAD 2>/dev/null || echo "main")

VERSION_JSON_URL="https://raw.githubusercontent.com/${REPO_SLUG}/${BRANCH}/version.json"
APK_URL="https://github.com/${REPO_SLUG}/releases/download/${TAG}/app-debug.apk"
TMP_APK="/tmp/verify_${TAG}_app-debug.apk"
LOCAL_APK="app/build/outputs/apk/debug/app-debug.apk"

rm -f "$TMP_APK" /tmp/check_version.json

echo "1) Comprobando version.json: $VERSION_JSON_URL"
JSON_CODE=$(curl -sL -o /tmp/check_version.json -w "%{http_code}" "$VERSION_JSON_URL")
echo "HTTP status version.json -> $JSON_CODE"
if [ "$JSON_CODE" -eq 200 ]; then
  cat /tmp/check_version.json
  echo ""
fi

echo ""
echo "2) Descargando y comprobando APK ${TAG}: $APK_URL"
APK_CODE=$(curl -sL -o "$TMP_APK" -w "%{http_code}" "$APK_URL")
echo "HTTP status APK -> $APK_CODE"

if [ "$JSON_CODE" -eq 200 ] && [ "$APK_CODE" -eq 200 ] && [ -s "$TMP_APK" ]; then
  BYTES=$(wc -c < "$TMP_APK" | tr -d ' ')
  SIZE_MB=$(awk "BEGIN { printf \"%.2f\", ${BYTES} / 1048576 }")
  REMOTE_SHA256=$(shasum -a 256 "$TMP_APK" | awk '{print $1}')

  echo "OK: Ambos recursos responden HTTP 200."
  echo "Tamaño en GitHub: ${SIZE_MB} MB (${BYTES} bytes)"
  echo "SHA-256 en GitHub: ${REMOTE_SHA256}"

  if [ -f "$LOCAL_APK" ]; then
    LOCAL_SHA256=$(shasum -a 256 "$LOCAL_APK" | awk '{print $1}')
    echo "SHA-256 local:     ${LOCAL_SHA256}"
    if [ "$REMOTE_SHA256" = "$LOCAL_SHA256" ]; then
      echo "Coincidencia exacta: El APK en GitHub es idéntico al APK local."
    else
      echo "Aviso: El SHA-256 de GitHub difiere del APK local."
    fi
  fi
else
  echo "ERROR: Revisa que version.json esté en '$BRANCH' y que el release '${TAG}' tenga 'app-debug.apk'."
  exit 1
fi
