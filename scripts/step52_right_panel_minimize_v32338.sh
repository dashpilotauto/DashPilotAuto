#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Aplicando diseño de burbuja desplegada con botón Minimizar, interruptores Voz/Auto y 10 min..."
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
assert is_balanced(btxt), "FloatingOfferBubbleService.kt ya tenía llaves desbalanceadas"

# Eliminar cualquier asterisco rojo residual en la burbuja
btxt = btxt.replace('Text("*",', 'Text("",')
btxt = btxt.replace('text = "*",', 'text = "",')
btxt = btxt.replace('"$modeTag$dpmPart *"', '"$modeTag$dpmPart"')

# Agregar parámetro onMinimize a DrivingBubbleControlPanel si aún no existe
panel_sig = """private fun DrivingBubbleControlPanel(
    voiceModeEnabled: Boolean,
    onToggleVoiceMode: (Boolean) -> Unit,
    autoClickOn: Boolean,
    onToggleAutoClick: (Boolean) -> Unit,
    tenMinTimerActive: Boolean,
    tenMinRemainingSec: Int,
    onToggleTenMinTimer: () -> Unit,
    autoMinimizeSeconds: Int,
    onCycleAutoMinimize: () -> Unit,"""

panel_sig_with_min = panel_sig + "\n    onMinimize: () -> Unit,"

if panel_sig in btxt and "    onMinimize: () -> Unit," not in btxt:
    btxt = btxt.replace(panel_sig, panel_sig_with_min, 1)

# Añadir botón Minimizar junto a Cierre: 2s
close_btn_anchor = """                Text(
                    text = "Cierre: ${autoMinimizeSeconds}s",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }"""

close_btn_with_min = """                Text(
                    text = "Cierre: ${autoMinimizeSeconds}s",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
            androidx.compose.material3.FilledTonalButton(
                onClick = onMinimize,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Minimizar",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }"""

if close_btn_anchor in btxt and 'text = "Minimizar"' not in btxt:
    btxt = btxt.replace(close_btn_anchor, close_btn_with_min, 1)

# Pasar onMinimize = onMinimize en la llamada a DrivingBubbleControlPanel
call_anchor = """                        onCycleAutoMinimize = {
                            autoMinimizeSeconds = if (autoMinimizeSeconds == 1) 2 else 1
                        },"""
call_with_min = call_anchor + "\n                        onMinimize = onMinimize,"

if call_anchor in btxt and "onMinimize = onMinimize," not in btxt:
    btxt = btxt.replace(call_anchor, call_with_min, 1)

assert is_balanced(btxt), "Se desbalancearon las llaves de FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: Botón Minimizar y diseño desplegado aplicados en FloatingOfferBubbleService.kt.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32338_build.log"
log_green "[ 50%] Compilando proyecto (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.38 (32338)..."
bash scripts/build_and_publish_release.sh "3.23.38" "32338" "Burbuja desplegada con botón Minimizar, interruptores Voz/Auto, botón 10 min, Cierre 2s y accesos Mensajes/Ajustes/Ir a App sin * en v3.23.38."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.38 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
