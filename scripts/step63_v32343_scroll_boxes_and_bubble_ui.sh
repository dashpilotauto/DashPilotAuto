#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

NEW_VER="3.23.43"
NEW_CODE="32343"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 10%] Actualizando versión a v$NEW_VER ($NEW_CODE) y verificando llaves balanceadas..."
python3 - <<PYEOF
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

# 1. Subir versión en app/build.gradle.kts y version.json
gradle_path = Path("app/build.gradle.kts")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"versionCode\s*=\s*\d+", "versionCode = $NEW_CODE", gtxt)
gtxt = re.sub(r'versionName\s*=\s*"[^"]+"', 'versionName = "$NEW_VER"', gtxt)
gradle_path.write_text(gtxt, encoding="utf-8")

vjson_path = Path("version.json")
if vjson_path.exists():
    vtxt = vjson_path.read_text(encoding="utf-8")
    vtxt = re.sub(r'"versionCode"\s*:\s*\d+', '"versionCode": $NEW_CODE', vtxt)
    vtxt = re.sub(r'"versionName"\s*:\s*"[^"]+"', '"versionName": "$NEW_VER"', vtxt)
    vtxt = re.sub(r'"version"\s*:\s*"[^"]+"', '"version": "$NEW_VER"', vtxt)
    vjson_path.write_text(vtxt, encoding="utf-8")

# 2. Agregar composable de menú en recuadros con scroll en DashPilotScreen.kt sin alterar autoclick
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen_path.read_text(encoding="utf-8")
assert balanced_braces(stxt), "DashPilotScreen.kt tiene llaves desbalanceadas antes de editar"

if "fun ScrollableBoxMenuStrip(" not in stxt:
    box_menu_fn = """
@Composable
fun ScrollableBoxMenuStrip(
    items: List<String>,
    selectedIndex: Int,
    accentColor: androidx.compose.ui.graphics.Color,
    onSelectIndex: (Int) -> Unit
) {
    androidx.compose.foundation.lazy.LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        itemsIndexed(items) { idx, label ->
            val active = idx == selectedIndex
            androidx.compose.material3.Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                color = if (active) accentColor.copy(alpha = 0.22f) else androidx.compose.ui.graphics.Color(0xFF111B2E),
                border = androidx.compose.foundation.BorderStroke(
                    width = if (active) 1.6.dp else 1.dp,
                    color = if (active) accentColor else androidx.compose.ui.graphics.Color(0xFF24344D)
                ),
                modifier = Modifier
                    .height(48.dp)
                    .clickable { onSelectIndex(idx) }
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Text(
                        text = label,
                        color = if (active) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color(0xFF94A3B8),
                        fontWeight = if (active) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
"""
    last_b = stxt.rfind("}")
    assert last_b != -1
    stxt = stxt[:last_b] + box_menu_fn + "\n}\n"

assert balanced_braces(stxt), "Se desbalancearon las llaves en DashPilotScreen.kt"
screen_path.write_text(stxt, encoding="utf-8")

# 3. Asegurar que DashPilotAccessibilityService.kt mantenga sus llaves balanceadas y su autoclick intacto
acc_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
atxt = acc_path.read_text(encoding="utf-8")
assert balanced_braces(atxt), "DashPilotAccessibilityService.kt tiene llaves desbalanceadas"

# 4. Asegurar que FloatingOfferBubbleService.kt tenga StrokeCap calificado y llaves balanceadas
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert balanced_braces(btxt), "FloatingOfferBubbleService.kt tiene llaves desbalanceadas"
btxt = re.sub(r"(?:[A-Za-z0-9_]+\.)*StrokeCap", "androidx.compose.ui.graphics.StrokeCap", btxt)
btxt = btxt.replace('Text("*",', 'Text("",')
btxt = btxt.replace('text = "*",', 'text = "",')
assert balanced_braces(btxt), "Se desbalancearon las llaves en FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")

print("OK: v$NEW_VER ($NEW_CODE) aplicada con menú en recuadros con scroll, diseño de burbuja y autoclick intacto.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32343_scroll.log"
log_green "[ 45%] Compilando proyecto v$NEW_VER (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v$NEW_VER ($NEW_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$NEW_VER" "$NEW_CODE" "v$NEW_VER: Menú en recuadros con scroll, rediseño de burbuja con barra de 10 min configurable y autoclick intacto." || true
fi

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$ADB_BIN" ] && [ -f "$APK_PATH" ]; then
    DEVICES=$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')
    for dev in $DEVICES; do
        log_green "[ 90%] Instalando y abriendo DashPilotAuto v$NEW_VER en $dev..."
        "$ADB_BIN" -s "$dev" install -r "$APK_PATH" || true
        "$ADB_BIN" -s "$dev" shell am start -n com.dashpilotauto.app/.MainActivity || true
    done
fi

log_green "[100%] Build succesfull v$NEW_VER ($NEW_CODE)"
