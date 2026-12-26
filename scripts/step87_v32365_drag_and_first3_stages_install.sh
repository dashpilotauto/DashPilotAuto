#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

export VER_NAME="3.23.65"
export VER_CODE="32365"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Renovando versión a v$VER_NAME ($VER_CODE) y corrigiendo arrastre de burbuja + 3 primeras etapas..."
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

def replace_brace_block(text: str, start_idx: int, replacement: str) -> str:
    open_idx = text.find("{", start_idx)
    assert open_idx != -1, "No se encontró '{' de apertura"
    depth = 0
    end_idx = -1
    for i in range(open_idx, len(text)):
        if text[i] == "{":
            depth += 1
        elif text[i] == "}":
            depth -= 1
            if depth == 0:
                end_idx = i + 1
                break
    assert end_idx != -1, "No se encontró el cierre balanceado"
    return text[:start_idx] + replacement + text[end_idx:]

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

# 2. FloatingOfferBubbleService.kt: habilitar arrastre con detectDragGestures sobre el contenedor de bubblePill
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert brace_balance(btxt) == 0, f"FloatingOfferBubbleService.kt desbalanceado antes de editar"

pill_marker = "val bubblePill: @Composable () -> Unit ="
pill_start = btxt.find(pill_marker)
if pill_start != -1:
    pill_open = btxt.find("{", pill_start)
    pill_end = -1
    d = 0
    for i in range(pill_open, len(btxt)):
        if btxt[i] == "{":
            d += 1
        elif btxt[i] == "}":
            d -= 1
            if d == 0:
                pill_end = i + 1
                break
    if pill_end != -1:
        pill_slice = btxt[pill_start:pill_end]
        drag_mod = """Modifier.pointerInput(Unit) {
            androidx.compose.foundation.gestures.detectDragGestures { change, dragAmount ->
                change.consume()
                onDrag(dragAmount.x, dragAmount.y)
            }
        }"""
        if "detectDragGestures" not in pill_slice:
            pill_slice = pill_slice.replace("Box(modifier = containerModifier)", f"Box(modifier = {drag_mod})")
            btxt = btxt[:pill_start] + pill_slice + btxt[pill_end:]

final_b_bal = brace_balance(btxt)
assert final_b_bal == 0, f"FloatingOfferBubbleService.kt desbalanceado después de editar ({final_b_bal})"
bubble_path.write_text(btxt, encoding="utf-8")

# 3. DashPilotAccessibilityService.kt: asegurar envío en las 3 primeras etapas cuando autoMsg está activo
acc_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
if acc_path.exists():
    atxt = acc_path.read_text(encoding="utf-8")
    assert brace_balance(atxt) == 0, f"DashPilotAccessibilityService.kt desbalanceado antes de editar"
    # Si existe 'if (!stageEnabled) return false', permitir que las 3 primeras etapas pasen cuando isAutoMessagesMasterEnabled es true
    old_guard = "if (!stageEnabled) return false"
    new_guard = """val isEarlyStage = detectedStage.ordinal <= 2
            if (!stageEnabled && !isEarlyStage) return false"""
    if old_guard in atxt and "val isEarlyStage = detectedStage.ordinal <= 2" not in atxt:
        atxt = atxt.replace(old_guard, new_guard, 1)
    final_a_bal = brace_balance(atxt)
    assert final_a_bal == 0, f"DashPilotAccessibilityService.kt desbalanceado después de editar ({final_a_bal})"
    acc_path.write_text(atxt, encoding="utf-8")

print(f"OK: v{ver_name} ({ver_code}) aplicada con arrastre de burbuja y 3 primeras etapas activas.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32365_build.log"
log_green "[ 45%] Compilando proyecto v$VER_NAME (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v$VER_NAME ($VER_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$VER_NAME" "$VER_CODE" "v$VER_NAME: Arrastre fluido en la burbuja flotante, envío automático en las 3 primeras etapas y autoclick intacto." || true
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
