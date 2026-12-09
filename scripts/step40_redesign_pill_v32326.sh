#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Rediseñando píldora en FourDesignOfferBubbleRoot con toggle AUTO/PAUSA (*) y Copiar (*)..."
python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

old_pill_block = """        androidx.compose.material3.Surface(
            onClick = onToggleExpand,
            shape = pillShape,
            color = pillBg,
            border = androidx.compose.foundation.BorderStroke(1.2.dp, pillBorder),
            shadowElevation = if (design == BubbleDesign.NEUMORPHISM) 6.dp else 2.dp,
            modifier = Modifier.pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(
                            if (autoClickOn) Color(0xFF22C55E) else Color(0xFFEF4444),
                            androidx.compose.foundation.shape.CircleShape
                        )
                )
                Text("DP", color = pillText, fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1, softWrap = false)
                Surface(
                    color = if (autoClickOn) Color(0xFF0F291E) else Color(0xFF2A1215),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable { onToggleAutoClick(!autoClickOn) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = hudBadgeLabel.removeSuffix(" *"),
                            color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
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
                }
                Text(if (expanded) "<" else ">", color = pillText.copy(alpha = 0.8f), fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }"""

new_pill_block = """        androidx.compose.material3.Surface(
            shape = pillShape,
            color = pillBg,
            border = androidx.compose.foundation.BorderStroke(1.2.dp, pillBorder),
            shadowElevation = if (design == BubbleDesign.NEUMORPHISM) 6.dp else 2.dp,
            modifier = Modifier.pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.clickable { onToggleExpand() }
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(
                                if (autoClickOn) Color(0xFF22C55E) else Color(0xFFEF4444),
                                androidx.compose.foundation.shape.CircleShape
                            )
                    )
                    Text("DP", color = pillText, fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1, softWrap = false)
                    Text(if (expanded) "<" else ">", color = pillText.copy(alpha = 0.8f), fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
                Surface(
                    color = if (autoClickOn) Color(0xFF0F291E) else Color(0xFF2A1215),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable { onToggleAutoClick(!autoClickOn) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = hudBadgeLabel.removeSuffix(" *"),
                            color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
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
                }
                Surface(
                    color = Color(0xFF1E293B),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable { onCopyAll() }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Copiar",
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
                }
            }
        }"""

assert old_pill_block in btxt, "No se encontró old_pill_block"
btxt = btxt.replace(old_pill_block, new_pill_block, 1)
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: Píldora rediseñada con toggle expand, AUTO/PAUSA (*) y Copiar (*).")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32326_pill.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.26 (32326)..."
bash scripts/build_and_publish_release.sh "3.23.26" "32326" "Píldora rediseñada en FourDesignOfferBubbleRoot con expand independiente, toggle AUTO/PAUSA (*) y botón Copiar (*)."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.26 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
