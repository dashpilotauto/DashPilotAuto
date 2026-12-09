#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Corrigiendo pillVariantIndex duplicado y agregando LocalContext.current en FloatingOfferBubbleService.kt..."
python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = bubble_path.read_text(encoding="utf-8")

# 1. Eliminar declaración duplicada de pillVariantIndex
dup_target = """    var pillVariantIndex by remember { mutableIntStateOf(0) } // 0 = Círculo $/mi/min, 1 = Cápsula Copiar, 2 = Doble Chip Scan, 3 = Orbe Precio
    var pillVariantIndex by remember { mutableIntStateOf(0) } // 0 = Círculo $/mi/min, 1 = Cápsula AUTO+Copiar, 2 = Doble Chip $/mi+Scan, 3 = Orbe Precio"""

single_target = """    val context = androidx.compose.ui.platform.LocalContext.current
    var pillVariantIndex by remember { mutableIntStateOf(0) } // 0 = Círculo $/mi/min, 1 = Cápsula AUTO+Copiar, 2 = Doble Chip $/mi+Scan, 3 = Orbe Precio"""

if dup_target in txt:
    txt = txt.replace(dup_target, single_target, 1)
else:
    lines = txt.splitlines()
    seen_pill = False
    out = []
    for line in lines:
        if "var pillVariantIndex by remember" in line:
            if not seen_pill:
                out.append("    val context = androidx.compose.ui.platform.LocalContext.current")
                out.append(line)
                seen_pill = True
        else:
            out.append(line)
    txt = "\n".join(out) + "\n"

bubble_path.write_text(txt, encoding="utf-8")
print("OK: pillVariantIndex y context corregidos en FloatingOfferBubbleService.kt.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32331_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.31 (32331)..."
bash scripts/build_and_publish_release.sh "3.23.31" "32331" "Funciones ampliadas de píldora minimizada, comandos de autoclick/manejo, lectura de orden, acciones post-aceptación y organización desplegable (*) en v3.23.31."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.31 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
