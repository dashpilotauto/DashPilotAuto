#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Restaurando val context en el inicio de las funciones Composable afectadas..."
python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = bubble_path.read_text(encoding="utf-8")

# 1. Eliminar cualquier línea previa suelta de LocalContext.current para evitar conflictos
lines = [
    ln for ln in txt.splitlines(keepends=True)
    if ln.strip() != "val context = androidx.compose.ui.platform.LocalContext.current"
]
txt = "".join(lines)

# 2. Inyectar exactamente 1 vez al abrir BubbleInlineSettingsPanel (líneas ~1595) y FourDesignOfferBubbleRoot (líneas ~1738)
for fn_sig in [
    "private fun BubbleInlineSettingsPanel(",
    "private fun FourDesignOfferBubbleRoot("
]:
    idx = txt.find(fn_sig)
    assert idx != -1, f"No se encontró {fn_sig}"
    body_open = txt.find(") {", idx)
    assert body_open != -1, f"No se encontró cierre de firma para {fn_sig}"
    insert_pos = body_open + 3
    txt = txt[:insert_pos] + "\n    val context = androidx.compose.ui.platform.LocalContext.current" + txt[insert_pos:]

bubble_path.write_text(txt, encoding="utf-8")
print("OK: LocalContext.current declarado una sola vez por función Composable.")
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
