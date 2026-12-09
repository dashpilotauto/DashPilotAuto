#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Corrigiendo @Composable duplicado antes de DrivingBubbleControlPanel y restaurándolo en FourDesignOfferBubbleRoot..."
python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = bubble_path.read_text(encoding="utf-8")

# 1. Eliminar @Composable duplicado antes de DrivingBubbleControlPanel
txt = txt.replace("@Composable\n@Composable\nprivate fun DrivingBubbleControlPanel(", "@Composable\nprivate fun DrivingBubbleControlPanel(", 1)

# 2. Asegurar @Composable justo antes de FourDesignOfferBubbleRoot
if "\n@Composable\nprivate fun FourDesignOfferBubbleRoot(" not in txt:
    txt = txt.replace("\nprivate fun FourDesignOfferBubbleRoot(", "\n@Composable\nprivate fun FourDesignOfferBubbleRoot(", 1)

bubble_path.write_text(txt, encoding="utf-8")
print("OK: Anotación @Composable corregida.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32333_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.33 (32333)..."
bash scripts/build_and_publish_release.sh "3.23.33" "32333" "TTS previo en español al detectar orden, modo Voz/Autoclick, barra 10 min amarilla, insignias ✓/✕ y auto-minimizado configurable sin * rojos en v3.23.33."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.33 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
