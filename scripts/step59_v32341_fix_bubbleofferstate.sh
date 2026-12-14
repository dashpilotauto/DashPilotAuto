#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Reemplazando referencia a bubbleOfferState por extracción directa de oferta en DashPilotAccessibilityService.kt..."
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

acc_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
atxt = acc_path.read_text(encoding="utf-8")
assert balanced_braces(atxt), "DashPilotAccessibilityService.kt tiene llaves desbalanceadas antes de editar"

def make_hook(accepted_bool: str) -> str:
    return f"""run {{
                    val activeText = rootInActiveWindow?.let {{ n ->
                        val sb = StringBuilder()
                        fun walk(x: android.view.accessibility.AccessibilityNodeInfo?) {{
                            if (x == null) return
                            x.text?.let {{ sb.append(it).append(" ") }}
                            x.contentDescription?.let {{ sb.append(it).append(" ") }}
                            for (i in 0 until x.childCount) walk(x.getChild(i))
                        }}
                        walk(n)
                        sb.toString()
                    }}.orEmpty()
                    val payVal = Regex("""\\$\\s*(\\d+(?:\\.\\d{{1,2}})?)""").find(activeText)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
                    val miVal = Regex("""(\\d+(?:\\.\\d+)?)\\s*(mi|miles|millas)""", RegexOption.IGNORE_CASE).find(activeText)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
                    val minVal = Regex("""(\\d+)\\s*(min|mins|minutos|minutes)""", RegexOption.IGNORE_CASE).find(activeText)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                    if (payVal > 0.0) speakOfferAndVerdictV32341(payVal, miVal, minVal, {accepted_bool})
                }}
                AutoAcceptRejectOptimizer.clickAcceptButton(""" if accepted_bool == "true" else f"""run {{
                    val activeText = rootInActiveWindow?.let {{ n ->
                        val sb = StringBuilder()
                        fun walk(x: android.view.accessibility.AccessibilityNodeInfo?) {{
                            if (x == null) return
                            x.text?.let {{ sb.append(it).append(" ") }}
                            x.contentDescription?.let {{ sb.append(it).append(" ") }}
                            for (i in 0 until x.childCount) walk(x.getChild(i))
                        }}
                        walk(n)
                        sb.toString()
                    }}.orEmpty()
                    val payVal = Regex("""\\$\\s*(\\d+(?:\\.\\d{{1,2}})?)""").find(activeText)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
                    val miVal = Regex("""(\\d+(?:\\.\\d+)?)\\s*(mi|miles|millas)""", RegexOption.IGNORE_CASE).find(activeText)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
                    val minVal = Regex("""(\\d+)\\s*(min|mins|minutos|minutes)""", RegexOption.IGNORE_CASE).find(activeText)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                    if (payVal > 0.0) speakOfferAndVerdictV32341(payVal, miVal, minVal, {accepted_bool})
                }}
                AutoAcceptRejectOptimizer.clickRejectStepOne("""

hook_pattern = re.compile(
    r"run \{\s*val st = AppPrefs\.bubbleOfferState\.value[\s\S]*?AutoAcceptRejectOptimizer\.(clickAcceptButton|clickRejectStepOne)\(",
    re.MULTILINE
)

def repl_hook(m):
    fn_name = m.group(1)
    return make_hook("true" if fn_name == "clickAcceptButton" else "false")

atxt = hook_pattern.sub(repl_hook, atxt)
atxt = atxt.replace("AppPrefs.bubbleOfferState.value", "com.dashpilotauto.app.data.AppPrefs.offerState.value")

assert balanced_braces(atxt), "Se desbalancearon las llaves en DashPilotAccessibilityService.kt"
acc_path.write_text(atxt, encoding="utf-8")
print("OK: Referencias a bubbleOfferState resueltas y llaves verificadas.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32341_step59.log"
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
