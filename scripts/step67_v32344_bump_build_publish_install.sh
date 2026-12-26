#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

VER_NAME="3.23.44"
VER_CODE="32344"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Renovando versión a v$VER_NAME ($VER_CODE) y verificando integridad de llaves..."
python3 - <<PYEOF
import re
from pathlib import Path

def brace_balance(text: str) -> int:
    depth = 0
    for ch in text:
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
    return depth

gradle_path = Path("app/build.gradle.kts")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"versionCode\s*=\s*\d+", "versionCode = $VER_CODE", gtxt)
gtxt = re.sub(r'versionName\s*=\s*"[^"]+"', 'versionName = "$VER_NAME"', gtxt)
gradle_path.write_text(gtxt, encoding="utf-8")

vjson_path = Path("version.json")
if vjson_path.exists():
    vtxt = vjson_path.read_text(encoding="utf-8")
    vtxt = re.sub(r'"versionCode"\s*:\s*\d+', '"versionCode": $VER_CODE', vtxt)
    vtxt = re.sub(r'"versionName"\s*:\s*"[^"]+"', '"versionName": "$VER_NAME"', vtxt)
    vtxt = re.sub(r'"version"\s*:\s*"[^"]+"', '"version": "$VER_NAME"', vtxt)
    vjson_path.write_text(vtxt, encoding="utf-8")

for rel in [
    "app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt",
    "app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt",
    "app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt",
    "app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt",
    "app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt"
]:
    p = Path(rel)
    if p.exists():
        bal = brace_balance(p.read_text(encoding="utf-8"))
        assert bal == 0, f"{rel} tiene balance de llaves {bal}"

print("OK: Versión renovada a v$VER_NAME ($VER_CODE) y llaves balanceadas en archivos clave.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32344_build.log"
log_green "[ 45%] Compilando proyecto v$VER_NAME (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v$VER_NAME ($VER_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$VER_NAME" "$VER_CODE" "v$VER_NAME: Versión renovada con menú de recuadros con scroll, ajustes de burbuja y autoclick intacto." || true
fi

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$ADB_BIN" ] && [ -f "$APK_PATH" ]; then
    DEVICES=$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')
    for dev in $DEVICES; do
        log_green "[ 90%] Instalando y abriendo DashPilotAuto v$VER_NAME en $dev..."
        "$ADB_BIN" -s "$dev" install -r "$APK_PATH" || true
        "$ADB_BIN" -s "$dev" shell am start -n com.dashpilotauto.app/.MainActivity || true
    done
fi

log_green "[100%] Build succesfull v$VER_NAME ($VER_CODE)"
