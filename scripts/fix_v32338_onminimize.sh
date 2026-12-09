#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Asegurando parámetro onMinimize en DrivingBubbleControlPanel..."
python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = bubble_path.read_text(encoding="utf-8")

target_fn = "private fun DrivingBubbleControlPanel("
idx = txt.find(target_fn)
assert idx != -1, "No se encontró DrivingBubbleControlPanel"

close_paren = txt.find(") {", idx)
assert close_paren != -1, "No se encontró cierre de firma ') {' en DrivingBubbleControlPanel"

sig_section = txt[idx:close_paren]
if "onMinimize:" not in sig_section:
    txt = txt[:close_paren] + ",\n    onMinimize: () -> Unit = {}" + txt[close_paren:]

bubble_path.write_text(txt, encoding="utf-8")
print("OK: onMinimize disponible en DrivingBubbleControlPanel.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32338_build.log"
log_green "[ 50%] Compilando proyecto (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.38 (32338)..."
bash scripts/build_and_publish_release.sh "3.23.38" "32338" "Burbuja desplegada con botón Minimizar, interruptores Voz/Auto, botón 10 min, Cierre 2s y accesos Mensajes/Ajustes/Ir a App sin * en v3.23.38."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.38 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
