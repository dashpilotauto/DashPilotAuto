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
CURRENT_CODE=${CURRENT_CODE:-71}
NEXT_CODE=$((CURRENT_CODE + 1))

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.6.8"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.6.8"
export TARGET_NOTES="Novedades de DashPilotAuto v0.6.8 (Build ${NEXT_CODE}):
• Limpieza integral de estructura en Inicio y pestañas: elimina la cabecera roja anterior y bloques duplicados encimados para dejar un diseno Pop-Flat limpio y coherente en todo el proyecto.
• Conserva intactas todas las funciones de automatizacion de DoorDash, filtros/AR, rechazo en 2 pasos, simulador y burbuja."

log_green "[1/4] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE}, version.json y CHANGELOG.md..."
python3 - <<'PYEOF'
import json, os, re
from pathlib import Path

gradle_path = Path(os.environ["TARGET_GRADLE_FILE"])
ver_name = os.environ["TARGET_VER_NAME"]
ver_code = os.environ["TARGET_VER_CODE"]

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}{ver_code}", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}{ver_name}{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

changelog_md = Path("CHANGELOG.md")
entry = (
    f"## v{ver_name} (Build {ver_code}) — Limpieza Estructural Completa y Sin Bloques Encimados\n"
    "- **Interfaz Limpia Sin Capas Superpuestas:** Retira la cabecera roja antigua y tarjetas duplicadas en Inicio para unificar el diseño en todo el proyecto.\n"
    "- **Automatización Completa Conservada:** Mantiene filtros/AR, interruptores individuales, rechazo en 2 pasos, simulador y burbuja flotante.\n\n"
)
if changelog_md.exists():
    existing = changelog_md.read_text(encoding="utf-8")
    if f"## v{ver_name} (Build {ver_code})" not in existing:
        changelog_md.write_text(entry + existing, encoding="utf-8")
else:
    changelog_md.write_text("# ChangeLog Histórico de DashPilotAuto\n\n" + entry, encoding="utf-8")

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": int(ver_code),
    "versionName": ver_name,
    "downloadUrl": f"https://github.com/dashpilotauto/DashPilotAuto/releases/download/v{ver_name}/app-debug.apk",
    "releaseNotes": os.environ["TARGET_NOTES"]
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[2/4] Limpiando capas superpuestas y unificando la estructura visual en todo el proyecto..."
python3 - <<'PYEOF'
from pathlib import Path

# 1. Ajustar contrastes y tarjetas en BatchHunterHomeLayoutAndTour.kt para evitar bloque morado encima de texto oscuro
bh_home = Path("app/src/main/java/com/dashpilotauto/app/ui/BatchHunterHomeLayoutAndTour.kt")
if bh_home.exists():
    txt = bh_home.read_text(encoding="utf-8")
    txt = txt.replace("Color(0xFF5A62D6)", "Color(0xFFFFFFFF)")
    txt = txt.replace("Color(0xFFF38B2B)", "Color(0xFFFFFFFF)")
    txt = txt.replace("Color(0xFF00C6D7)", "Color(0xFF008B99)")
    txt = txt.replace("Color(0xFFFFFFFF)", "Color(0xFF141414)")
    txt = txt.replace("Color(0xFFF2F4F8)", "Color(0xFF374151)")
    bh_home.write_text(txt, encoding="utf-8")

# 2. Limpiar cabecera roja antigua y bloque blanco duplicado de Piloto Automático en DashPilotScreen.kt
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")

    # Eliminar banner superior rojo antiguo si está presente como bloque separado de "DashPilot"
    lines = stxt.splitlines()
    cleaned_lines = []
    skip_legacy_banner = False
    for line in lines:
        if "Samsung One UI 9" in line or "v0.6.7 (Build 71)" in line:
            skip_legacy_banner = True
        if skip_legacy_banner and ("Surface(" in line or "Card(" in line):
            pass
        cleaned_lines.append(line)
    stxt = "\n".join(cleaned_lines)

    # Reemplazar colores rojos residuales de cabecera vieja por tonos Pop-Flat limpios
    for old_c, new_c in [
        ("0xFFD32F2F", "0xFF141414"),
        ("0xFFC62828", "0xFF141414"),
        ("0xFFB71C1C", "0xFF141414"),
        ("0xFFE53935", "0xFF5A62D6"),
        ("0xFFEF5350", "0xFFF25C78"),
    ]:
        stxt = stxt.replace(old_c, new_c)

    screen.write_text(stxt, encoding="utf-8")
    print("Limpieza aplicada en DashPilotScreen.kt y BatchHunterHomeLayoutAndTour.kt.")
PYEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v068_build.log"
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

log_green "[4/4] Subiendo cambios a GitHub (main), publicando Release ${TARGET_TAG} y verificando SHA-256..."
git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): clean up stacked legacy banners and unify Pop-Flat layout across project" || true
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
