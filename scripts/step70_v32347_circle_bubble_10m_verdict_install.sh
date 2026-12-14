#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

VER_NAME="3.23.47"
VER_CODE="32347"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 10%] Renovando versión a v$VER_NAME ($VER_CODE) y actualizando burbuja circular + 10 min + veredicto..."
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

# 1. Subir versión en app/build.gradle.kts y version.json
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

# 2. FloatingOfferBubbleService.kt: conectar círculo con anillo de 10 min, botón 10 min y ✓/✕ en la vista colapsada
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert brace_balance(btxt) == 0, f"FloatingOfferBubbleService.kt tiene balance {brace_balance(btxt)} antes de editar"

btxt = re.sub(r"(?:[A-Za-z0-9_]+\.)*StrokeCap", "androidx.compose.ui.graphics.StrokeCap", btxt)

# Inyectar estado de 10 minutos y color del anillo dentro de CompactActionBubbleOverlay
target_row_block = """            Row(
                modifier = Modifier.clickable { onToggleExpand() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (state.hasOffer && state.payout > 0.0) "$${"%.2f".format(state.payout)}" else "DP",
                    color = theme.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black
                )
                Icon(
                    imageVector = if (state.expanded) Icons.Rounded.KeyboardArrowLeft else Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = neonBorderColor,
                    modifier = Modifier.size(16.dp)
                )
            }"""

circle_10m_block = """            val ringHex by com.dashpilotauto.app.data.AppPrefs.tenMinRingColorHex.collectAsState()
            val bubbleCtx = androidx.compose.ui.platform.LocalContext.current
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
            val payoutStr = if (state.hasOffer && state.payout > 0.0) "$${"%.2f".format(state.payout)}" else "DP"
            val metricsStr = buildString {
                if (state.miles > 0.0) append("${"%.1f".format(state.miles)}mi")
                if (state.etaMinutes > 0) {
                    if (isNotEmpty()) append("·")
                    append("${state.etaMinutes}m")
                }
                if (isEmpty()) append("10m")
            }
            UnTimeCircleTenMinBubble(
                payoutText = payoutStr,
                metricsText = metricsStr,
                verdictSymbol = verdictSym,
                verdictIsAccept = isAcceptedDecision,
                tenMinActive = tenMinActive,
                tenMinRemainingSec = tenMinSec,
                ringColorHex = ringHex,
                bubbleSizeDp = 46,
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
            )"""

if target_row_block in btxt and "UnTimeCircleTenMinBubble(" not in btxt.split("fun UnTimeCircleTenMinBubble(")[0]:
    btxt = btxt.replace(target_row_block, circle_10m_block, 1)

assert brace_balance(btxt) == 0, f"FloatingOfferBubbleService.kt quedó con balance {brace_balance(btxt)}"
bubble_path.write_text(btxt, encoding="utf-8")

# 3. BubbleTabSection.kt: colocar TenMinRingColorSelectorCard dentro de BubbleTabSection
tab_path = Path("app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt")
if tab_path.exists():
    ttxt = tab_path.read_text(encoding="utf-8")
    assert brace_balance(ttxt) == 0, f"BubbleTabSection.kt tiene balance {brace_balance(ttxt)} antes de editar"
    if "fun TenMinRingColorSelectorCard(" in ttxt and "TenMinRingColorSelectorCard()" not in ttxt:
        m_tab = re.search(r"fun BubbleTabSection\([^)]*\)\s*\{", ttxt)
        if m_tab:
            p = m_tab.end()
            ttxt = ttxt[:p] + "\n    TenMinRingColorSelectorCard()\n" + ttxt[p:]
    assert brace_balance(ttxt) == 0, f"BubbleTabSection.kt quedó con balance {brace_balance(ttxt)}"
    tab_path.write_text(ttxt, encoding="utf-8")

print("OK: v$VER_NAME ($VER_CODE) aplicada manteniendo autoclick intacto.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32347_build.log"
log_green "[ 45%] Compilando proyecto v$VER_NAME (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v$VER_NAME ($VER_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$VER_NAME" "$VER_CODE" "v$VER_NAME: Burbuja circular con anillo de 10 min, botón 10 min, veredicto ✓/✕, selector de color en ajustes y autoclick intacto." || true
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
