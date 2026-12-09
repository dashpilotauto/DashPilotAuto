#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Ajustando val context en las líneas 1399 y ~1590 de FloatingOfferBubbleService.kt..."
python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
lines = bubble_path.read_text(encoding="utf-8").splitlines(keepends=True)

# 1. Eliminar línea 1400 si es un duplicado exacto de la 1399
if len(lines) >= 1400 and "val context" in lines[1398] and "val context" in lines[1399]:
    del lines[1399]

# 2. Buscar hacia atrás desde la línea ~1600 el inicio de esa función Composable (cierre de firma ') {')
target_idx = None
for i in range(1599, 1540, -1):
    if i < len(lines) and lines[i].strip().startswith(")") and "{" in lines[i]:
        target_idx = i + 1
        break

assert target_idx is not None, "No se encontró el inicio del cuerpo Composable antes de la línea 1601"
if "val context" not in lines[target_idx]:
    lines.insert(target_idx, "    val context = androidx.compose.ui.platform.LocalContext.current\n")

bubble_path.write_text("".join(lines), encoding="utf-8")
print(f"OK: val context ajustado en línea {target_idx + 1}.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32332_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.32 (32332)..."
bash scripts/build_and_publish_release.sh "3.23.32" "32332" "Precio en grande arriba y millas + minutos juntos en la cabecera de la burbuja desplegada (*) en v3.23.32."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.32 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
