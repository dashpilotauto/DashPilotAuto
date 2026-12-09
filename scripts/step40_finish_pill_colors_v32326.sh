#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Completando ramas TACTICAL_HUD y ROUTE_CARD en pillBg y pillBorder..."
python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

old_pill_bg = """        val pillBg = when (design) {
            BubbleDesign.GLASSMORPHISM -> Color(0x991E293B)
            BubbleDesign.NEUMORPHISM -> Color(0xFFE6ECF2)
            BubbleDesign.NEON_CYBERPUNK -> Color(0xEB070B14)
            BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceVariant
        }"""

new_pill_bg = """        val pillBg = when (design) {
            BubbleDesign.GLASSMORPHISM -> Color(0x991E293B)
            BubbleDesign.NEUMORPHISM -> Color(0xFFE6ECF2)
            BubbleDesign.NEON_CYBERPUNK -> Color(0xEB070B14)
            BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceVariant
            BubbleDesign.TACTICAL_HUD -> Color(0xF2090D16)
            BubbleDesign.ROUTE_CARD -> Color(0xF2111827)
        }"""

old_pill_border = """        val pillBorder = when (design) {
            BubbleDesign.GLASSMORPHISM -> Color(0x88E2E8F0)
            BubbleDesign.NEUMORPHISM -> Color(0xFFB8C4D4)
            BubbleDesign.NEON_CYBERPUNK -> Color(0xFF00FFCC)
            BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.primary
        }"""

new_pill_border = """        val pillBorder = when (design) {
            BubbleDesign.GLASSMORPHISM -> Color(0x88E2E8F0)
            BubbleDesign.NEUMORPHISM -> Color(0xFFB8C4D4)
            BubbleDesign.NEON_CYBERPUNK -> Color(0xFF00FFCC)
            BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.primary
            BubbleDesign.TACTICAL_HUD -> Color(0xFF38BDF8)
            BubbleDesign.ROUTE_CARD -> Color(0xFFFBBF24)
        }"""

assert old_pill_bg in btxt, "No se encontró old_pill_bg"
assert old_pill_border in btxt, "No se encontró old_pill_border"

btxt = btxt.replace(old_pill_bg, new_pill_bg, 1).replace(old_pill_border, new_pill_border, 1)
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: pillBg y pillBorder actualizados con TACTICAL_HUD y ROUTE_CARD.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32326_final.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.26 (32326)..."
bash scripts/build_and_publish_release.sh "3.23.26" "32326" "Nuevos modelos TACTICAL_HUD y ROUTE_CARD, selector de modelo en vivo (*) y toggle rápido AUTO/PAUSA en píldora (*)."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.26 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
