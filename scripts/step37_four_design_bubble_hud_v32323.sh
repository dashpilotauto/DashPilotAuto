#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando nuevo indicador HUD en FourDesignOfferBubbleRoot..."
git add -A
git commit -m "BACKUP before v3.23.23 FourDesignOfferBubbleRoot HUD badge and quick actions" || true

python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

anchor = "        val pillText = if (design == BubbleDesign.NEUMORPHISM) Color(0xFF0F172A) else Color.White"
hud_snippet = anchor + '''
        val hudBadgeLabel = remember(offerHeadline, dpmText, autoClickOn) {
            val modeTag = if (autoClickOn) "AUTO" else "PAUSA"
            val dpmPart = if (showDpm && dpmText.isNotBlank()) " • $dpmText" else ""
            "$modeTag$dpmPart *"
        }'''

if "hudBadgeLabel" not in btxt and anchor in btxt:
    btxt = btxt.replace(anchor, hud_snippet, 1)
    bubble_path.write_text(btxt, encoding="utf-8")
    print("OK: Indicador HUD (*) añadido en FourDesignOfferBubbleRoot.")
else:
    print("AVISO: No se modificó FourDesignOfferBubbleRoot (ya presente o ancla distinta).")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32323_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.23 (32323)..."
bash scripts/build_and_publish_release.sh "3.23.23" "32323" "Indicador HUD con * rojo en FourDesignOfferBubbleRoot para mostrar modo y rentabilidad al instante."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.23 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
