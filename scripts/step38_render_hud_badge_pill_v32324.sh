#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y renderizando hudBadgeLabel en la píldora de FourDesignOfferBubbleRoot..."
git add -A
git commit -m "BACKUP before v3.23.24 render hudBadgeLabel inside FourDesignOfferBubbleRoot pill" || true

python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

old_pill_row = '''                Text("DP", color = pillText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                Text(if (expanded) "<" else ">", color = pillText.copy(alpha = 0.8f), fontWeight = FontWeight.Bold, fontSize = 13.sp)'''

new_pill_row = '''                Text("DP", color = pillText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = hudBadgeLabel.removeSuffix(" *"),
                        color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                    Text(
                        text = "*",
                        color = Color(0xFFEF4444),
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp
                    )
                }
                Text(if (expanded) "<" else ">", color = pillText.copy(alpha = 0.8f), fontWeight = FontWeight.Bold, fontSize = 13.sp)'''

if old_pill_row in btxt:
    btxt = btxt.replace(old_pill_row, new_pill_row, 1)
    bubble_path.write_text(btxt, encoding="utf-8")
    print("OK: hudBadgeLabel con '*' rojo renderizado en la píldora.")
else:
    print("AVISO: No se encontró el bloque exacto de la píldora.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32324_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.24 (32324)..."
bash scripts/build_and_publish_release.sh "3.23.24" "32324" "Renderizado de hudBadgeLabel con * rojo en la píldora de FourDesignOfferBubbleRoot."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.24 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
