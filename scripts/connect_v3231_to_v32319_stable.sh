#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

BACKUP_BRANCH="backup/before-connect-$(date +%Y%m%d-%H%M%S)"
log_green "[ 10%] Guardando respaldo en rama $BACKUP_BRANCH..."
git branch "$BACKUP_BRANCH" HEAD || true

log_green "[ 25%] Trayendo módulos estables desde backup-v3.23.19 (excluyendo parches rotos de burbuja)..."
MODULE_FILES=(
    "app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt"
    "app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt"
    "app/src/main/java/com/dashpilotauto/app/service/DeadTimeMonitor.kt"
    "app/src/main/java/com/dashpilotauto/app/service/VoiceCommandController.kt"
    "app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt"
    "app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt"
    "app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt"
    "app/src/main/java/com/dashpilotauto/app/voice/VoiceCommandEngine.kt"
    "app/src/main/java/com/dashpilotauto/app/widget/DashPilotTelemetryWidgetProvider.kt"
)

for f in "${MODULE_FILES[@]}"; do
    if git cat-file -e "backup-v3.23.19:$f" 2>/dev/null; then
        git checkout "backup-v3.23.19" -- "$f"
    fi
done

log_green "[ 45%] Restaurando FloatingOfferBubbleService.kt desde backup-v3.23.1 y conectando funciones estables..."
git checkout "backup-v3.23.1" -- "app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt"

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

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert is_balanced(btxt), "FloatingOfferBubbleService.kt base tenía llaves desbalanceadas"

# Limpiar asteriscos rojos residuales en textos
btxt = btxt.replace('Text("*",', 'Text("",')
btxt = btxt.replace('text = "*",', 'text = "",')
btxt = btxt.replace('"$modeTag$dpmPart *"', '"$modeTag$dpmPart"')

assert is_balanced(btxt), "Se desbalancearon las llaves de FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: Módulos sincronizados y burbuja verificada con llaves balanceadas.")
PYEOF

BUILD_LOG="/tmp/dashpilot_connect_v32319.log"
log_green "[ 70%] Verificando compilación (:app:compileDebugKotlin)..."
./gradlew :app:compileDebugKotlin --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

log_green "[ 90%] Compilando APK debug (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 95%] Instalando en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Modelos conectados y compilación correcta (respaldo en $BACKUP_BRANCH)"
