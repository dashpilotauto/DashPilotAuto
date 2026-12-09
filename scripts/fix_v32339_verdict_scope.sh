#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Corrigiendo ámbito de veredicto en DrivingBubbleControlPanel..."
python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

bad_snippet = """                    val nextVoice = !voiceModeEnabled
                    onToggleVoiceMode(nextVoice)
                    onToggleAutoClick(!nextVoice)
                    verdictIsAccept = !nextVoice
                    verdictSymbol = if (!nextVoice) "✓" else null"""

clean_snippet = """                    val nextVoice = !voiceModeEnabled
                    onToggleVoiceMode(nextVoice)
                    onToggleAutoClick(!nextVoice)"""

btxt = btxt.replace(bad_snippet, clean_snippet)
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: Ámbito corregido en DrivingBubbleControlPanel.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32339_build.log"
log_green "[ 50%] Compilando proyecto (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.39 (32339)..."
bash scripts/build_and_publish_release.sh "3.23.39" "32339" "Diseño de burbuja con barra 10 min, botón Minimizar, Voz/Auto, Mensajes/Ajustes/Ir a App, ✓/✕ y auto-minimizado sin * en v3.23.39."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.39 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
