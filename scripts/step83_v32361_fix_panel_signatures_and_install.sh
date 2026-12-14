#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

export VER_NAME="3.23.61"
export VER_CODE="32361"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Renovando versión a v$VER_NAME ($VER_CODE) y ajustando firmas del cuadro desplegado..."
python3 - <<'PYEOF'
import os
import re
from pathlib import Path

ver_name = os.environ["VER_NAME"]
ver_code = os.environ["VER_CODE"]

def brace_balance(text: str) -> int:
    depth = 0
    for ch in text:
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
    return depth

# 1. Renovar versión
gradle_path = Path("app/build.gradle.kts")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"versionCode\s*=\s*\d+", f"versionCode = {ver_code}", gtxt)
gtxt = re.sub(r'versionName\s*=\s*"[^"]+"', f'versionName = "{ver_name}"', gtxt)
gradle_path.write_text(gtxt, encoding="utf-8")

vjson_path = Path("version.json")
if vjson_path.exists():
    vtxt = vjson_path.read_text(encoding="utf-8")
    vtxt = re.sub(r'"versionCode"\s*:\s*\d+', f'"versionCode": {ver_code}', vtxt)
    vtxt = re.sub(r'"versionName"\s*:\s*"[^"]+"', f'"versionName": "{ver_name}"', vtxt)
    vtxt = re.sub(r'"version"\s*:\s*"[^"]+"', f'"version": "{ver_name}"', vtxt)
    vjson_path.write_text(vtxt, encoding="utf-8")

# 2. FloatingOfferBubbleService.kt: corregir scroll, callbacks y BubbleMessagesTabPanel
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert brace_balance(btxt) == 0, f"FloatingOfferBubbleService.kt desbalanceado antes de editar"

btxt = btxt.replace(".verticalScroll(rememberScrollState())", ".verticalScroll(androidx.compose.foundation.rememberScrollState())")
btxt = btxt.replace("verticalScroll(", "androidx.compose.foundation.verticalScroll(")
btxt = btxt.replace("onCloseBubble()", "onClose()")
btxt = btxt.replace("onToggleAutoClick(!autoclickActive)", "onToggleAutoclick(!autoclickActive)")

old_msgs_call = """                        BubbleMessagesTabPanel(
                            templates = templates,
                            autoMsgOn = autoMsgOn,
                            dynVarsOn = dynVarsOn,
                            customerName = customerDisplay,
                            onSendQuickText = { msg ->
                                com.dashpilotauto.app.data.AppPrefs.queueBubbleManualMessage(msg)
                            }
                        )"""

new_msgs_call = """                        var localAutoMsg by remember { mutableStateOf(false) }
                        var localDynVars by remember { mutableStateOf(true) }
                        BubbleMessagesTabPanel(
                            templates = templates,
                            isLightSurface = false,
                            autoMsgEnabled = localAutoMsg,
                            dynamicVarsEnabled = localDynVars,
                            onToggleAutoMsg = { localAutoMsg = !localAutoMsg },
                            onToggleDynamicVars = { localDynVars = !localDynVars },
                            onSendQuickTemplate = { tpl ->
                                com.dashpilotauto.app.data.AppPrefs.queueBubbleManualMessage(tpl)
                            }
                        )"""

btxt = btxt.replace(old_msgs_call, new_msgs_call)

final_bal = brace_balance(btxt)
assert final_bal == 0, f"FloatingOfferBubbleService.kt quedó con balance {final_bal}"
bubble_path.write_text(btxt, encoding="utf-8")
print(f"OK: v{ver_name} ({ver_code}) preparada con firmas corregidas y balance de llaves = 0.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32361_build.log"
log_green "[ 45%] Compilando proyecto v$VER_NAME (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v$VER_NAME ($VER_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$VER_NAME" "$VER_CODE" "v$VER_NAME: Corrección de firmas en el cuadro desplegado de la burbuja, ✓ / ✕ por 3s y autoclick intacto." || true
fi

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$ADB_BIN" ] && [ -f "$APK_PATH" ]; then
    DEVICES=$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')
    for dev in $DEVICES; do
        log_green "[ 90%] Reiniciando app y servicio, instalando y abriendo DashPilotAuto v$VER_NAME en $dev..."
        "$ADB_BIN" -s "$dev" shell am force-stop com.dashpilotauto.app || true
        "$ADB_BIN" -s "$dev" install -r "$APK_PATH" || true
        "$ADB_BIN" -s "$dev" shell am start -n com.dashpilotauto.app/.MainActivity || true
    done
fi

log_green "[100%] Build succesfull v$VER_NAME ($VER_CODE)"
