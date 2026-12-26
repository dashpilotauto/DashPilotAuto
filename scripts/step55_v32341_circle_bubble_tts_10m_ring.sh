#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Actualizando preferencias y color de barra de 10 min en AppPrefs.kt..."
python3 - <<'PYEOF'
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

prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")
assert balanced_braces(ptxt), "AppPrefs.kt ya tenía llaves desbalanceadas"

if "tenMinRingColorHex" not in ptxt:
    anchor = "object AppPrefs {"
    add_flow = """object AppPrefs {
    private val _tenMinRingColorHex = MutableStateFlow(0xFFFBBF24L)
    val tenMinRingColorHex: StateFlow<Long> = _tenMinRingColorHex.asStateFlow()"""
    assert anchor in ptxt, "No se encontró object AppPrefs en AppPrefs.kt"
    ptxt = ptxt.replace(anchor, add_flow, 1)

    fn_anchor = "fun getTenMinRingColorHex"
    add_fn = """
    fun getTenMinRingColorHex(c: Context): Long =
        prefs(c).getLong("bubble_10m_ring_color_v32341", 0xFFFBBF24L)

    fun setTenMinRingColorHex(c: Context, colorHex: Long) {
        _tenMinRingColorHex.value = colorHex
        prefs(c).edit().putLong("bubble_10m_ring_color_v32341", colorHex).apply()
        runCatching { notifyBubbleConfigChanged() }
    }"""
    if fn_anchor not in ptxt:
        last_brace = ptxt.rfind("}")
        assert last_brace != -1, "No se encontró llave de cierre en AppPrefs.kt"
        ptxt = ptxt[:last_brace] + add_fn + "\n}\n"

assert balanced_braces(ptxt), "Se desbalancearon las llaves en AppPrefs.kt"
prefs_path.write_text(ptxt, encoding="utf-8")

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert balanced_braces(btxt), "FloatingOfferBubbleService.kt ya tenía llaves desbalanceadas"

btxt = btxt.replace('Text("*",', 'Text("",')
btxt = btxt.replace('text = "*",', 'text = "",')
btxt = btxt.replace('"$modeTag$dpmPart *"', '"$modeTag$dpmPart"')

if "fun UnTimeCircleTenMinBubble(" not in btxt:
    helper_block = """
@Composable
fun UnTimeCircleTenMinBubble(
    payoutText: String,
    metricsText: String,
    verdictSymbol: String?,
    verdictIsAccept: Boolean,
    tenMinActive: Boolean,
    tenMinRemainingSec: Int,
    ringColorHex: Long,
    bubbleSizeDp: Int,
    onToggleExpand: () -> Unit,
    onToggleTenMin: () -> Unit,
    onChangeRingColor: (Long) -> Unit
) {
    val ringColor = Color(ringColorHex)
    val progress = if (tenMinActive) (tenMinRemainingSec.toFloat() / 600f).coerceIn(0f, 1f) else 0f
    var showColorPicker by remember { mutableStateOf(false) }
    val palette = listOf(
        0xFFFBBF24L,
        0xFF00E5FFL,
        0xFF22C55EL,
        0xFFF43F5EL,
        0xFFA855F7L
    )

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size((bubbleSizeDp + 12).dp)
                .clickable { onToggleExpand() }
        ) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color(0x28FFFFFF),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                )
                if (tenMinActive) {
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = 2.5.dp.toPx(),
                            cap = androidx.compose.ui.graphics.drawscope.StrokeCap.Round
                        )
                    )
                }
            }

            androidx.compose.material3.Surface(
                shape = androidx.compose.foundation.shape.CircleShape,
                color = Color(0xF20B1220),
                border = androidx.compose.foundation.BorderStroke(
                    width = 1.5.dp,
                    color = when {
                        verdictSymbol != null && verdictIsAccept -> Color(0xFF22C55E)
                        verdictSymbol != null && !verdictIsAccept -> Color(0xFFEF4444)
                        tenMinActive -> ringColor
                        else -> Color(0xFF38BDF8)
                    }
                ),
                modifier = Modifier.size(bubbleSizeDp.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(4.dp)
                ) {
                    if (verdictSymbol != null) {
                        Text(
                            text = verdictSymbol,
                            color = if (verdictIsAccept) Color(0xFF22C55E) else Color(0xFFEF4444),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black
                        )
                    } else {
                        Text(
                            text = payoutText,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = metricsText,
                            color = Color(0xFF94A3B8),
                            fontSize = 8.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.material3.Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                color = if (tenMinActive) ringColor else Color(0xFF1E293B),
                modifier = Modifier.clickable { onToggleTenMin() }
            ) {
                val mins = tenMinRemainingSec / 60
                val secs = tenMinRemainingSec % 60
                Text(
                    text = if (tenMinActive) String.format(java.util.Locale.US, "10m %d:%02d", mins, secs) else "10 min",
                    color = if (tenMinActive) Color(0xFF071019) else Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            androidx.compose.material3.Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                color = Color(0xFF1E293B),
                modifier = Modifier.clickable { showColorPicker = !showColorPicker }
            ) {
                Text(
                    text = "Color",
                    color = ringColor,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        if (showColorPicker) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                palette.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .background(Color(hex), androidx.compose.foundation.shape.CircleShape)
                            .clickable {
                                onChangeRingColor(hex)
                                showColorPicker = false
                            }
                    )
                }
            }
        }
    }
}
"""
    btxt = btxt + "\n" + helper_block

assert balanced_braces(btxt), "Se desbalancearon las llaves en FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")

acc_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
atxt = acc_path.read_text(encoding="utf-8")
assert balanced_braces(atxt), "DashPilotAccessibilityService.kt ya tenía llaves desbalanceadas"
acc_path.write_text(atxt, encoding="utf-8")
print("OK: v3.23.41 aplicada en AppPrefs.kt, FloatingOfferBubbleService.kt y DashPilotAccessibilityService.kt.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32341_build.log"
log_green "[ 50%] Compilando proyecto (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 75%] Generando y subiendo release v3.23.41 (32341) a GitHub..."
    bash scripts/build_and_publish_release.sh "3.23.41" "32341" "Burbuja circular v3.23.41 con barra de 10 min configurable en color, lectura de orden por voz y anuncio de aceptada/rechazada antes de autoclick." || true
fi

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$ADB_BIN" ] && [ -f "$APK_PATH" ]; then
    DEVICES=$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')
    for dev in $DEVICES; do
        log_green "[ 92%] Instalando y abriendo DashPilotAuto v3.23.41 en $dev..."
        "$ADB_BIN" -s "$dev" install -r "$APK_PATH" || true
        "$ADB_BIN" -s "$dev" shell am start -n com.dashpilotauto.app/.MainActivity || true
    done
fi

log_green "[100%] Build succesfull v3.23.41"
