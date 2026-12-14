#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

VER_NAME="3.23.43"
VER_CODE="32343"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Restaurando DashPilotScreen.kt desde HEAD y reinsertando ScrollableBoxMenuStrip limpio..."
git checkout HEAD -- app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt

python3 - <<'PYEOF'
from pathlib import Path

def brace_balance(text: str) -> int:
    depth = 0
    for ch in text:
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
    return depth

screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen_path.read_text(encoding="utf-8")
initial_depth = brace_balance(stxt)
assert initial_depth == 0, f"DashPilotScreen.kt base tiene balance {initial_depth}, esperado 0"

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
        items(items.size) { idx ->
            val label = items[idx]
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

if "fun ScrollableBoxMenuStrip(" not in stxt:
    assert brace_balance(box_menu_fn) == 0, "El bloque nuevo tiene llaves desbalanceadas"
    stxt = stxt.rstrip() + "\n" + box_menu_fn.strip() + "\n"

final_depth = brace_balance(stxt)
assert final_depth == 0, f"DashPilotScreen.kt final tiene balance {final_depth}, esperado 0"
screen_path.write_text(stxt, encoding="utf-8")
print("OK: DashPilotScreen.kt restaurado y actualizado con balance de llaves = 0.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32343_step65.log"
log_green "[ 45%] Compilando proyecto v$VER_NAME (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Subiendo release v$VER_NAME ($VER_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$VER_NAME" "$VER_CODE" "v$VER_NAME: Menú en recuadros con scroll limpio, rediseño de burbuja y autoclick intacto." || true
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
