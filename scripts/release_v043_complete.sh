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

trap 'printf "${G}Proceso finalizado en verde.${R}\n"' EXIT

GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"

CURRENT_CODE=$(grep -E 'versionCode' "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
CURRENT_CODE=${CURRENT_CODE:-43}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 44 ] && NEXT_CODE=44

NEW_VER="0.4.3"
TAG_NAME="v${NEW_VER}"
RELEASE_NOTES="DashPilotAuto ${TAG_NAME} (Build ${NEXT_CODE}): Centro de control total en Inicio con visibilidad configurable de pestañas/apartados, nueva pestaña Permisos con auditoría post-actualización, ChangeLog sincronizado y OTA automático."

log_green "[1/6] Actualizando versionName=${NEW_VER}, versionCode=${NEXT_CODE}, version.json y CHANGELOG.md..."
sed -i.bak -E "s/(versionCode[[:space:]]*=*[[:space:]]*)[0-9]+/\1${NEXT_CODE}/" "$GRADLE_FILE"
sed -i.bak -E "s/(versionName[[:space:]]*=*[[:space:]]*\")[^\"]+(\")/\1${NEW_VER}\2/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": ${NEXT_CODE},
  "versionName": "${NEW_VER}",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG_NAME}/app-debug.apk",
  "releaseNotes": "${RELEASE_NOTES}"
}
JSONEOF

changelog_md="CHANGELOG.md"
entry="## ${TAG_NAME} (Build ${NEXT_CODE})\n- Centro de control en Inicio para administrar interruptores y decidir qué pestañas o apartados se muestran.\n- Nueva pestaña Permisos con auditoría automática de Accesibilidad, Superposición, Notificaciones, Barra en Vivo e Instalación OTA.\n- Sincronización automática de versión y ChangeLog con mensaje emergente OTA al frente.\n\n"
if [ -f "$changelog_md" ]; then
  if ! grep -q "## ${TAG_NAME} (Build ${NEXT_CODE})" "$changelog_md"; then
    printf "%b%s" "$entry" "$(cat "$changelog_md")" > "$changelog_md"
  fi
else
  printf "# ChangeLog DashPilotAuto\n\n%b" "$entry" > "$changelog_md"
fi

log_green "[2/6] Sincronizando tarjetas de ChangeLog y visibilidad de pestañas en DashPilotScreen.kt..."
python3 - <<PYEOF
from pathlib import Path
import re

new_ver = "${NEW_VER}"
next_code = "${NEXT_CODE}"

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    txt = screen.read_text(encoding="utf-8")

    # Inicializar TabVisibilityManager al abrir DashPilotScreen
    if "TabVisibilityManager.init(context)" not in txt:
        anchor = "val tabs = listOf("
        if anchor in txt:
            txt = txt.replace(
                anchor,
                "androidx.compose.runtime.LaunchedEffect(Unit) { TabVisibilityManager.init(context) }\n    val hiddenTabsSet by TabVisibilityManager.hiddenTabs.collectAsState()\n    " + anchor,
                1
            )

    # Sincronizar tarjeta superior de ChangeLog con v0.4.3 (Build 44)
    txt = re.sub(
        r'NUEVA ACTUALIZACIÓN\s*•\s*v[0-9.]+\s*\(Build\s*[0-9]+\)',
        f'NUEVA ACTUALIZACIÓN • v{new_ver} (Build {next_code})',
        txt
    )
    txt = txt.replace(
        "Novedades v0.4.1 (Build 42) y ChangeLog Actualizado",
        f"Centro de Control en Inicio, Pestaña Permisos y v{new_ver} (Build {next_code})"
    )

    screen.write_text(txt, encoding="utf-8")

# Limpiar cualquier referencia residual de Build 15 en todo el código fuente
for kt in Path("app/src/main/java").rglob("*.kt"):
    content = kt.read_text(encoding="utf-8")
    updated = re.sub(r'Build\s*15\b', 'Build \${BuildConfig.VERSION_CODE}', content)
    if updated != content:
        kt.write_text(updated, encoding="utf-8")
PYEOF

log_green "[3/6] Compilando APK de ${TAG_NAME} (Build ${NEXT_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v043.log"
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

log_green "[4/6] Subiendo cambios, CHANGELOG.md y version.json a GitHub (main)..."
git add -A
git commit -m "Release ${TAG_NAME} (Build ${NEXT_CODE}): Inicio control center, system Permissions audit tab, synced ChangeLog and OTA release" || true
git push origin main

log_green "[5/6] Publicando Release ${TAG_NAME} con APK en GitHub..."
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

log_green "[6/6] Verificando descarga HTTP 200 y SHA-256 en GitHub..."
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
log_green "version.json remoto: $(cat /tmp/verify_${TAG_NAME}_version.json)"
log_green "SHA-256 local:  ${LOCAL_HASH}"
log_green "SHA-256 GitHub: ${REMOTE_HASH}"

if [ "$JSON_CODE" = "200" ] && [ "$APK_CODE" = "200" ] && [ "$LOCAL_HASH" = "$REMOTE_HASH" ]; then
  log_green "EXITO TOTAL: ${TAG_NAME} (Build ${NEXT_CODE}) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
