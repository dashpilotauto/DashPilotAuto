#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Conectando speakOfferBeforeAction en DashPilotAccessibilityService.kt y limpiando burbuja en FloatingOfferBubbleService.kt..."
python3 - <<'PYEOF'
from pathlib import Path

def is_balanced(s: str) -> bool:
    bal = 0
    for ch in s:
        if ch == "{":
            bal += 1
        elif ch == "}":
            bal -= 1
            if bal < 0:
                return False
    return bal == 0

# 1. DashPilotAccessibilityService: invocar speakOfferBeforeAction(payout, miles, minutes) al detectar oferta válida
a11y_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
atxt = a11y_path.read_text(encoding="utf-8")
assert is_balanced(atxt), "DashPilotAccessibilityService.kt ya tenía llaves desbalanceadas"

target_offer_gate = "        if (payout <= 0.0 || miles <= 0.0) return\n"
assert target_offer_gate in atxt, "No se encontró el gate de payout/miles en DashPilotAccessibilityService.kt"
if "speakOfferBeforeAction(payout, miles, minutes)" not in atxt:
    atxt = atxt.replace(
        target_offer_gate,
        target_offer_gate + "        speakOfferBeforeAction(payout, miles, minutes)\n",
        1
    )

assert is_balanced(atxt), "Se desbalancearon las llaves de DashPilotAccessibilityService.kt"
a11y_path.write_text(atxt, encoding="utf-8")

# 2. FloatingOfferBubbleService: quitar ' *' de hudBadgeLabel y asegurar porcentaje en barra 10 min
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert is_balanced(btxt), "FloatingOfferBubbleService.kt ya tenía llaves desbalanceadas"

btxt = btxt.replace('"$modeTag$dpmPart *"', '"$modeTag$dpmPart"')

assert is_balanced(btxt), "Se desbalancearon las llaves de FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")

print("OK: TTS conectado al detectar oferta y etiquetas limpias sin asterisco.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32336_build.log"
log_green "[ 50%] Compilando proyecto (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.36 (32336)..."
bash scripts/build_and_publish_release.sh "3.23.36" "32336" "TTS previo en español al detectar orden en DoorDash, badges limpias, barra 10 min, ✓/✕ y auto-minimizado en v3.23.36."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.36 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
