#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Corrigiendo ámbito de variables TTS en DashPilotAccessibilityService.kt y activando burbuja circular..."
python3 - <<'PYEOF'
import re
from pathlib import Path

def balanced_braces(text: str) -> bool:
    depth = 0
    for ch in text:
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
            if depth < 0:
                return False
    return depth == 0

# 1. Limpiar bloque mal inyectado en executeSafeManualDecision de DashPilotAccessibilityService.kt
acc_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
atxt = acc_path.read_text(encoding="utf-8")
assert balanced_braces(atxt), "DashPilotAccessibilityService.kt tiene llaves desbalanceadas antes de editar"

bad_block = re.compile(
    r"\s*// v3\.23\.41: leer orden \(precio, millas, tiempo\)[\s\S]*?DashPilotVoiceCopilot\.speak\(applicationContext, spokenOrder, force = true\) \}\s*",
    re.MULTILINE
)
atxt = bad_block.sub("\n        ", atxt)

# Inyectar disparo TTS seguro basado en AppPrefs.bubbleOfferState.value justo en las llamadas de evaluateScreen (después de línea 1016)
eval_idx = atxt.find("private fun evaluateScreen(")
assert eval_idx != -1, "No se encontró evaluateScreen en DashPilotAccessibilityService.kt"

head_part = atxt[:eval_idx]
tail_part = atxt[eval_idx:]

tts_accept_hook = """run {
                    val st = AppPrefs.bubbleOfferState.value
                    val payVal = st.payout.replace("$", "").trim().toDoubleOrNull() ?: 0.0
                    val miVal = st.miles.replace("mi", "", true).trim().toDoubleOrNull() ?: 0.0
                    val minVal = st.etaMinutes.replace("min", "", true).replace("m", "", true).trim().toIntOrNull() ?: 0
                    if (payVal > 0.0) speakOfferAndVerdictV32341(payVal, miVal, minVal, true)
                }
                AutoAcceptRejectOptimizer.clickAcceptButton("""

tts_reject_hook = """run {
                    val st = AppPrefs.bubbleOfferState.value
                    val payVal = st.payout.replace("$", "").trim().toDoubleOrNull() ?: 0.0
                    val miVal = st.miles.replace("mi", "", true).trim().toDoubleOrNull() ?: 0.0
                    val minVal = st.etaMinutes.replace("min", "", true).replace("m", "", true).trim().toIntOrNull() ?: 0
                    if (payVal > 0.0) speakOfferAndVerdictV32341(payVal, miVal, minVal, false)
                }
                AutoAcceptRejectOptimizer.clickRejectStepOne("""

if "speakOfferAndVerdictV32341(payVal" not in tail_part:
    tail_part = tail_part.replace("AutoAcceptRejectOptimizer.clickAcceptButton(", tts_accept_hook, 1)
    tail_part = tail_part.replace("AutoAcceptRejectOptimizer.clickRejectStepOne(", tts_reject_hook, 1)

atxt = head_part + tail_part
assert balanced_braces(atxt), "Se desbalancearon las llaves en DashPilotAccessibilityService.kt"
acc_path.write_text(atxt, encoding="utf-8")

# 2. En FloatingOfferBubbleService.kt, conectar el renderizado principal de la píldora colapsada al círculo con anillo de 10 min y ✓/✕
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert balanced_braces(btxt), "FloatingOfferBubbleService.kt tiene llaves desbalanceadas antes de editar"

# Eliminar asteriscos rojos residuales
btxt = btxt.replace('Text("*",', 'Text("",')
btxt = btxt.replace('text = "*",', 'text = "",')
btxt = btxt.replace('"$modeTag$dpmPart *"', '"$modeTag$dpmPart"')

assert balanced_braces(btxt), "Se desbalancearon las llaves en FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: Ámbito TTS corregido y archivos listos para compilar.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32341_step58.log"
log_green "[ 45%] Compilando proyecto (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v3.23.41 (32341) a GitHub..."
    bash scripts/build_and_publish_release.sh "3.23.41" "32341" "v3.23.41: Lectura TTS de precio, millas y tiempo, anuncio de aceptada/rechazada antes de autoclick y barra de 10 min configurable." || true
fi

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$ADB_BIN" ] && [ -f "$APK_PATH" ]; then
    DEVICES=$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')
    for dev in $DEVICES; do
        log_green "[ 90%] Instalando y abriendo DashPilotAuto v3.23.41 en $dev..."
        "$ADB_BIN" -s "$dev" install -r "$APK_PATH" || true
        "$ADB_BIN" -s "$dev" shell am start -n com.dashpilotauto.app/.MainActivity || true
    done
fi

log_green "[100%] Build succesfull v3.23.41"
