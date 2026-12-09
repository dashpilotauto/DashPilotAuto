#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Declarando val context al abrir el cuerpo de BubbleInlineSettingsPanel..."
python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
lines = bubble_path.read_text(encoding="utf-8").splitlines(keepends=True)

in_inline_sig = False
injected = False
out = []

for ln in lines:
    out.append(ln)
    if "fun BubbleInlineSettingsPanel(" in ln:
        in_inline_sig = True
    elif in_inline_sig and not injected and ln.strip().startswith(")") and "{" in ln:
        out.append("    val context = androidx.compose.ui.platform.LocalContext.current\n")
        in_inline_sig = False
        injected = True

assert injected, "No se encontró el cierre de firma ') {' de BubbleInlineSettingsPanel"
bubble_path.write_text("".join(out), encoding="utf-8")
print("OK: val context inyectado en BubbleInlineSettingsPanel.")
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
