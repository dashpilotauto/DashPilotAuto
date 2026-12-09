#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Restaurando FloatingOfferBubbleService.kt desde 2e7d5d5 y aplicando v3.23.26 limpio..."
git checkout 2e7d5d5 -- app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt

python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

old_enum = "enum class BubbleDesign { GLASSMORPHISM, NEUMORPHISM, NEON_CYBERPUNK, MATERIAL_YOU }"
new_enum = "enum class BubbleDesign { GLASSMORPHISM, NEUMORPHISM, NEON_CYBERPUNK, MATERIAL_YOU, TACTICAL_HUD, ROUTE_CARD }"

old_wrapper_bg = '''        BubbleDesign.NEON_CYBERPUNK -> Color(0xFF0D0D0D)
        BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceVariant'''

new_wrapper_bg = '''        BubbleDesign.NEON_CYBERPUNK -> Color(0xFF0D0D0D)
        BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceVariant
        BubbleDesign.TACTICAL_HUD -> Color(0xFF090D16)
        BubbleDesign.ROUTE_CARD -> Color(0xFF111827)'''

old_pill_badge = '''                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    Text(
                        text = hudBadgeLabel.removeSuffix(" *"),
                        color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "*",
                        color = Color(0xFFEF4444),
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }'''

new_pill_badge = '''                Surface(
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
                }'''

old_card_header_end = '''                        if (showDpm && dpmText.isNotBlank()) {
                            Surface(color = Color(0xFF0F291E), shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = dpmText,
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }'''

new_card_header_end = old_card_header_end + '''
                        Surface(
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
                        }'''

old_when_end = '''                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
            }'''

new_when_end = '''                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
                BubbleDesign.TACTICAL_HUD -> CyberpunkHudLayout(
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    inlineCfgOpen = inlineCfgOpen,
                    onToggleInlineCfg = { inlineCfgOpen = !inlineCfgOpen },
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll,
                    onSaveSnapshot = onSaveSnapshot,
                    onToggleAutoMsg = onToggleAutoMsg,
                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
                BubbleDesign.ROUTE_CARD -> MaterialYouDockLayout(
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    inlineCfgOpen = inlineCfgOpen,
                    onToggleInlineCfg = { inlineCfgOpen = !inlineCfgOpen },
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll,
                    onSaveSnapshot = onSaveSnapshot,
                    onToggleAutoMsg = onToggleAutoMsg,
                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
            }'''

assert old_enum in btxt, "No se encontró old_enum"
assert old_wrapper_bg in btxt, "No se encontró old_wrapper_bg"
assert old_pill_badge in btxt, "No se encontró old_pill_badge"
assert old_card_header_end in btxt, "No se encontró old_card_header_end"
assert old_when_end in btxt, "No se encontró old_when_end"

btxt = (
    btxt.replace(old_enum, new_enum, 1)
    .replace(old_wrapper_bg, new_wrapper_bg, 1)
    .replace(old_pill_badge, new_pill_badge, 1)
    .replace(old_card_header_end, new_card_header_end, 1)
    .replace(old_when_end, new_when_end, 1)
)
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: FloatingOfferBubbleService.kt actualizado sin conflictos de firma.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32326_clean.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.26 (32326)..."
bash scripts/build_and_publish_release.sh "3.23.26" "32326" "Nuevos modelos TACTICAL_HUD y ROUTE_CARD, selector de modelo en vivo (*) y toggle rápido AUTO/PAUSA en píldora (*)."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.26 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
