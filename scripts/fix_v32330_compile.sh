#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Corrigiendo 'Repeated private' y referencia a 'BubbleDesign' en DashPilotScreen.kt..."
python3 - <<'PYEOF'
from pathlib import Path
import re

screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = screen_path.read_text(encoding="utf-8")

# 1. Quitar 'private' repetido
txt = re.sub(r'\bprivate\s+private\s+', 'private ', txt)

# 2. Reemplazar BubbleDesign.entries.size por 6 de forma segura
txt = txt.replace("BubbleDesign.entries.size.coerceAtLeast(1)", "6")
txt = txt.replace("BubbleDesign.entries.size", "6")

screen_path.write_text(txt, encoding="utf-8")
print("OK: Errores de sintaxis y referencia corregidos en DashPilotScreen.kt.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32330_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.30 (32330)..."
bash scripts/build_and_publish_release.sh "3.23.30" "32330" "5 temas con distinta estructura, botones y reubicación sincronizados con la burbuja, estilos de píldora variados (*) y configuración centralizada en Burbuja (*)."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.30 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
