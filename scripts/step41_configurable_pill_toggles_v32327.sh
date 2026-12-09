#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y añadiendo controles configurables de la píldora (*)..."
git add -A
git commit -m "BACKUP before v3.23.27 configurable pill toggles in FourDesignOfferBubbleRoot" || true

python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

old_state = """    val design = BubbleDesign.values().getOrElse(AppPrefs.bubbleThemeIndex) { BubbleDesign.GLASSMORPHISM }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Oferta, 1 = Mensajes
    var inlineCfgOpen by remember { mutableStateOf(false) }"""

new_state = """    val design = BubbleDesign.values().getOrElse(AppPrefs.bubbleThemeIndex) { BubbleDesign.GLASSMORPHISM }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Oferta, 1 = Mensajes
    var inlineCfgOpen by remember { mutableStateOf(false) }
    var pillCfgOpen by remember { mutableStateOf(false) }
    var showPillHud by remember { mutableStateOf(true) }
    var showPillCopy by remember { mutableStateOf(true) }
    var showPillScan by remember { mutableStateOf(false) }"""

old_pill_items = """                Surface(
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
                }"""

new_pill_items = """                if (showPillHud) {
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
                }
                if (showPillCopy) {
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
                if (showPillScan) {
                    Surface(
                        color = Color(0xFF1E293B),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable { onForceScan() }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Scan",
                                color = Color(0xFFFBBF24),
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
                }"""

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
                            color = if (pillCfgOpen) Color(0xFF0F291E) else Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { pillCfgOpen = !pillCfgOpen }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Píldora",
                                    color = Color(0xFF4ADE80),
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

old_group2_anchor = """                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = Color(0xFF111C2E),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {"""

new_group2_anchor = """                    if (pillCfgOpen) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = if (showPillHud) Color(0xFF0F291E) else Color(0xFF1E293B),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).clickable { showPillHud = !showPillHud }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("HUD", color = if (showPillHud) Color(0xFF4ADE80) else Color(0xFF94A3B8), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    Text(" *", color = Color(0xFFEF4444), fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                                }
                            }
                            Surface(
                                color = if (showPillCopy) Color(0xFF0F291E) else Color(0xFF1E293B),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).clickable { showPillCopy = !showPillCopy }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Copiar", color = if (showPillCopy) Color(0xFF38BDF8) else Color(0xFF94A3B8), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    Text(" *", color = Color(0xFFEF4444), fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                                }
                            }
                            Surface(
                                color = if (showPillScan) Color(0xFF0F291E) else Color(0xFF1E293B),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).clickable { showPillScan = !showPillScan }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Scan", color = if (showPillScan) Color(0xFFFBBF24) else Color(0xFF94A3B8), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    Text(" *", color = Color(0xFFEF4444), fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
""" + old_group2_anchor

assert old_state in btxt, "No se encontró old_state"
assert old_pill_items in btxt, "No se encontró old_pill_items"
assert old_model_chip in btxt, "No se encontró old_model_chip"
assert old_group2_anchor in btxt, "No se encontró old_group2_anchor"

btxt = (
    btxt.replace(old_state, new_state, 1)
    .replace(old_pill_items, new_pill_items, 1)
    .replace(old_model_chip, new_model_chip, 1)
    .replace(old_group2_anchor, new_group2_anchor, 1)
)
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: Opciones configurables de píldora (*) añadidas en FourDesignOfferBubbleRoot.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32327_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.27 (32327)..."
bash scripts/build_and_publish_release.sh "3.23.27" "32327" "Interruptores en vivo (*) para activar o desactivar HUD, Copiar y Scan en la píldora minimizada."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.27 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
