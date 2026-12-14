#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Limpiando y corrigiendo StrokeCap en FloatingOfferBubbleService.kt..."
python3 - <<'PYEOF'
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

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

# Reemplaza cualquier referencia a StrokeCap (con o sin prefijo) por androidx.compose.ui.graphics.StrokeCap
btxt = re.sub(r"(?:[A-Za-z0-9_]+\.)*StrokeCap", "androidx.compose.ui.graphics.StrokeCap", btxt)

# Si existe fun UnTimeCircleTenMinBubble(, reemplaza su firma/cuerpo por uno limpio con androidx.compose.ui.graphics.StrokeCap.Round
pattern = re.compile(r"@Composable\s+fun UnTimeCircleTenMinBubble\([\s\S]*?\n\}\s*\n\}\s*\n", re.MULTILINE)
clean_fn = """@Composable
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
                            cap = androidx.compose.ui.graphics.StrokeCap.Round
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

if pattern.search(btxt):
    btxt = pattern.sub(clean_fn, btxt, count=1)

assert balanced_braces(btxt), "Llaves desbalanceadas en FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: FloatingOfferBubbleService.kt actualizado y verificado.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32341_build.log"
log_green "[ 45%] Compilando proyecto (:app:assembleDebug)..."
if ! ./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1; then
    cat "$BUILD_LOG"
    echo "--- Líneas 2168-2182 de FloatingOfferBubbleService.kt ---"
    nl -ba app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt | sed -n '2168,2182p'
    exit 1
fi

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v3.23.41 (32341) a GitHub..."
    bash scripts/build_and_publish_release.sh "3.23.41" "32341" "Burbuja circular v3.23.41 con barra de 10 min configurable en color, lectura de orden por voz y anuncio de aceptada/rechazada antes de autoclick." || true
fi

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$ADB_BIN" ] && [ -f "$APK_PATH" ]; then
    DEVICES=$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')
    for dev in $DEVICES; do
        log_green "[ 90%] Instalando y abriendo DashPilotAuto v3.23.41 en $dev..."
        "$ADB_BIN" -s "$dev" install -r "$APK_PATH" || true
        "$ADB_BIN" -s "$dev" shell am start -n com.dashpilotauto.app/.MainActivity || true
    done
fi

log_green "[100%] Build succesfull v3.23.41"
