#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando burbuja circular escalable + panel combinable (*)..."
git add -A
git commit -m "BACKUP before v3.23.28 circular scalable bubble and combinable expanded panel" || true

python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

old_state = """    val design = BubbleDesign.values().getOrElse(AppPrefs.bubbleThemeIndex) { BubbleDesign.GLASSMORPHISM }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Oferta, 1 = Mensajes
    var inlineCfgOpen by remember { mutableStateOf(false) }
    var pillCfgOpen by remember { mutableStateOf(false) }
    var showPillHud by remember { mutableStateOf(true) }
    var showPillCopy by remember { mutableStateOf(true) }
    var showPillScan by remember { mutableStateOf(false) }"""

new_state = """    val design = BubbleDesign.values().getOrElse(AppPrefs.bubbleThemeIndex) { BubbleDesign.GLASSMORPHISM }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Oferta, 1 = Mensajes
    var inlineCfgOpen by remember { mutableStateOf(false) }
    var pillCfgOpen by remember { mutableStateOf(false) }
    var showPillHud by remember { mutableStateOf(true) }
    var showPillCopy by remember { mutableStateOf(true) }
    var showPillScan by remember { mutableStateOf(false) }
    var sizePresetIndex by remember { mutableIntStateOf(1) } // 0 = 58dp, 1 = 66dp, 2 = 76dp
    var layoutModeIndex by remember { mutableIntStateOf(0) } // 0 = Grupos, 1 = Compacto
    val circleSizeDp = when (sizePresetIndex) {
        0 -> 58.dp
        2 -> 76.dp
        else -> 66.dp
    }
    val uiScale = when (sizePresetIndex) {
        0 -> 0.90f
        2 -> 1.15f
        else -> 1.0f
    }
    val headlineParts = offerHeadline.split("•").map { it.trim() }.filter { it.isNotEmpty() }
    val circlePriceText = headlineParts.firstOrNull()?.ifBlank { "$0.00" } ?: "$0.00"
    val circleMilesText = headlineParts.getOrNull(1) ?: ""
    val circleSubText = remember(circleMilesText, minutesText, showTime) {
        val cleanMin = minutesText.replace(" min", "m").trim()
        val items = buildList {
            if (circleMilesText.isNotBlank()) add(circleMilesText)
            if (showTime && cleanMin.isNotBlank()) add(cleanMin)
        }
        items.joinToString(" • ")
    }"""

start_marker = "        androidx.compose.material3.Surface(\n            shape = pillShape,"
end_marker = "        if (expanded) {"

assert old_state in btxt, "No se encontró old_state"
assert start_marker in btxt, "No se encontró start_marker"
assert end_marker in btxt, "No se encontró end_marker"

s_idx = btxt.index(start_marker)
e_idx = btxt.index(end_marker)

new_circle_block = """        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(circleSizeDp + 6.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x, dragAmount.y)
                    }
                }
        ) {
            androidx.compose.material3.Surface(
                shape = androidx.compose.foundation.shape.CircleShape,
                color = pillBg,
                border = androidx.compose.foundation.BorderStroke(
                    width = 1.6.dp,
                    color = if (autoClickOn) Color(0xFF22C55E) else pillBorder
                ),
                shadowElevation = if (design == BubbleDesign.NEUMORPHISM) 6.dp else 4.dp,
                modifier = Modifier
                    .size(circleSizeDp)
                    .clickable { onToggleExpand() }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = circlePriceText,
                        color = pillText,
                        fontWeight = FontWeight.Black,
                        fontSize = (14.5f * uiScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (circleSubText.isNotBlank()) {
                        Text(
                            text = circleSubText,
                            color = if (design == BubbleDesign.NEUMORPHISM) Color(0xFF334155) else Color(0xFF94A3B8),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (9f * uiScale).sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            Text(
                text = "*",
                color = Color(0xFFEF4444),
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 2.dp, top = 1.dp)
                    .clickable { onToggleAutoClick(!autoClickOn) }
            )
        }

"""

old_expanded_panel = """        if (expanded) {
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xF2090D16),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF334155)),
                modifier = Modifier.widthIn(min = 210.dp, max = 280.dp)
            ) {"""

new_expanded_panel = """        if (expanded) {
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(16.dp),
                color = pillBg,
                border = androidx.compose.foundation.BorderStroke(1.2.dp, pillBorder),
                modifier = Modifier.widthIn(min = 220.dp, max = 300.dp)
            ) {"""

old_model_chip = """                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                val entries = BubbleDesign.entries
                                val nextIdx = (design.ordinal + 1).mod(entries.size)
                                AppPrefs.bubbleThemeIndex = nextIdx
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Modelo",
                                    color = Color(0xFF38BDF8),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "*",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }"""

new_model_chip = old_model_chip + """
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { layoutModeIndex = (layoutModeIndex + 1).mod(2) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (layoutModeIndex == 0) "Grupos" else "Compacto",
                                    color = Color(0xFFFBBF24),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "*",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = (11f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { sizePresetIndex = (sizePresetIndex + 1).mod(3) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Tamaño",
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "*",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = (11f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }"""

assert old_expanded_panel in btxt, "No se encontró old_expanded_panel"
assert old_model_chip in btxt, "No se encontró old_model_chip"

btxt = btxt[:s_idx] + new_circle_block + btxt[e_idx:]
btxt = (
    btxt.replace(old_state, new_state, 1)
    .replace(old_expanded_panel, new_expanded_panel, 1)
    .replace(old_model_chip, new_model_chip, 1)
)
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: Burbuja circular escalable y panel combinable (*) aplicados.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32328_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.28 (32328)..."
bash scripts/build_and_publish_release.sh "3.23.28" "32328" "Burbuja circular escalable (precio grande + millas/tiempo en escala) y panel desplegable combinable (*) en v3.23.28."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.28 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
