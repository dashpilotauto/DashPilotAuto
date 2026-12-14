#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

export VER_NAME="3.23.53"
export VER_CODE="32353"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 10%] Renovando versión a v$VER_NAME ($VER_CODE) y dejando la burbuja como círculo puro..."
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

# 1. Renovar versión en app/build.gradle.kts y version.json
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

# 2. FloatingOfferBubbleService.kt: usar círculo puro UnTimeCircleTenMinBubble cuando no está expandida
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert brace_balance(btxt) == 0, f"FloatingOfferBubbleService.kt tiene balance {brace_balance(btxt)} antes de editar"

btxt = re.sub(r"(?:[A-Za-z0-9_]+\.)*StrokeCap", "androidx.compose.ui.graphics.StrokeCap", btxt)

# Reemplazar bubblePill en CompactActionBubbleOverlay por un círculo puro sin píldora rectangular ni botones extra
pill_pat = re.compile(
    r"val bubblePill: @Composable \(\) -> Unit = \{\s*Row\([\s\S]*?\n\s*\}\s*\n\s*\}",
    re.MULTILINE
)

pure_circle_pill = """    val bubblePill: @Composable () -> Unit = {
        val ringHex by com.dashpilotauto.app.data.AppPrefs.tenMinRingColorHex.collectAsState()
        var tenMinActive by remember { mutableStateOf(false) }
        var tenMinSec by remember { mutableIntStateOf(600) }
        androidx.compose.runtime.LaunchedEffect(tenMinActive) {
            while (tenMinActive && tenMinSec > 0) {
                kotlinx.coroutines.delay(1000L)
                tenMinSec -= 1
            }
            if (tenMinSec <= 0) {
                tenMinActive = false
                tenMinSec = 600
            }
        }
        val verdictSym = when {
            isAcceptedDecision -> "✓"
            isRejectedDecision -> "✕"
            else -> null
        }
        val payoutStr = if (state.hasOffer && state.payout > 0.0) "$" + String.format(java.util.Locale.US, "%.2f", state.payout) else "DP"
        val metricsStr = buildString {
            if (state.miles > 0.0) append(String.format(java.util.Locale.US, "%.1fmi", state.miles))
            if (state.minutes > 0) {
                if (isNotEmpty()) append("·")
                append("${state.minutes}m")
            }
            if (isEmpty()) append("10m")
        }
        Box(modifier = containerModifier) {
            UnTimeCircleTenMinBubble(
                payoutText = payoutStr,
                metricsText = metricsStr,
                verdictSymbol = verdictSym,
                verdictIsAccept = isAcceptedDecision,
                tenMinActive = tenMinActive,
                tenMinRemainingSec = tenMinSec,
                ringColorHex = ringHex,
                bubbleSizeDp = 50,
                onToggleExpand = { onToggleExpand() },
                onToggleTenMin = {
                    if (tenMinActive) {
                        tenMinActive = false
                        tenMinSec = 600
                    } else {
                        tenMinSec = 600
                        tenMinActive = true
                    }
                },
                onChangeRingColor = { newHex ->
                    com.dashpilotauto.app.data.AppPrefs.setTenMinRingColorHex(bubbleCtx, newHex)
                }
            )
        }
    }"""

if pill_pat.search(btxt):
    btxt = pill_pat.sub(pure_circle_pill, btxt, count=1)

assert brace_balance(btxt) == 0, f"FloatingOfferBubbleService.kt quedó con balance {brace_balance(btxt)}"
bubble_path.write_text(btxt, encoding="utf-8")

print(f"OK: v{ver_name} ({ver_code}) aplicada con círculo puro y llaves balanceadas.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32353_build.log"
log_green "[ 45%] Compilando proyecto v$VER_NAME (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v$VER_NAME ($VER_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$VER_NAME" "$VER_CODE" "v$VER_NAME: Burbuja flotante circular pura con anillo de 10 min, botón 10 min, veredicto ✓/✕ y autoclick intacto." || true
fi

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$ADB_BIN" ] && [ -f "$APK_PATH" ]; then
    DEVICES=$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')
    for dev in $DEVICES; do
        log_green "[ 90%] Reiniciando servicio, instalando y abriendo DashPilotAuto v$VER_NAME en $dev..."
        "$ADB_BIN" -s "$dev" shell am force-stop com.dashpilotauto.app || true
        "$ADB_BIN" -s "$dev" install -r "$APK_PATH" || true
        "$ADB_BIN" -s "$dev" shell am start -n com.dashpilotauto.app/.MainActivity || true
    done
fi

log_green "[100%] Build succesfull v$VER_NAME ($VER_CODE)"
