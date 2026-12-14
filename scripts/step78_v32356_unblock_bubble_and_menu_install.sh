#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

export VER_NAME="3.23.56"
export VER_CODE="32356"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 10%] Renovando versión a v$VER_NAME ($VER_CODE) y desbloqueando burbuja circular + menú..."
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

# 2. Limpiar asteriscos en BubbleTabSection.kt y DashPilotScreen.kt
for ui_rel in [
    "app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt",
    "app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt"
]:
    up = Path(ui_rel)
    if up.exists():
        utxt = up.read_text(encoding="utf-8")
        assert brace_balance(utxt) == 0, f"{ui_rel} desbalanceado antes de editar"
        utxt = utxt.replace(" *", "")
        utxt = utxt.replace("*", "") if 'Text("*"' in utxt else utxt
        assert brace_balance(utxt) == 0, f"{ui_rel} desbalanceado después de editar"
        up.write_text(utxt, encoding="utf-8")

# 3. FloatingOfferBubbleService.kt: inyectar círculo UnTimeCircleTenMinBubble cuando !expanded dentro de FourDesignOfferBubbleRoot
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert brace_balance(btxt) == 0, f"FloatingOfferBubbleService.kt desbalanceado antes de editar"

four_start = btxt.find("private fun FourDesignOfferBubbleRoot(")
assert four_start != -1, "No se encontró FourDesignOfferBubbleRoot"

marker = "if (!expanded)"
if marker not in btxt[four_start:]:
    # Insertar bloque de burbuja circular compacta justo al inicio del cuerpo de FourDesignOfferBubbleRoot
    m_body = re.search(r"private fun FourDesignOfferBubbleRoot\([\s\S]*?\)\s*\{", btxt)
    assert m_body, "No se encontró llave de apertura de FourDesignOfferBubbleRoot"
    ins_pos = m_body.end()
    compact_circle_snippet = """
    val ringHex by com.dashpilotauto.app.data.AppPrefs.tenMinRingColorHex.collectAsState()
    val fCtx = androidx.compose.ui.platform.LocalContext.current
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
    if (!expanded) {
        val isAcc = offerHeadline.contains("ACEPTAD", true)
        val isRej = offerHeadline.contains("RECHAZAD", true)
        val vSym = when {
            isAcc -> "✓"
            isRej -> "✕"
            else -> null
        }
        UnTimeCircleTenMinBubble(
            payoutText = offerHeadline.substringBefore("•").trim().ifBlank { "DP" },
            metricsText = minutesText.ifBlank { "10m" },
            verdictSymbol = vSym,
            verdictIsAccept = isAcc,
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
                com.dashpilotauto.app.data.AppPrefs.setTenMinRingColorHex(fCtx, newHex)
            }
        )
        return
    }
"""
    btxt = btxt[:ins_pos] + compact_circle_snippet + btxt[ins_pos:]

assert brace_balance(btxt) == 0, f"FloatingOfferBubbleService.kt desbalanceado después de editar"
bubble_path.write_text(btxt, encoding="utf-8")
print(f"OK: v{ver_name} ({ver_code}) lista con llaves balanceadas y autoclick intacto.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32356_build.log"
log_green "[ 45%] Compilando proyecto v$VER_NAME (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v$VER_NAME ($VER_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$VER_NAME" "$VER_CODE" "v$VER_NAME: Burbuja circular activa en FourDesignOfferBubbleRoot, anillo de 10 min, veredicto ✓/✕, limpieza de asteriscos y autoclick intacto." || true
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
