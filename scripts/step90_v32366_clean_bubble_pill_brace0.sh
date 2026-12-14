#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

export VER_NAME="3.23.66"
export VER_CODE="32366"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Restaurando FloatingOfferBubbleService.kt desde HEAD y aplicando bubblePill limpio (balance = 0)..."
git checkout HEAD -- app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt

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

# 2. FloatingOfferBubbleService.kt: actualizar bubblePill con arrastre, anillo 10m y veredicto 3s
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert brace_balance(btxt) == 0, f"FloatingOfferBubbleService.kt base desbalanceado"

btxt = re.sub(r"(?:[A-Za-z0-9_]+\.)*StrokeCap", "androidx.compose.ui.graphics.StrokeCap", btxt)

min_field = "minutes"
state_model_path = Path("app/src/main/java/com/dashpilotauto/app/data/BubbleLiveOfferState.kt")
if state_model_path.exists():
    sm_txt = state_model_path.read_text(encoding="utf-8")
    for candidate in ["etaMinutes", "estimatedMinutes", "durationMinutes", "minutes", "timeMinutes", "mins"]:
        if re.search(rf"\bval\s+{candidate}\s*:\s*Int", sm_txt):
            min_field = candidate
            break

pill_marker = "val bubblePill: @Composable () -> Unit ="
pill_start = btxt.find(pill_marker)
assert pill_start != -1, "No se encontró bubblePill en FloatingOfferBubbleService.kt"

clean_pill = f"""val bubblePill: @Composable () -> Unit = {{
        val ringHex by com.dashpilotauto.app.data.AppPrefs.tenMinRingColorHex.collectAsState()
        var tenMinActive by remember {{ mutableStateOf(false) }}
        var tenMinSec by remember {{ mutableIntStateOf(600) }}
        androidx.compose.runtime.LaunchedEffect(tenMinActive) {{
            while (tenMinActive && tenMinSec > 0) {{
                kotlinx.coroutines.delay(1000L)
                tenMinSec -= 1
            }}
            if (tenMinSec <= 0) {{
                tenMinActive = false
                tenMinSec = 600
            }}
        }}

        val currentDecisionTag = when {{
            isAcceptedDecision -> "ACCEPT"
            isRejectedDecision -> "REJECT"
            else -> ""
        }}
        var timedVerdictSymbol by remember {{ mutableStateOf<String?>(null) }}
        var timedVerdictAccept by remember {{ mutableStateOf(false) }}
        androidx.compose.runtime.LaunchedEffect(currentDecisionTag) {{
            if (currentDecisionTag == "ACCEPT") {{
                timedVerdictSymbol = "✓"
                timedVerdictAccept = true
                kotlinx.coroutines.delay(3000L)
                timedVerdictSymbol = null
            }} else if (currentDecisionTag == "REJECT") {{
                timedVerdictSymbol = "✕"
                timedVerdictAccept = false
                kotlinx.coroutines.delay(3000L)
                timedVerdictSymbol = null
            }}
        }}

        val payoutStr = if (state.hasOffer && state.payout > 0.0) "$" + String.format(java.util.Locale.US, "%.2f", state.payout) else "DP"
        val metricsStr = buildString {{
            if (state.miles > 0.0) append(String.format(java.util.Locale.US, "%.1fmi", state.miles))
            if (state.{min_field} > 0) {{
                if (isNotEmpty()) append("·")
                append("${{state.{min_field}}}m")
            }}
            if (isEmpty()) append("10m")
        }}
        Box(
            modifier = androidx.compose.ui.Modifier.pointerInput(Unit) {{
                androidx.compose.foundation.gestures.detectDragGestures(
                    onDrag = {{ change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x, dragAmount.y)
                    }}
                )
            }}
        ) {{
            UnTimeCircleTenMinBubble(
                payoutText = payoutStr,
                metricsText = metricsStr,
                verdictSymbol = timedVerdictSymbol,
                verdictIsAccept = timedVerdictAccept,
                tenMinActive = tenMinActive,
                tenMinRemainingSec = tenMinSec,
                ringColorHex = ringHex,
                bubbleSizeDp = 52,
                onToggleExpand = {{ onToggleExpand() }},
                onToggleTenMin = {{
                    if (tenMinActive) {{
                        tenMinActive = false
                        tenMinSec = 600
                    }} else {{
                        tenMinSec = 600
                        tenMinActive = true
                    }}
                }},
                onChangeRingColor = {{ newHex ->
                    com.dashpilotauto.app.data.AppPrefs.setTenMinRingColorHex(bubbleCtx, newHex)
                }}
            )
        }}
    }}"""

btxt = replace_brace_block(btxt, pill_start, clean_pill)
final_bal = brace_balance(btxt)
assert final_bal == 0, f"FloatingOfferBubbleService.kt quedó con balance {final_bal}"
bubble_path.write_text(btxt, encoding="utf-8")
print(f"OK: v{ver_name} ({ver_code}) aplicada con balance de llaves = 0.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32366_build.log"
log_green "[ 45%] Compilando proyecto v$VER_NAME (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v$VER_NAME ($VER_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$VER_NAME" "$VER_CODE" "v$VER_NAME: Burbuja circular con arrastre limpio, anillo 10m, veredicto ✓/✕ por 3s y autoclick intacto." || true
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
