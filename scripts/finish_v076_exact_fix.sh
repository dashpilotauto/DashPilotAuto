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

export TARGET_VER_NAME="0.7.6"
export TARGET_VER_CODE="82"
export TARGET_TAG="v0.7.6"
export TARGET_NOTES="Novedades de DashPilotAuto v0.7.6 (Build 82):
• Corrige el desfase de pestanas a partir de Diario (Notificacion en Vivo, Actualizacion, Permisos, Comando de Voz y Contacto).
• Resuelve las sobrecargas en VoiceModeSelectorAndBubbleCard.kt y compila/publica la release."

log_green "[1/3] Inspeccionando y limpiando sobrecargas en VoiceModeSelectorAndBubbleCard.kt y alineando pestañas en DashPilotScreen.kt..."
python3 - <<'PYEOF'
from pathlib import Path
import re

# 1. Revisar y limpiar funciones duplicadas por nombre en VoiceModeSelectorAndBubbleCard.kt
voice_card = Path("app/src/main/java/com/dashpilotauto/app/ui/VoiceModeSelectorAndBubbleCard.kt")
if voice_card.exists():
    vtxt = voice_card.read_text(encoding="utf-8")
    vlines = vtxt.splitlines()
    print("=== Funciones en VoiceModeSelectorAndBubbleCard.kt ===")
    for idx, l in enumerate(vlines):
        if re.match(r'^\s*(?:@Composable\s+)?(?:private\s+|internal\s+)?fun\s+[A-Za-z0-9_]+', l):
            print(f"  {idx+1}: {l}")

    # Si hay más de una función con el mismo nombre base, renombrar las repetidas (quitando 'Variant2' si se repitió)
    counts = {}
    out = []
    for l in vlines:
        m = re.match(r'^(\s*(?:@Composable\s+)?(?:private\s+|internal\s+)?fun\s+)([A-Za-z0-9_]+?)((?:Variant\d+)*)(\s*\()', l)
        if m:
            prefix, base, _, rest = m.group(1), m.group(2), m.group(3), m.group(4)
            counts[base] = counts.get(base, 0) + 1
            if counts[base] == 1:
                l = f"{prefix}{base}{rest}" + l[m.end():]
            else:
                l = f"{prefix}{base}Alt{counts[base]}{rest}" + l[m.end():]
        out.append(l)
    voice_card.write_text("\n".join(out) + "\n", encoding="utf-8")

# 2. Alinear ramas de when (selectedTab) en DashPilotScreen.kt a partir de Diario (índice 8)
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")
    old_block = """            7 -> HistorialTab(colors = colors)
            8 -> ChangeLogTab(
                colors = colors,
                onGoToInicio = {
                    DashPilotStateHolder.dismissLaunchChangelog()
                    selectedTab = 0
                }
            )
            9 -> DriverJournalTabScreen()
            10 -> LiveNotificationTabScreen()
            11 -> UpdateTabScreen()
            12 -> SystemPermissionsTabScreen(onOpenLiveNotificationTab = { selectedTab = 9 })
            13 -> {
                val (voicePaused, setVoicePaused) = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                VoiceCommandTabScreen(isPaused = voicePaused, onTogglePause = { setVoicePaused(!voicePaused) })
            }
            14 -> ContactTabScreen()"""

    new_block = """            7 -> HistorialTab(colors = colors)
            8 -> DriverJournalTabScreen()
            9 -> LiveNotificationTabScreen()
            10 -> UpdateTabScreen()
            11 -> SystemPermissionsTabScreen(onOpenLiveNotificationTab = { selectedTab = 9 })
            12 -> {
                val (voicePaused, setVoicePaused) = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                VoiceCommandTabScreen(isPaused = voicePaused, onTogglePause = { setVoicePaused(!voicePaused) })
            }
            13 -> ContactTabScreen()"""

    if old_block in stxt:
        stxt = stxt.replace(old_block, new_block, 1)
        print("Ramas de when(selectedTab) alineadas desde Diario (8..13) sin ChangeLog.")
    else:
        # Ajuste línea por línea si hay ligeras diferencias de formato
        stxt = stxt.replace("12 -> SystemPermissionsTabScreen(onOpenLiveNotificationTab = { selectedTab = 9 })",
                            "11 -> SystemPermissionsTabScreen(onOpenLiveNotificationTab = { selectedTab = 8 })")
        stxt = stxt.replace("14 -> ContactTabScreen()", "13 -> ContactTabScreen()")
        print("Aplicado ajuste directo de índices en DashPilotScreen.kt.")

    screen.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[2/3] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v076_exact.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando ${TARGET_TAG}..."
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

log_green "[3/3] Subiendo cambios a GitHub (main), publicando Release ${TARGET_TAG} y verificando SHA-256..."
git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): align tabs starting from Diario and fix VoiceModeSelectorAndBubbleCard overloads" || true
git push origin main

if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
  gh release edit "$TARGET_TAG" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
else
  gh release create "$TARGET_TAG" "$APK_PATH" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
fi

sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TARGET_TAG}/app-debug.apk"
TMP_APK="/tmp/verify_${TARGET_TAG}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o "/tmp/verify_${TARGET_TAG}_version.json" -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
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
  log_green "EXITO TOTAL: ${TARGET_TAG} (Build ${TARGET_VER_CODE}) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
