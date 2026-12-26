#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

export VER_NAME="3.23.64"
export VER_CODE="32364"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Renovando versión a v$VER_NAME ($VER_CODE) y corrigiendo verticalScroll + QuickMessageTemplate..."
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

# 2. Detectar el campo String de texto del mensaje en QuickMessageTemplate
tpl_prop = "body"
for p in Path("app/src/main/java").rglob("*.kt"):
    content = p.read_text(encoding="utf-8")
    m = re.search(r"data class QuickMessageTemplate\s*\(([\s\S]*?)\)", content)
    if m:
        params = m.group(1)
        for cand in ["body", "message", "content", "templateText", "msg", "text", "title"]:
            if re.search(rf"\bval\s+{cand}\s*:\s*String", params):
                tpl_prop = cand
                break
        break

# 3. Corregir imports y llamadas en FloatingOfferBubbleService.kt
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert brace_balance(btxt) == 0, f"FloatingOfferBubbleService.kt desbalanceado antes de editar"

if "import androidx.compose.foundation.verticalScroll" not in btxt:
    btxt = btxt.replace(
        "package com.dashpilotauto.app.service\n",
        "package com.dashpilotauto.app.service\n\nimport androidx.compose.foundation.rememberScrollState\nimport androidx.compose.foundation.verticalScroll\n",
        1
    )

btxt = btxt.replace(
    ".verticalScroll(androidx.compose.foundation.rememberScrollState())",
    ".verticalScroll(rememberScrollState())"
)
btxt = btxt.replace(
    "com.dashpilotauto.app.data.AppPrefs.queueBubbleManualMessage(tpl)",
    f"com.dashpilotauto.app.data.AppPrefs.queueBubbleManualMessage(tpl.{tpl_prop})"
)

final_bal = brace_balance(btxt)
assert final_bal == 0, f"FloatingOfferBubbleService.kt quedó con balance {final_bal}"
bubble_path.write_text(btxt, encoding="utf-8")
print(f"OK: v{ver_name} ({ver_code}) lista usando tpl.{tpl_prop} y balance de llaves = 0.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32364_build.log"
log_green "[ 45%] Compilando proyecto v$VER_NAME (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v$VER_NAME ($VER_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$VER_NAME" "$VER_CODE" "v$VER_NAME: Cuadro desplegado rediseñado, ✓ / ✕ por 3s dentro del círculo y autoclick intacto." || true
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
